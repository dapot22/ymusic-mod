package com.example.ymusic;

import com.example.ymusic.FlatButton.Style;
import com.example.ymusic.Icons.Icon;
import com.example.ymusic.YandexMusicApi.PlaylistInfo;
import com.example.ymusic.YandexMusicApi.Track;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Экран плеера в стиле приложения Яндекс Музыки: меню слева, список по центру, плеер внизу. */
public class PlayerScreen extends Screen {
    private enum View { HISTORY, SEARCH, LIKES, PLAYLISTS, PLAYLIST, TOGETHER, SETTINGS }

    private static final View[] NAV = {View.SEARCH, View.LIKES, View.PLAYLISTS, View.HISTORY, View.TOGETHER, View.SETTINGS};
    private static final String[] NAV_LABELS = {"Поиск", "Мне нравится", "Плейлисты", "История", "Вместе", "Настройки"};
    private static final Icon[] NAV_ICONS = {Icon.SEARCH, Icon.HEART, Icon.LIST, Icon.PREV, Icon.NOTE, Icon.GEAR};

    // ---- Цвета (формат 0xAARRGGBB). Меняй здесь, если хочешь другой стиль ----
    private static final int COL_BG = 0xFA0D1015;
    private static final int COL_SIDE = 0xFF151920;
    private static final int COL_PLAYER = 0xFF191E26;
    static int COL_ACCENT = 0xFFFFDB4D;
    private int fromColor=COL_ACCENT,targetColor=COL_ACCENT;
    private long colorStart;
    static void invalidateLikes(){likedTracks=null;}
    private static final int COL_ROW = 0xFF19191C;
    private static final int COL_ROW_HOVER = 0xFF1F252E;
    private static final int COL_ROW_PLAYING = 0xFF302C20;
    private static final int COL_NAV_ACTIVE = 0xFF353021;
    private static final int COL_NAV_OVER = 0xFF242A32;
    private static final int COL_PLACEHOLDER = 0xFF282F39;
    private static final int COL_TEXT = 0xFFFFFFFF;
    private static final int COL_MUTED = 0xFFADB6C3;
    private static final int COL_ERROR = 0xFFFF6B6B;
    private static final int COL_LINE = 0xFF39424F;

    private static final int MARGIN = 10;
    private int sideWidth, navHeight, volumeWidth;
    private static final int ROW_H = 36;
    private static final int PLAYER_H = 64;
    
    
    private static final int SETTING_STEP = 30;

    // ---- Состояние, которое помнится между открытиями окна ----
    private static View view = View.SEARCH;
    private static String searchDraft = "";
    private static List<Track> searchResults = new ArrayList<>();
    private static List<Track> likedTracks = null;
    private static List<PlaylistInfo> playlists = null;
    private static PlaylistInfo openedPlaylist = null;
    private static List<Track> playlistTracks = new ArrayList<>();
    private static int offset = 0;
    private static boolean likesLoading = false;
    private static boolean playlistsLoading = false;

    private static String tokenDraft = "";
    private static String friendDraft = "";

    private EditBox searchBox;
    private EditBox tokenBox;
    private EditBox friendBox;
    private int seenTogetherVersion;
    private String tokenNote = "";
    private String status = "";
    private int lastMouseX,lastMouseY;

    private int mainX;
    private int mainW;
    private int mainTop;
    private int mainBottom;
    private int listTop;
    private int playerTop;
    private int rows = 1;
    private int barX;
    private int barW;
    private List<Track> recent=List.of();
    private int ctrlX;
    private int sliderX;

    public PlayerScreen() {
        super(Component.literal("Яндекс Музыка"));
    }

    // ================================================================ раскладка

