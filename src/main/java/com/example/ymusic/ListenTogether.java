package com.example.ymusic;

import com.example.ymusic.YandexMusicApi.Track;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.minecraft.client.Minecraft;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Совместное прослушивание. Мод передаёт другу только номер трека, позицию и паузу,
 * а музыка у каждого идёт со своего аккаунта. Сообщения ходят личными сообщениями чата
 * (/msg ник ...), поэтому серверу не нужен никакой дополнительный мод.
 */
public final class ListenTogether {
    public enum Role { NONE, HOST, GUEST }

    public static final String[] COMMANDS = {"msg", "w", "tell", "m", "pm"};

    private static final Pattern MARKER = Pattern.compile(
            "~ym1\\|([A-Z]{3})\\|([A-Za-z0-9_.]{1,16})\\|([A-Za-z0-9_.]{1,16})((?:\\|[0-9]{1,15})*)~");
    private static final Pattern NICK = Pattern.compile("[A-Za-z0-9_.]{1,16}");
    private static final Pattern TRACK_ID = Pattern.compile("[0-9]{1,15}");

    private static volatile Role role = Role.NONE;
    private static volatile String partner = "";
    private static volatile String pendingFrom = "";
    private static volatile String outgoingTo = "";
    private static volatile String note = "";
    private static volatile int version;

    // состояние ведущего: что и когда мы отправили другу в последний раз
    private static String lastId = "";
    static volatile boolean sharedLyrics;
    private static boolean lastLyrics,lastPlaying;
    private static long lastPos;
    private static long lastSentAt;
    private static boolean dirty;
    private static String guestLoadingId = "";

    static final java.util.Set<String> guests=new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    static final java.util.Set<String> votes=new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
    static boolean showHost;
    static String shared="";
    static void vote(){
        Track t=AudioPlayer.nowTrack();if(t==null)return;
        if(role==Role.GUEST)send(partner,"VOT",t.id());
        if(role==Role.HOST)countVote(myName(Minecraft.getInstance()));
    }
    static void countVote(String from){
        votes.add(from);
        Features.msg("За пропуск: "+votes.size()+" / "+((guests.size()+1)/2+1));
        if(votes.size()>(guests.size()+1)/2){votes.clear();PlayQueue.next();}
    }
    static void suggest(Track t){
        if(t==null)return;
        if(role==Role.GUEST)send(partner,"ADD",t.id());else PlayQueue.add(t);
        Features.msg(role==Role.GUEST?"Отправлено ведущему":"Добавлено в очередь");
    }
    static void share(String nick){
        Track t=AudioPlayer.nowTrack();
        if(t!=null&&NICK.matcher(nick).matches()&&Minecraft.getInstance().player!=null)
            Minecraft.getInstance().player.connection.sendCommand("msg "+nick+" https://music.yandex.ru/track/"+t.id());
    }
    private ListenTogether() {}