    @Override
    protected void init() {
        sideWidth = width < 510 ? 46 : 132;
        navHeight = Math.clamp((height-128)/6-2,15,30);
        volumeWidth = Math.clamp(width/2-160,32,72);
        recent=Tone.history;
        mainX = MARGIN + sideWidth + 10;
        mainW = this.width - MARGIN - mainX;
        playerTop = this.height - MARGIN - PLAYER_H;
        mainTop = MARGIN;
        mainBottom = playerTop - 8;
        listTop = mainTop + (view == View.SEARCH ? 62 : 40);
        rows = Math.max(1, (mainBottom - listTop) / ROW_H);
        offset = Math.max(0, Math.min(offset, Math.max(0, itemCount() - rows)));

        ensureLoaded();
        addRenderableWidget(FlatButton.hit(MARGIN+3,mainTop+2,sideWidth-6,29,
            () -> Minecraft.getInstance().gui.setScreen(new Studio(this))));

        // меню слева (невидимые кнопки, вид рисуется поверх)
        for (int i = 0; i < NAV.length; i++) {
            View target = NAV[i];
            addRenderableWidget(FlatButton.hit(MARGIN + 6, mainTop + 34 + i * (navHeight + 2),
                    sideWidth - 12, navHeight, () -> switchView(target)));
        }

        if (view == View.SEARCH) {
            // поле без ванильной рамки: фон и подчёркивание рисуем сами
            searchBox = new EditBox(this.font, mainX + 8, mainTop + 36, mainW - 86 - 16, 12, Component.literal("Поиск"));
            searchBox.setBordered(false);
            searchBox.setMaxLength(100);
            searchBox.setHint(Component.literal("Название трека или исполнитель"));
            searchBox.setValue(searchDraft);
            addRenderableWidget(searchBox);
            setInitialFocus(searchBox);
            addRenderableWidget(FlatButton.text(mainX + mainW - 80, mainTop + 30, 80, 20,
                    Style.ACCENT, "Найти", this::search));
        } else {
            searchBox = null;
        }

        if (view != View.SETTINGS && view != View.TOGETHER) {
            addRenderableWidget(FlatButton.text(mainX + mainW - 48, mainTop + 4, 22, 18,
                    Style.NORMAL, "<", () -> scrollBy(-rows)));
            addRenderableWidget(FlatButton.text(mainX + mainW - 22, mainTop + 4, 22, 18,
                    Style.NORMAL, ">", () -> scrollBy(rows)));
        }
        if (view == View.PLAYLIST) {
            addRenderableWidget(FlatButton.text(mainX + mainW - 148, mainTop + 4, 92, 18,
                    Style.NORMAL, "К плейлистам", () -> switchView(View.PLAYLISTS)));
        }

        tokenBox = null;
        friendBox = null;
        if (view == View.SETTINGS) {
            initSettings();
        } else if (view == View.TOGETHER) {
            initTogether();
        } else {
            initList();
        }

        initPlayerBar();
        addRenderableWidget(FlatButton.text(MARGIN+5,playerTop+41,49,17,Style.NORMAL,"Ещё",()->Minecraft.getInstance().gui.setScreen(new Hub(this,0))));
    }

    private boolean artistLink(GuiGraphicsExtractor g,Track t,int x,int y,int room,int mx,int my){
        String visible=Ui.fit(font,t.artists(),room);
        if(g!=null)g.text(font,visible,x,y,COL_MUTED,false);
        if(my<y-2||my>=y+11||mx<x||mx>=x+font.width(visible))return false;
        int left=x;
        var credits=t.credits();
        int count=credits==null||credits.isEmpty()?1:credits.size();
        for(int i=0;i<count;i++){
            var artist=credits==null||credits.isEmpty()?null:credits.get(i);
            String name=artist==null?t.artists():artist.name();
            int right=Math.min(x+font.width(visible),left+font.width(name));
            if(mx>=left&&mx<right){
                if(g!=null)g.fill(left,y+9,right,y+10,COL_ACCENT);
                else{
                    if(searchBox!=null)searchDraft=searchBox.getValue();
                    Minecraft.getInstance().gui.setScreen(new ArtistScreen(this,t,artist));
                }
                return true;
            }
            left=right+font.width(", ");
        }
        return false;
    }

    private void initList() {
        List<Track> trackList = currentTracks();
        for (int i = 0; i < rows; i++) {
            int idx = offset + i;
            if (idx >= itemCount()) {
                break;
            }
            int y = listTop + i * ROW_H;
            if (view == View.PLAYLISTS) {
                PlaylistInfo p = playlists.get(idx);
                addRenderableWidget(FlatButton.hit(mainX, y, mainW, ROW_H - 2, () -> openPlaylist(p)));
            } else {
                addRenderableWidget(FlatButton.hit(mainX, y, mainW, ROW_H - 2, () -> {
                    Track t=trackList.get(idx);
                    if(lastMouseX>=mainX+mainW-20){ListenTogether.suggest(t);return;}
                    if(lastMouseX>=mainX+mainW-40){Hub.like(t);return;}
                    if(lastMouseY>=y+16 && lastMouseY<y+29 && artistLink(null,t,mainX+40,y+18,mainW-110,lastMouseX,lastMouseY))return;
                    PlayQueue.start(trackList,idx);
                }));
            }
        }
    }

    private void initSettings() {
        int w = Math.min(420, mainW);
        addRenderableWidget(FlatButton.row(mainX, listTop + 8, w, 24, "Текущий трек в игре",
                null, () -> YmusicMod.config.showHud,
                () -> {
                    YmusicMod.config.showHud = !YmusicMod.config.showHud;
                    YmusicMod.config.save();
                }));
        addRenderableWidget(FlatButton.row(mainX, listTop + 8 + SETTING_STEP, w, 24, "Положение карточки",
                () -> YmusicMod.config.hudBottom ? "справа внизу" : "справа вверху", null,
                () -> {
                    YmusicMod.config.hudBottom = !YmusicMod.config.hudBottom;
                    YmusicMod.config.save();
                }));
        addRenderableWidget(FlatButton.row(mainX, listTop + 8 + 2 * SETTING_STEP, w, 24,
                "Управление в меню",
                null, () -> YmusicMod.config.miniControls,
                () -> {
                    YmusicMod.config.miniControls = !YmusicMod.config.miniControls;
                    YmusicMod.config.save();
                }));

        // ввод токена прямо в игре
        int by = tokenBlockY();
        int fieldW = w - 104;
        tokenBox = new EditBox(this.font, mainX + 8, by + 14 + 6, fieldW - 16, 12, Component.literal("Токен"));
        tokenBox.setBordered(false);
        tokenBox.setMaxLength(300);
        tokenBox.setHint(Component.literal("Вставь токен сюда (Ctrl+V)"));
        tokenBox.setValue(tokenDraft);
        addRenderableWidget(tokenBox);
        addRenderableWidget(FlatButton.text(mainX + w - 98, by + 14, 98, 20, Style.ACCENT, "Сохранить", this::saveToken));
    }

    private int tokenBlockY() {
        return listTop + 8 + 3 * SETTING_STEP + 2;
    }

    private String tokenState() {
        String t = YmusicMod.config.token == null ? "" : YmusicMod.config.token.trim();
        if (t.isEmpty()) {
            return "не задан";
        }
        return "задан (..." + t.substring(Math.max(0, t.length() - 4)) + ")";
    }

    private void saveToken() {
        String t = tokenBox == null ? "" : tokenBox.getValue().trim();
        if (t.isEmpty()) {
            tokenNote = "вставь токен в поле и нажми «Сохранить»";
            return;
        }
        YmusicMod.config.token = t;
        YmusicMod.config.save();
        tokenBox.setValue("");
        tokenDraft = "";
        likedTracks = null;
        playlists = null;
        PlayQueue.clearError();
        tokenNote = "сохранён";
        YandexMusicApi api = new YandexMusicApi(t);
        load("Проверяю токен...", () -> api.accountUid(), uid -> tokenNote = "подошёл, аккаунт найден");
    }

    private int togetherY() {
        return listTop + 8;
    }

    private void initTogether() {
        int w = Math.min(420, mainW);
        int y = togetherY();
        ListenTogether.Role role = ListenTogether.role();

        if (role != ListenTogether.Role.NONE) {
            addRenderableWidget(FlatButton.text(mainX, y + 40, 160, 22, Style.NORMAL,
                    "Выйти из сессии", ListenTogether::leave));
        } else if (!ListenTogether.outgoingTo().isEmpty()) {
            addRenderableWidget(FlatButton.text(mainX, y + 40, 160, 22, Style.NORMAL,
                    "Отменить приглашение", ListenTogether::cancelInvite));
        } else {
            friendBox = new EditBox(this.font, mainX + 8, y + 14 + 6, w - 104 - 16, 12, Component.literal("Ник"));
            friendBox.setBordered(false);
            friendBox.setMaxLength(16);
            friendBox.setHint(Component.literal("Ник друга в Minecraft"));
            friendBox.setValue(friendDraft);
            addRenderableWidget(friendBox);
            addRenderableWidget(FlatButton.text(mainX + w - 98, y + 14, 98, 20, Style.ACCENT,
                    "Пригласить", this::sendInvite));
        }

        if (!ListenTogether.pendingFrom().isEmpty()) {
            int iy = y + 84;
            addRenderableWidget(FlatButton.text(mainX, iy + 16, 110, 22, Style.ACCENT,
                    "Принять", ListenTogether::accept));
            addRenderableWidget(FlatButton.text(mainX + 118, iy + 16, 110, 22, Style.NORMAL,
                    "Отклонить", ListenTogether::decline));
        }

        addRenderableWidget(FlatButton.row(mainX, y + 140, w, 24, "Команда личных сообщений",
                () -> "/" + YmusicMod.config.whisperCommand, null, this::cycleWhisperCommand));
        addRenderableWidget(FlatButton.row(mainX, y + 140 + SETTING_STEP, w, 24, "Принимать приглашения",
                null, () -> YmusicMod.config.acceptInvites,
                () -> {
                    YmusicMod.config.acceptInvites = !YmusicMod.config.acceptInvites;
                    YmusicMod.config.save();
                }));
    }

    private void sendInvite() {
        String nick = friendBox == null ? "" : friendBox.getValue().trim();
        friendDraft = nick;
        ListenTogether.invite(nick);
    }

    private void cycleWhisperCommand() {
        String[] all = ListenTogether.COMMANDS;
        int idx = 0;
        for (int i = 0; i < all.length; i++) {
            if (all[i].equals(YmusicMod.config.whisperCommand)) {
                idx = i;
            }
        }
        YmusicMod.config.whisperCommand = all[(idx + 1) % all.length];
        YmusicMod.config.save();
    }