    public static void register() {
        // true из обработчика показывает сообщение в чате, false скрывает его
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> !intercept(message.getString()));
        ClientTickEvents.END_CLIENT_TICK.register(ListenTogether::tick);
    }

    // ------------------------------------------------------------ для интерфейса

    public static Role role() {
        return role;
    }

    public static String partner() {
        return partner;
    }

    public static String pendingFrom() {
        return pendingFrom;
    }

    public static String outgoingTo() {
        return outgoingTo;
    }

    public static String note() {
        return note;
    }

    public static int version() {
        return version;
    }

    public static void invite(String nick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            setNote("Приглашать можно только когда ты зашёл на сервер");
            return;
        }
        if(guests.contains(nick)){setNote("Игрок уже в комнате");return;}
        if (role == Role.GUEST || guests.size()>=5 || !outgoingTo.isEmpty()) {
            setNote("Сначала выйди из текущей сессии");
            return;
        }
        if (!NICK.matcher(nick).matches()) {
            setNote("Ник написан неверно: только латинские буквы, цифры и _");
            return;
        }
        if (nick.equalsIgnoreCase(myName(mc))) {
            setNote("Нельзя пригласить самого себя");
            return;
        }
        outgoingTo = nick;
        send(nick, "INV");
        setNote("Приглашение отправлено, жду ответа от " + nick);
    }

    public static void cancelInvite() {
        String to = outgoingTo;
        outgoingTo = "";
        if (!to.isEmpty()) {
            send(to, "END");
        }
        setNote("");
    }

    public static void accept() {
        String from = pendingFrom;
        if (from.isEmpty()) {
            return;
        }
        pendingFrom = "";
        partner = from;
        role = Role.GUEST;
        send(from, "ACC");
        setNote("Ты слушаешь вместе с " + from);
    }

    public static void decline() {
        String from = pendingFrom;
        pendingFrom = "";
        if (!from.isEmpty()) {
            send(from, "END");
        }
        setNote("");
    }

    public static void leave() {
        String p = partner;
        if(!outgoingTo.isEmpty())cancelInvite();
        if(role==Role.HOST){for(String guest:guests)send(guest,"END");}
        else if (!p.isEmpty()) {
            send(p, "END");
        }
        reset("Ты вышел из совместного прослушивания");
    }

    // ------------------------------------------------------------- приём сообщений

    /** Возвращает true, если сообщение наше (его нужно скрыть из чата). */
    private static boolean intercept(String text) {
        Matcher m = MARKER.matcher(text);
        if (!m.find()) {
            return false;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return true;
        }
        String me = myName(mc);
        String type = m.group(1);
        String from = m.group(2);
        String to = m.group(3);
        // свои собственные сообщения (эхо) и чужие переписки просто прячем
        if (from.equalsIgnoreCase(me) || !to.equalsIgnoreCase(me)) {
            return true;
        }
        String raw = m.group(4);
        String[] nums = raw.isEmpty() ? new String[0] : raw.substring(1).split("\\|");
        handle(mc, type, from, nums);
        return true;
    }

    private static void handle(Minecraft mc, String type, String from, String[] nums) {
        switch (type) {
            case "INV" -> {
                if (!YmusicMod.config.acceptInvites || role != Role.NONE) {
                    return;
                }
                pendingFrom = from;
                setNote("");
            }
            case "ACC" -> {
                if (from.equalsIgnoreCase(outgoingTo)) {
                    partner = from;
                    role = Role.HOST;guests.add(from);
                    outgoingTo = "";
                    lastId = "";
                    dirty = true;
                    setNote(from + " принял приглашение, вы слушаете вместе");
                }
            }
            case "ADD","VOT" -> {
                if(role!=Role.HOST||!guests.contains(from)||nums.length!=1||!TRACK_ID.matcher(nums[0]).matches())return;
                if(type.equals("VOT")){
                    Track t=AudioPlayer.nowTrack();
                    if(t!=null&&t.id().equals(nums[0]))countVote(from);
                }else if(shared.isEmpty()){
                    shared=nums[0];Features.msg("Предложен трек • Ещё → Комната");
                }
            }
            case "END" -> {
                if(role==Role.HOST&&guests.remove(from)){
                    votes.remove(from);
                    if(guests.isEmpty())reset("Комната закрыта");
                    else {partner=guests.iterator().next();setNote(from+" вышел");}
                    return;
                }
                if (from.equalsIgnoreCase(partner)) {
                    reset(from + " вышел из совместного прослушивания");
                } else if (from.equalsIgnoreCase(outgoingTo)) {
                    outgoingTo = "";
                    setNote(from + " отклонил приглашение");
                } else if (from.equalsIgnoreCase(pendingFrom)) {
                    pendingFrom = "";
                    setNote("");
                }
            }
            case "SYN" -> {
                if (role == Role.GUEST && from.equalsIgnoreCase(partner) && nums.length >= 3
                        && TRACK_ID.matcher(nums[0]).matches()) {
                    showHost=nums.length>4&&"1".equals(nums[4]);
                    sharedLyrics=nums.length>3 && "1".equals(nums[3]);
                    applySync(nums[0], Long.parseLong(nums[1]), "1".equals(nums[2]));
                }
            }
            default -> {
            }
        }
    }

    /** Гость повторяет то, что делает ведущий. */
    private static void applySync(String id, long pos, boolean playing) {
        Track now = AudioPlayer.nowTrack();
        if (now == null) {
            now = PlayQueue.current();
        }
        if (now == null || !now.id().equals(id)) {
            if (guestLoadingId.equals(id)) {
                return;
            }
            String token = YmusicMod.config.token == null ? "" : YmusicMod.config.token.trim();
            if (token.isEmpty()) {
                setNote("Нужен токен: впиши его в настройках, иначе трек друга не запустить");
                return;
            }
            guestLoadingId = id;
            Minecraft mc = Minecraft.getInstance();
            CompletableFuture.supplyAsync(() -> {
                try {
                    return new YandexMusicApi(token).fetchTracks(List.of(id));
                } catch (Exception e) {
                    throw new RuntimeException(e);
                }
            }).whenComplete((list, err) -> mc.execute(() -> {
                guestLoadingId = "";
                if (err != null || list == null || list.isEmpty()) {
                    setNote("Не удалось найти трек друга (он может быть недоступен у тебя)");
                    return;
                }
                if (role == Role.GUEST) {
                    PlayQueue.startAt(list.get(0), pos + 600L, !playing);
                }
            }));
            return;
        }
        long local = AudioPlayer.elapsedMs();
        if (playing) {
            if (AudioPlayer.isPaused()) {
                AudioPlayer.togglePause();
            }
            if (Math.abs(local - (pos + 400L)) > 3000L) {
                PlayQueue.seek(pos + 400L);
            }
        } else {
            if (!AudioPlayer.isPaused()) {
                AudioPlayer.togglePause();
            }
            if (Math.abs(local - pos) > 1500L) {
                PlayQueue.seek(pos);
            }
        }
    }

    // ------------------------------------------------------------ ведущий

    private static void tick(Minecraft client) {
        if (client.player == null) {
            if (role != Role.NONE || !pendingFrom.isEmpty() || !outgoingTo.isEmpty()) {
                reset("");
            }
            return;
        }
        if (role != Role.HOST) {
            return;
        }
        Track t = AudioPlayer.nowTrack();
        if (t == null || !TRACK_ID.matcher(t.id()).matches()) {
            return;
        }
        long nowMs = System.currentTimeMillis();
        boolean playing = !AudioPlayer.isPaused();
        long el = AudioPlayer.elapsedMs();
        long expected = lastPos + (lastPlaying ? nowMs - lastSentAt : 0L);
        if (!t.id().equals(lastId) || YmusicMod.config.karaoke!=lastLyrics || playing != lastPlaying || Math.abs(el - expected) > 2500L) {
            dirty = true;
        }
        if ((dirty && nowMs - lastSentAt >= 1000L) || (playing && nowMs - lastSentAt >= 15000L)) {
            if(!t.id().equals(lastId))votes.clear();
            for(String guest:guests)send(guest, "SYN", t.id(), String.valueOf(Math.max(0L, el)), playing ? "1" : "0",YmusicMod.config.karaoke?"1":"0",YmusicMod.config.shareStatus?"1":"0");
            lastLyrics=YmusicMod.config.karaoke;
            lastId = t.id();
            lastPlaying = playing;
            lastPos = el;
            lastSentAt = nowMs;
            dirty = false;
        }
    }

    // ------------------------------------------------------------------ общее

    private static void send(String to, String type, String... nums) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !NICK.matcher(to).matches()) {
            return;
        }
        StringBuilder payload = new StringBuilder("~ym1|").append(type)
                .append('|').append(myName(mc)).append('|').append(to);
        for (String n : nums) {
            payload.append('|').append(n);
        }
        payload.append('~');
        String cmd = YmusicMod.config.whisperCommand;
        boolean known = false;
        for (String c : COMMANDS) {
            known |= c.equals(cmd);
        }
        if (!known) {
            cmd = "msg";
        }
        mc.player.connection.sendCommand(cmd + " " + to + " " + payload);
    }

    private static String myName(Minecraft mc) {
        return mc.player.getName().getString();
    }

    private static void reset(String message) {
        guests.clear();votes.clear();shared="";showHost=false;
        role = Role.NONE;
        sharedLyrics=false;
        partner = "";
        pendingFrom = "";
        outgoingTo = "";
        lastId = "";
        guestLoadingId = "";
        setNote(message);
    }

    private static void setNote(String text) {
        note = text;
        version++;
    }
}