    private void initPlayerBar() {
        int cx = this.width / 2;

        // кнопки управления (невидимые, иконки рисуются поверх)
        ctrlX = cx - 76;
        int left=MARGIN+(width>=450?64:8);
        int room=Math.max(10,ctrlX-4-left);
        addRenderableWidget(FlatButton.hit(left,playerTop+26,room,13,()->{
            Track t=AudioPlayer.nowTrack();
            if(t==null)t=PlayQueue.current();
            if(t!=null)artistLink(null,t,left,playerTop+28,room,lastMouseX,lastMouseY);
        }));
        int cy = playerTop + 6;
        addRenderableWidget(FlatButton.hit(ctrlX, cy, 32, 32, PlayQueue::prev));
        addRenderableWidget(FlatButton.hit(ctrlX + 40, cy, 32, 32, AudioPlayer::togglePause));
        addRenderableWidget(FlatButton.hit(ctrlX + 80, cy, 32, 32, PlayQueue::next));
        addRenderableWidget(FlatButton.hit(ctrlX + 120, cy, 32, 32, PlayQueue::stopAll));

        // полоса прогресса: клик в любое место перематывает трек
        barW = Math.max(120, Math.min(360, this.width / 3));
        barX = cx - barW / 2;
        addRenderableWidget(FlatButton.hit(barX, playerTop + 40, barW, 16, this::seekFromMouse));

        // громкость: иконка включает и выключает звук, полоска задаёт уровень
        sliderX = this.width - MARGIN - 8 - (width<410?0:34) - volumeWidth;
        addRenderableWidget(FlatButton.hit(sliderX - 24, playerTop + 24, 20, 20, this::toggleMute));
        addRenderableWidget(FlatButton.hit(sliderX - 2, playerTop + 22, volumeWidth + 4, 20, this::volumeFromMouse));
    }

    // ================================================================ рисование

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        lastMouseX = mouseX;lastMouseY=mouseY;

        if(view==View.HISTORY && recent!=Tone.history) rebuild();
        if (view == View.TOGETHER && seenTogetherVersion != ListenTogether.version()) {
            seenTogetherVersion = ListenTogether.version();
            Minecraft.getInstance().execute(this::rebuild);
        }

        int target=CoverCache.accent();
        long clock=System.nanoTime();
        if(target!=targetColor){fromColor=COL_ACCENT;targetColor=target;colorStart=clock;}
        COL_ACCENT=CoverCache.blend(fromColor,targetColor,YmusicMod.config.animations?Math.min(1,(clock-colorStart)/450000000.):1);
        g.fill(0, 0, this.width, this.height, YmusicMod.config.theme==1?0xff000000:YmusicMod.config.theme==2?0xa5101520:COL_BG);
        Ui.panel(g, MARGIN, mainTop, MARGIN + sideWidth, mainBottom, COL_SIDE);
        Ui.panel(g, MARGIN, playerTop, this.width - MARGIN, playerTop + PLAYER_H, CoverCache.blend(COL_PLAYER,COL_ACCENT,.085));
        

        if (view == View.SEARCH && searchBox != null) {
            int fx = mainX;
            int fy = mainTop + 30;
            int fw = mainW - 86;
            Ui.panel(g, fx, fy, fx + fw, fy + 20, 0xFF202630);
            g.fill(fx + 4, fy + 19, fx + fw - 4, fy + 20, searchBox.isFocused() ? COL_ACCENT : COL_LINE);
        }

        if (view == View.TOGETHER && friendBox != null) {
            int fx = mainX;
            int fy = togetherY() + 14;
            int fw = Math.min(420, mainW) - 104;
            Ui.panel(g, fx, fy, fx + fw, fy + 20, 0xFF202630);
            g.fill(fx + 4, fy + 19, fx + fw - 4, fy + 20, friendBox.isFocused() ? COL_ACCENT : COL_LINE);
        }
        if (view == View.SETTINGS && tokenBox != null) {
            int fx = mainX;
            int fy = tokenBlockY() + 14;
            int fw = Math.min(420, mainW) - 104;
            Ui.panel(g, fx, fy, fx + fw, fy + 20, 0xFF202630);
            g.fill(fx + 4, fy + 19, fx + fw - 4, fy + 20, tokenBox.isFocused() ? COL_ACCENT : COL_LINE);
        }

        super.extractRenderState(g, mouseX, mouseY, delta);

        drawSidebar(g, mouseX, mouseY);
        drawHeader(g);
        if (view == View.SETTINGS) {
            drawSettingsInfo(g);
        } else if (view == View.TOGETHER) {
            drawTogether(g);
        } else {
            drawList(g, mouseX, mouseY);
        }

        String st = statusLine();
        if (!st.isEmpty() && !isError(st)) {
            g.text(this.font, Ui.fit(this.font, st, mainW), mainX, listTop - 11, COL_MUTED, false);
        }
        if (!st.isEmpty() && isError(st)) {
            drawErrorBox(g, st);
        }
        drawPlayer(g, mouseX, mouseY);
    }

    private void drawSidebar(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Ui.wave(g,MARGIN+16,mainTop+16,COL_ACCENT);
        if(sideWidth > 50) g.text(this.font,"Моя волна  >",MARGIN+39,mainTop+12,COL_ACCENT,false);
        for (int i = 0; i < NAV.length; i++) {
            int x = MARGIN + 6;
            int y = mainTop + 34 + i * (navHeight + 2);
            int w = sideWidth - 12;
            boolean active = view == NAV[i] || (view == View.PLAYLIST && NAV[i] == View.PLAYLISTS);
            boolean hover = mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + navHeight;
            Ui.panel(g, x, y, x + w, y + navHeight, active ? CoverCache.blend(COL_SIDE,COL_ACCENT,.14) : (hover ? COL_NAV_OVER : COL_SIDE));
            if (active) {
                g.fill(x, y+navHeight/2-4, x+2, y+navHeight/2+4, COL_ACCENT);
            }
            if(NAV[i]==View.HISTORY){
                int cx=x+17,cy=y+navHeight/2,c=active||hover?COL_ACCENT:COL_TEXT;
                for(int j=0;j<40;j++){
                    int a=cx+(int)Math.round(6*Math.cos(j*Math.PI/20)),b=cy+(int)Math.round(6*Math.sin(j*Math.PI/20));
                    g.fill(a,b,a+1,b+1,c);
                }
                g.fill(cx,cy-4,cx+1,cy+1,c);g.fill(cx,cy,cx+4,cy+1,c);
            } else Icons.draw(g, NAV_ICONS[i], x + 9, y + navHeight/2-8, 16, active || hover);
            if(sideWidth>50) g.text(this.font, NAV_LABELS[i], x + 32, y + navHeight/2-4, active ? COL_ACCENT : hover ? COL_TEXT : COL_MUTED, false);
        }
    }

    private void drawHeader(GuiGraphicsExtractor g) {
        String title = switch (view) {
            case HISTORY -> "История";
            case SEARCH -> "Поиск";
            case LIKES -> "Мне нравится";
            case PLAYLISTS -> "Плейлисты";
            case PLAYLIST -> openedPlaylist == null ? "Плейлист" : openedPlaylist.title();
            case TOGETHER -> "Слушать вместе";
            case SETTINGS -> "Настройки";
        };
        int titleMax = mainW - (view == View.PLAYLIST ? (mainW>320?248:154) : (mainW>220?148:54));
        g.text(this.font, Ui.fit(this.font, title, Math.max(60, titleMax)), mainX, mainTop + 8, COL_TEXT, false);

        int n = itemCount();
        if (n > 0 && mainW > (view == View.PLAYLIST ? 320 : 220)) {
            String range = (offset + 1) + "-" + Math.min(n, offset + rows) + " из " + n;
            int rightEdge = mainX + mainW - (view == View.PLAYLIST ? 154 : 54);
            g.text(this.font, range, rightEdge - this.font.width(range), mainTop + 8, COL_MUTED, false);
        }
    }

    private void drawSettingsInfo(GuiGraphicsExtractor g) {
        int by = tokenBlockY();
        g.text(this.font, "Токен Яндекс Музыки", mainX, by, COL_TEXT, false);
        String state = "Сейчас: " + tokenState() + (tokenNote.isEmpty() ? "" : ". Токен " + tokenNote);
        if(by+49<=mainBottom) g.text(this.font, Ui.fit(this.font, state, mainW), mainX, by + 40, COL_MUTED, false);

        int y = by + 62;
        if(y+38>mainBottom || mainW<465) return;
        g.text(this.font, "Настройки, громкость и токен хранятся в файле config/ymusic.json", mainX, y, COL_MUTED, false);
        g.text(this.font, "Перемотка: нажми на жёлтую полосу внизу. Громкость: полоска справа внизу.",
                mainX, y + 14, COL_MUTED, false);
        g.text(this.font, "Кнопки в меню появляются в левом верхнем углу при следующем открытии меню.",
                mainX, y + 28, COL_MUTED, false);
    }

    private void drawTogether(GuiGraphicsExtractor g) {
        int y = togetherY();
        ListenTogether.Role role = ListenTogether.role();
        String partner = ListenTogether.partner();
        String outgoing = ListenTogether.outgoingTo();

        if (role != ListenTogether.Role.NONE) {
            g.text(this.font, "Слушаете вместе", mainX, y, COL_ACCENT, true);
            String who = role == ListenTogether.Role.HOST
                    ? "Ты ведёшь, " + partner + " слушает за тобой"
                    : partner + " ведёт, ты слушаешь за ним";
            g.text(this.font, Ui.fit(this.font, who, mainW), mainX, y + 14, COL_TEXT, false);
        } else if (!outgoing.isEmpty()) {
            g.text(this.font, "Приглашение отправлено", mainX, y, COL_ACCENT, true);
            g.text(this.font, Ui.fit(this.font, "Жду ответа от " + outgoing, mainW), mainX, y + 14, COL_TEXT, false);
        } else {
            g.text(this.font, "Пригласить друга по нику", mainX, y, COL_TEXT, false);
        }

        String note = ListenTogether.note();
        if (!note.isEmpty()) {
            g.text(this.font, Ui.fit(this.font, note, mainW), mainX, y + 68, COL_MUTED, false);
        }

        String from = ListenTogether.pendingFrom();
        if (!from.isEmpty()) {
            g.text(this.font, Ui.fit(this.font, from + " зовёт тебя слушать вместе", mainW),
                    mainX, y + 84, COL_ACCENT, true);
        }

        int iy = y + 140 + 2 * SETTING_STEP + 6;
        if(iy+38>mainBottom || mainW<510) return;
        g.text(this.font, "Друг тоже должен поставить этот мод, иметь Яндекс Плюс и свой токен.", mainX, iy, COL_MUTED, false);
        g.text(this.font, "Приглашения идут личными сообщениями. Если твой сервер не знает команду, смени её.",
                mainX, iy + 14, COL_MUTED, false);
        g.text(this.font, "Музыка у каждого идёт со своего аккаунта: друг получает только номер трека и позицию.",
                mainX, iy + 28, COL_MUTED, false);
    }

    private void drawList(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Track playing = PlayQueue.current();
        int n = itemCount();

        for (int i = 0; i < rows; i++) {
            int idx = offset + i;
            if (idx >= n) {
                break;
            }
            int y = listTop + i * ROW_H;
            boolean hover = mouseX >= mainX && mouseX < mainX + mainW && mouseY >= y && mouseY < y + ROW_H - 2;

            if (view == View.PLAYLISTS) {
                PlaylistInfo p = playlists.get(idx);
                if(hover) Ui.panel(g,mainX,y,mainX+mainW,y+ROW_H-2,COL_ROW_HOVER);
                Ui.drawCover(g, p.coverUrl(), mainX + 6, y + 4, 26, COL_PLACEHOLDER);
                g.text(this.font, Ui.fit(this.font, p.title(), mainW - 110), mainX + 40, y + 13, COL_TEXT, false);
                String count = p.trackCount() + " тр.";
                g.text(this.font, count, mainX + mainW - 8 - this.font.width(count), y + 13, COL_MUTED, false);
            } else {
                Track t = currentTracks().get(idx);
                boolean isPlaying = playing != null && playing.id().equals(t.id());
                if(hover || isPlaying) Ui.panel(g,mainX, y, mainX + mainW, y + ROW_H - 2,
                        isPlaying ? CoverCache.blend(0xff11151b,COL_ACCENT,.12) : (hover ? COL_ROW_HOVER : COL_ROW));
                if (isPlaying) {
                    Ui.wave(g,mainX+mainW-98,y+17,COL_ACCENT);
                }
                Ui.drawCover(g, t.coverUrl(), mainX + 6, y + 4, 26, COL_PLACEHOLDER);
                g.text(this.font, Ui.fit(this.font, t.title(), mainW - 110), mainX + 40, y + 6, isPlaying ? COL_ACCENT : COL_TEXT, false);
                artistLink(g,t,mainX+40,y+18,mainW-110,mouseX,mouseY);
                Icons.draw(g,Icon.HEART,mainX+mainW-39,y+9,16,hover&&mouseX>=mainX+mainW-40);
                g.text(font,"+",mainX+mainW-13,y+13,COL_ACCENT,false);
                String time = Ui.formatTime(t.durationMs());
                g.text(this.font, time, mainX + mainW - 46 - this.font.width(time), y + 13, COL_MUTED, false);
            }
        }

        if (n == 0 && statusLine().isEmpty()) {
            String hint = emptyHint();
            if (!hint.isEmpty()) {
                Ui.wave(g,mainX+mainW/2-7,listTop+10,COL_ACCENT);
                g.text(this.font, hint, mainX + mainW / 2 - this.font.width(hint) / 2, listTop + 24, COL_MUTED, false);
            }
        }
    }

    private String emptyHint() {
        return switch (view) {
            case HISTORY -> "Здесь появятся прослушанные треки";
            case SEARCH -> "Найди трек или исполнителя";
            case LIKES -> likedTracks == null ? "" : "В «Мне нравится» пока пусто";
            case PLAYLISTS -> playlists == null ? "" : "Плейлистов пока нет";
            case PLAYLIST -> "В плейлисте нет доступных треков";
            case TOGETHER, SETTINGS -> "";
        };
    }

    private void drawPlayer(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Track now = AudioPlayer.nowTrack();
        if (now == null) {
            now = PlayQueue.current();
        }
        if(width>=450) Ui.drawCover(g, now == null ? null : now.coverUrl(), MARGIN + 12, playerTop + 5, 32, COL_PLACEHOLDER);

        int infoX = MARGIN + (width>=450?64:8);
        int infoW = Math.max(10, ctrlX - 4 - infoX);
        if (now == null) {
            g.text(this.font, Ui.fit(this.font,"Ничего не играет",infoW), infoX, playerTop + 14, COL_MUTED, false);
        } else {
            g.text(this.font, Ui.fit(this.font, now.title(), infoW), infoX, playerTop + 14, COL_TEXT, false);
            artistLink(g,now,infoX,playerTop+28,infoW,mouseX,mouseY);
        }

        // кнопки в виде иконок
        int cy = playerTop + 6;
        icon(g, Icon.PREV, ctrlX, cy, mouseX, mouseY);
        boolean paused = AudioPlayer.isPaused() || (AudioPlayer.nowTrack() == null);
        icon(g, paused ? Icon.PLAY_CIRCLE : Icon.PAUSE_CIRCLE, ctrlX + 40, cy, mouseX, mouseY);
        icon(g, Icon.NEXT, ctrlX + 80, cy, mouseX, mouseY);
        icon(g, Icon.STOP, ctrlX + 120, cy, mouseX, mouseY);

        // полоса прогресса
        int barY = playerTop + 48;
        boolean barHover = mouseX >= barX && mouseX < barX + barW
                && mouseY >= playerTop + 40 && mouseY < playerTop + 56;
        int barH = barHover ? 4 : 2;
        int barTop = barY - (barH - 4) / 2;
        g.fill(barX, barTop, barX + barW, barTop + barH, COL_LINE);
        if (now != null) {
            long total = Math.max(1L, now.durationMs());
            long elapsed = Math.min(total, AudioPlayer.elapsedMs());
            int filled = (int) (barW * elapsed / total);
            g.fill(barX, barTop, barX + filled, barTop + barH, COL_ACCENT);
            if (barHover) {
                g.fill(barX + filled - 2, barTop - 2, barX + filled + 2, barTop + barH + 2, COL_TEXT);
            }
            String left = Ui.formatTime(elapsed);
            String right = Ui.formatTime(now.durationMs());
            g.text(this.font, left, barX - 6 - this.font.width(left), barY - 2, COL_MUTED, false);
            g.text(this.font, right, barX + barW + 6, barY - 2, COL_MUTED, false);
        }

        // громкость
        boolean muted = AudioPlayer.isMuted();
        boolean iconHover = mouseX >= sliderX - 24 && mouseX < sliderX - 4
                && mouseY >= playerTop + 24 && mouseY < playerTop + 44;
        Icons.draw(g, muted ? Icon.MUTE : Icon.VOLUME, sliderX - 22, playerTop + 26, 16, iconHover);
        int sy = playerTop + 30;
        g.fill(sliderX, sy, sliderX + volumeWidth, sy + 4, COL_LINE);
        int vf = (int) (volumeWidth * AudioPlayer.getVolume());
        g.fill(sliderX, sy, sliderX + vf, sy + 4, COL_ACCENT);
        g.fill(sliderX + vf - 2, sy - 3, sliderX + vf + 2, sy + 7, COL_TEXT);
        String vol = Math.round(AudioPlayer.getVolume() * 100) + "%";
        if(width>=410) g.text(this.font, vol, sliderX + volumeWidth + 8, sy - 2, COL_MUTED, false);
    }

    private void icon(GuiGraphicsExtractor g, Icon icon, int x, int y, int mouseX, int mouseY) {
        boolean hover = mouseX >= x && mouseX < x + 32 && mouseY >= y && mouseY < y + 32;
        if(icon==Icon.PLAY_CIRCLE || icon==Icon.PAUSE_CIRCLE)
            Icons.draw(g,icon,x,y,32,!hover);
        else Icons.draw(g,icon,x+6,y+6,20,hover);
    }

    private void drawErrorBox(GuiGraphicsExtractor g, String text) {
        List<String> lines = wrap(text, mainW - 14, 7);
        int boxH = lines.size() * 11 + 8;
        int bottom = mainBottom;
        int top = bottom - boxH;
        g.fill(mainX, top, mainX + mainW, bottom, 0xFF3A1A1A);
        g.fill(mainX, top, mainX + 3, bottom, COL_ERROR);
        for (int i = 0; i < lines.size(); i++) {
            g.text(this.font, lines.get(i), mainX + 8, top + 5 + i * 11, 0xFFFF9A9A, false);
        }
    }

    private List<String> wrap(String s, int maxWidth, int maxLines) {
        List<String> out = new ArrayList<>();
        String cur = "";
        for (String word : s.split(" ")) {
            String trial = cur.isEmpty() ? word : cur + " " + word;
            if (this.font.width(trial) <= maxWidth) {
                cur = trial;
                continue;
            }
            if (!cur.isEmpty()) {
                out.add(cur);
                cur = "";
            }
            String w = word;
            while (this.font.width(w) > maxWidth) {
                int cut = w.length();
                while (cut > 1 && this.font.width(w.substring(0, cut)) > maxWidth) {
                    cut--;
                }
                out.add(w.substring(0, cut));
                w = w.substring(cut);
            }
            cur = w;
        }
        if (!cur.isEmpty()) {
            out.add(cur);
        }
        return out.size() > maxLines ? new ArrayList<>(out.subList(0, maxLines)) : out;
    }

    // ================================================================ действия

    /** Колесо мыши листает список. Метод без @Override, чтобы сборка не зависела от точной сигнатуры. */
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scrollBy(scrollY < 0 ? 3 : -3);
        return true;
    }

    private void seekFromMouse() {
        Track now = AudioPlayer.nowTrack();
        if (now == null) {
            return;
        }
        double f = Math.max(0.0, Math.min(1.0, (lastMouseX - barX) / (double) barW));
        PlayQueue.seek((long) (f * now.durationMs()));
    }

    private void volumeFromMouse() {
        double f = Math.max(0.0, Math.min(1.0, (lastMouseX - sliderX) / (double) volumeWidth));
        // у краёв полоски округляем до 0 и 100%, чтобы было легко попасть
        float v = f < 0.04 ? 0f : (f > 0.96 ? 1f : (float) f);
        AudioPlayer.setVolume(v);
        saveVolume();
    }

    private void toggleMute() {
        AudioPlayer.toggleMute();
        saveVolume();
    }

    private void saveVolume() {
        YmusicMod.config.volume = AudioPlayer.getVolume();
        YmusicMod.config.save();
    }

    private void scrollBy(int delta) {
        int max = Math.max(0, itemCount() - rows);
        int next = Math.max(0, Math.min(max, offset + delta));
        if (next != offset) {
            offset = next;
            rebuild();
        }
    }

    private void switchView(View target) {
        view = target;
        offset = 0;
        status = "";
        rebuild();
    }

    private void openPlaylist(PlaylistInfo p) {
        openedPlaylist = p;
        playlistTracks = new ArrayList<>();
        view = View.PLAYLIST;
        offset = 0;
        rebuild();
        YandexMusicApi api = apiOrNull();
        if (api == null) {
            return;
        }
        load("Загружаю плейлист...", () -> api.playlistTracks(p), res -> {
            if (openedPlaylist == p) {
                playlistTracks = new ArrayList<>(res);
            }
        });
    }

    void query(String value){
        switchView(View.SEARCH);searchBox.setValue(value);search();
    }
    private void search() {
        String q = searchBox == null ? "" : searchBox.getValue().trim();
        if (q.isEmpty()) {
            return;
        }
        searchDraft = q;
        var cfg=YmusicMod.config;cfg.queries.remove(q);cfg.queries.addFirst(q);
        while(cfg.queries.size()>20)cfg.queries.removeLast();cfg.save();
        YandexMusicApi api = apiOrNull();
        if (api == null) {
            return;
        }
        offset = 0;
        load("Ищу...", () -> api.search(q), res -> {
            searchResults = new ArrayList<>(res);
            status = res.isEmpty() ? "Ничего не найдено" : "";
        });
    }

    /** Подгружает «Мне нравится» и плейлисты, когда их вкладка открыта впервые. */
    private void ensureLoaded() {
        if (view == View.LIKES && likedTracks == null && !likesLoading) {
            YandexMusicApi api = apiOrNull();
            if (api != null) {
                likesLoading = true;
                load("Загружаю «Мне нравится»...", () -> api.likedTracks(), res -> {
                    likedTracks = new ArrayList<>(res);
                    likesLoading = false;
                });
            }
        }
        if (view == View.PLAYLISTS && playlists == null && !playlistsLoading) {
            YandexMusicApi api = apiOrNull();
            if (api != null) {
                playlistsLoading = true;
                load("Загружаю плейлисты...", () -> api.playlists(), res -> {
                    playlists = new ArrayList<>(res);
                    playlistsLoading = false;
                });
            }
        }
    }

    private <T> void load(String message, Callable<T> job, Consumer<T> done) {
        status = message;
        CompletableFuture.supplyAsync(() -> {
            try {
                return job.call();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).whenComplete((res, err) -> Minecraft.getInstance().execute(() -> {
            likesLoading = false;
            playlistsLoading = false;
            if (err != null) {
                status = "Ошибка: " + PlayQueue.rootMessage(err);
                return;
            }
            status = "";
            done.accept(res);
            rebuild();
        }));
    }

    private YandexMusicApi apiOrNull() {
        String token = YmusicMod.config.token == null ? "" : YmusicMod.config.token.trim();
        if (token.isEmpty()) {
            status = "Впиши токен в config/ymusic.json и перезапусти игру";
            return null;
        }
        return new YandexMusicApi(token);
    }

    private void rebuild() {
        if (searchBox != null) {
            searchDraft = searchBox.getValue();
        }
        if (tokenBox != null) {
            tokenDraft = tokenBox.getValue();
        }
        if (friendBox != null) {
            friendDraft = friendBox.getValue();
        }
        rebuildWidgets();
    }

    // ================================================================ данные

    private List<Track> currentTracks() {
        return switch (view) {
            case HISTORY -> recent;
            case SEARCH -> searchResults;
            case LIKES -> likedTracks == null ? List.of() : likedTracks;
            case PLAYLIST -> playlistTracks;
            case PLAYLISTS, TOGETHER, SETTINGS -> List.of();
        };
    }

    private int itemCount() {
        if (view == View.PLAYLISTS) {
            return playlists == null ? 0 : playlists.size();
        }
        return currentTracks().size();
    }

    private String statusLine() {
        String e = AudioPlayer.lastError();
        if (!e.isEmpty()) {
            return "Ошибка воспроизведения: " + e;
        }
        e = PlayQueue.error();
        if (!e.isEmpty()) {
            return e;
        }
        if (PlayQueue.isLoading()) {
            return "Загружаю трек...";
        }
        return status;
    }

    private static boolean isError(String s) {
        return s.startsWith("Ошибка") || s.startsWith("Не удалось") || s.startsWith("Впиши");
    }
}

