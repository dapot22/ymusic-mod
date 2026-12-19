package com.example.ymusic;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Минимальный клиент неофициального API Яндекс Музыки. */
public final class YandexMusicApi {
    public record Track(String id, String title, String artists, long durationMs, String coverUrl,List<Artist> credits) {}
    public record Artist(String id,String name,String image){}
    public record Album(String id,String title,String year,String image){}
    public record Page(List<Track> tracks,List<Album> albums,boolean more){}
    Page catalogue(Artist artist,Album album,boolean releases,int page)throws Exception{
        String path=album!=null?"/albums/"+album.id()+"/with-tracks":
            "/artists/"+artist.id()+(releases?"/direct-albums":"/tracks")+"?page="+page+"&page-size=40";
        var root=JsonParser.parseString(get(BASE+path)).getAsJsonObject().getAsJsonObject("result");
        return parsePage(root,album!=null,releases,page);
    }
    static Page parsePage(JsonObject root,boolean detail,boolean releases,int page){
        List<Track> tracks=new ArrayList<>();
        List<Album> albums=new ArrayList<>();
        JsonArray entries=new JsonArray();
        if(detail){
            for(var disc:root.getAsJsonArray("volumes"))entries.addAll(disc.getAsJsonArray());
        }else entries=root.getAsJsonArray(releases?"albums":"tracks");
        for(var entry:entries){
            if(!entry.isJsonObject())continue;
            var obj=entry.getAsJsonObject();
            if(releases&&!detail){
                String id=str(obj,"id","");
                if(id.matches("[0-9]+"))albums.add(new Album(id,str(obj,"title","Альбом"),str(obj,"year",""),coverOf(obj)));
            }else{
                Track t=parseTrack(obj);
                if(t!=null)tracks.add(t);
            }
        }
        var pager=root.getAsJsonObject("pager");
        boolean more=!detail && entries.size()>0 && (pager==null || !pager.has("total") ? entries.size()>=40 :
            (long)(page+1)*(pager.has("perPage")?pager.get("perPage").getAsInt():40)<pager.get("total").getAsLong());
        return new Page(tracks,albums,more);
    }

    public record PlaylistInfo(long ownerUid, long kind, String title, int trackCount, String coverUrl) {}

    private static final String BASE = "https://api.music.yandex.net";
    private static final String SIGN_SALT = "XGRlBW9FXlekgbPrRHuSiA";
    /** Сколько треков максимум загружаем из «Мне нравится» и из одного плейлиста. */
    private static final int MAX_TRACKS = 1000;

    private static final Map<String, Long> UIDS = new ConcurrentHashMap<>();

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(10))
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    private final String token;

    public YandexMusicApi(String token) {
        this.token = token;
    }

    // ---------------------------------------------------------------- поиск

    public List<Track> search(String text) throws IOException, InterruptedException {
        String url = BASE + "/search?text=" + URLEncoder.encode(text, StandardCharsets.UTF_8)
                + "&nocorrect=false&type=track&page=0&playlist-in-best=true";
        JsonObject result = JsonParser.parseString(get(url)).getAsJsonObject().getAsJsonObject("result");
        List<Track> out = new ArrayList<>();
        if (result == null || !result.has("tracks")) {
            return out;
        }
        JsonObject tracks = result.getAsJsonObject("tracks");
        if (!tracks.has("results")) {
            return out;
        }
        for (JsonElement el : tracks.getAsJsonArray("results")) {
            Track t = parseTrack(el.getAsJsonObject());
            if (t != null) {
                out.add(t);
            }
        }
        return out;
    }

    // ---------------------------------------------------------- коллекция

    /** Номер аккаунта (нужен для запросов «Мне нравится» и плейлистов). */
    public long accountUid() throws IOException, InterruptedException {
        Long cached = UIDS.get(token);
        if (cached != null) {
            return cached;
        }
        JsonObject account = JsonParser.parseString(get(BASE + "/account/status")).getAsJsonObject()
                .getAsJsonObject("result").getAsJsonObject("account");
        long uid = account.get("uid").getAsLong();
        UIDS.put(token, uid);
        return uid;
    }

    /** Понравившиеся треки, самые новые первыми. */
    public List<Track> likedTracks() throws IOException, InterruptedException {
        long uid = accountUid();
        JsonObject library = JsonParser.parseString(get(BASE + "/users/" + uid + "/likes/tracks"))
                .getAsJsonObject().getAsJsonObject("result").getAsJsonObject("library");
        List<JsonObject> shorts = new ArrayList<>();
        if (library != null && library.has("tracks")) {
            for (JsonElement e : library.getAsJsonArray("tracks")) {
                shorts.add(e.getAsJsonObject());
            }
        }
        shorts.sort((a, b) -> timestampOf(b).compareTo(timestampOf(a)));
        List<String> ids = new ArrayList<>();
        for (JsonObject o : shorts) {
            ids.add(shortId(o));
            if (ids.size() >= MAX_TRACKS) {
                break;
            }
        }
        return fetchTracks(ids);
    }

    /** Список плейлистов аккаунта. */
    public List<PlaylistInfo> playlists() throws IOException, InterruptedException {
        long uid = accountUid();
        JsonArray arr = JsonParser.parseString(get(BASE + "/users/" + uid + "/playlists/list"))
                .getAsJsonObject().getAsJsonArray("result");
        List<PlaylistInfo> out = new ArrayList<>();
        if (arr == null) {
            return out;
        }
        for (JsonElement el : arr) {
            JsonObject p = el.getAsJsonObject();
            if (!p.has("kind")) {
                continue;
            }
            long kind = p.get("kind").getAsLong();
            String title = str(p, "title", "Без названия");
            int count = p.has("trackCount") && !p.get("trackCount").isJsonNull() ? p.get("trackCount").getAsInt() : 0;
            long owner = uid;
            if (p.has("owner") && p.get("owner").isJsonObject() && p.getAsJsonObject("owner").has("uid")) {
                owner = p.getAsJsonObject("owner").get("uid").getAsLong();
            }
            out.add(new PlaylistInfo(owner, kind, title, count, playlistCover(p)));
        }
        return out;
    }

    /** Треки плейлиста в том порядке, в каком они лежат в плейлисте. */
    public List<Track> playlistTracks(PlaylistInfo playlist) throws IOException, InterruptedException {
        String url = BASE + "/users/" + playlist.ownerUid() + "/playlists/" + playlist.kind();
        JsonObject result = JsonParser.parseString(get(url)).getAsJsonObject().getAsJsonObject("result");
        List<String> order = new ArrayList<>();
        Map<String, Track> known = new HashMap<>();
        List<String> missing = new ArrayList<>();
        if (result != null && result.has("tracks")) {
            for (JsonElement e : result.getAsJsonArray("tracks")) {
                JsonObject o = e.getAsJsonObject();
                if (order.size() >= MAX_TRACKS) {
                    break;
                }
                String full = shortId(o);
                String plain = plainId(full);
                order.add(plain);
                Track embedded = null;
                if (o.has("track") && o.get("track").isJsonObject()) {
                    embedded = parseTrack(o.getAsJsonObject("track"));
                }
                if (embedded != null) {
                    known.put(plain, embedded);
                } else {
                    missing.add(full);
                }
            }
        }
        for (Track t : fetchTracks(missing)) {
            known.put(t.id(), t);
        }
        List<Track> out = new ArrayList<>();
        for (String id : order) {
            Track t = known.get(id);
            if (t != null) {
                out.add(t);
            }
        }
        return out;
    }

    /** Полные данные о треках по их номерам (пачками по 100). */
    public List<Track> fetchTracks(List<String> ids) throws IOException, InterruptedException {
        Map<String, Track> byId = new HashMap<>();
        for (int i = 0; i < ids.size(); i += 100) {
            List<String> chunk = ids.subList(i, Math.min(ids.size(), i + 100));
            String body = "track-ids=" + URLEncoder.encode(String.join(",", chunk), StandardCharsets.UTF_8)
                    + "&with-positions=false";
            JsonArray arr = JsonParser.parseString(post(BASE + "/tracks", body))
                    .getAsJsonObject().getAsJsonArray("result");
            if (arr != null) {
                for (JsonElement e : arr) {
                    Track t = parseTrack(e.getAsJsonObject());
                    if (t != null) {
                        byId.put(t.id(), t);
                    }
                }
            }
        }
        List<Track> out = new ArrayList<>();
        for (String id : ids) {
            Track t = byId.get(plainId(id));
            if (t != null) {
                out.add(t);
            }
        }
        return out;
    }

    // ------------------------------------------------------------- звук

    /** Возвращает прямую ссылку на mp3 (лучший доступный битрейт, без коротких превью). */
    public String resolveStreamUrl(String trackId) throws IOException, InterruptedException {
        JsonArray variants = JsonParser.parseString(get(BASE + "/tracks/" + trackId + "/download-info"))
                .getAsJsonObject().getAsJsonArray("result");

        String infoUrl = null;
        int bestBitrate = -1;
        for (JsonElement el : variants) {
            JsonObject v = el.getAsJsonObject();
            if (!"mp3".equals(v.get("codec").getAsString())) {
                continue;
            }
            if (v.has("preview") && v.get("preview").getAsBoolean()) {
                continue;
            }
            int bitrate = v.get("bitrateInKbps").getAsInt();
            if (bitrate > bestBitrate) {
                bestBitrate = bitrate;
                infoUrl = v.get("downloadInfoUrl").getAsString();
            }
        }
        if (infoUrl == null) {
            throw new IOException("нет полного mp3-потока (проверь подписку Плюс)");
        }
        YmusicMod.LOGGER.info("Трек {}: mp3 {} кбит/с", trackId, bestBitrate);

        String xml = get(infoUrl);
        String host = tag(xml, "host");
        String path = tag(xml, "path");
        String ts = tag(xml, "ts");
        String s = tag(xml, "s");

        String sign = md5(SIGN_SALT + path.substring(1) + s);
        return "https://" + host + "/get-mp3/" + sign + "/" + ts + path;
    }

    // ---------------------------------------------------- разбор ответов

    static final String[] MOODS={"Моя волна","Весёлое","Грустное","Спокойное","Энергичное","Романтика","Фокус"};
    private static final String[] QUERIES={"","Весёлые песни","Грустные песни","Спокойная музыка","Энергичная музыка","Романтические песни","Музыка для концентрации"};
    List<Track> moodTracks(int choice,int batch,String previous)throws Exception{
        String query=URLEncoder.encode(QUERIES[choice],StandardCharsets.UTF_8);
        var result=JsonParser.parseString(get(BASE+"/search?type=playlist&page=0&text="+query))
            .getAsJsonObject().getAsJsonObject("result");
        var section=result.getAsJsonObject("playlists");
        if(section==null||!section.has("results"))throw new IOException("Нет подборок для этого настроения");
        var items=section.getAsJsonArray("results");
        int count=Math.min(8,items.size());
        for(int k=0;k<Math.min(3,count);k++){
            var p=items.get((batch+k)%count).getAsJsonObject();
            if(!p.has("kind")||!p.has("owner")||!p.get("owner").isJsonObject())continue;
            var owner=p.getAsJsonObject("owner");
            if(!owner.has("uid"))continue;
            var info=new PlaylistInfo(owner.get("uid").getAsLong(),p.get("kind").getAsLong(),str(p,"title",""),0,null);
            try{
                var songs=new ArrayList<>(playlistTracks(info));
                songs.removeIf(t->t.id().equals(previous));
                java.util.Collections.shuffle(songs);
                if(!songs.isEmpty())return songs.subList(0,Math.min(30,songs.size()));
            }catch(IOException ignored){}
        }
        throw new IOException("Нет доступных песен в подборках");
    }

    List<Track> wave(String previous) throws Exception {
        var result=JsonParser.parseString(get(BASE+"/rotor/station/user:onyourwave/tracks?settings2=true"+
            (previous.isEmpty()?"":"&queue="+URLEncoder.encode(previous,StandardCharsets.UTF_8)))).getAsJsonObject().getAsJsonObject("result");
        List<Track> out=new ArrayList<>();
        for(var item:result.getAsJsonArray("sequence")){
            var obj=item.getAsJsonObject().getAsJsonObject("track");
            if(obj==null)continue;
            Track t=parseTrack(obj);
            if(t!=null && !t.id().equals(previous))out.add(t);
        }
        if(out.isEmpty())throw new IOException("Нет новых рекомендаций");
        return out;
    }

    boolean toggleLike(String id) throws Exception {
        String base=BASE+"/users/"+accountUid()+"/likes/tracks";
        var library=JsonParser.parseString(get(base)).getAsJsonObject().getAsJsonObject("result").getAsJsonObject("library");
        boolean add=true;
        for(var entry:library.getAsJsonArray("tracks"))
            if(entry.getAsJsonObject().get("id").getAsString().equals(id)){add=false;break;}
        var response=JsonParser.parseString(post(base+(add?"/add-multiple":"/remove"),"track-ids="+URLEncoder.encode(id,StandardCharsets.UTF_8))).getAsJsonObject();
        if(!response.has("result"))throw new IOException("Лайк не сохранён");
        return add;
    }

    private static Track parseTrack(JsonObject o) {
        if (!o.has("id") || o.get("id").isJsonNull()) {
            return null;
        }
        if (o.has("available") && !o.get("available").isJsonNull() && !o.get("available").getAsBoolean()) {
            return null;
        }
        String id = o.get("id").getAsString();
        String title = str(o, "title", "?");
        List<Artist> credits=new ArrayList<>();
        StringBuilder artists = new StringBuilder();
        if (o.has("artists") && o.get("artists").isJsonArray()) {
            for (JsonElement a : o.getAsJsonArray("artists")) {
                JsonObject ao = a.getAsJsonObject();
                if (!ao.has("name")) {
                    continue;
                }
                if (!artists.isEmpty()) {
                    artists.append(", ");
                }
                artists.append(ao.get("name").getAsString());
                credits.add(new Artist(str(ao,"id",""),str(ao,"name",""),playlistCover(ao)));
            }
        }
        long duration = o.has("durationMs") && !o.get("durationMs").isJsonNull() ? o.get("durationMs").getAsLong() : 0L;
        return new Track(id, title, artists.isEmpty() ? "?" : artists.toString(), duration, coverOf(o),List.copyOf(credits));
    }

    private static String coverOf(JsonObject track) {
        String cover = null;
        if (track.has("coverUri") && !track.get("coverUri").isJsonNull()) {
            cover = track.get("coverUri").getAsString();
        } else if (track.has("albums") && track.get("albums").isJsonArray()
                && track.getAsJsonArray("albums").size() > 0) {
            JsonObject album = track.getAsJsonArray("albums").get(0).getAsJsonObject();
            if (album.has("coverUri") && !album.get("coverUri").isJsonNull()) {
                cover = album.get("coverUri").getAsString();
            }
        }
        return artwork(cover);
    }

    private static String playlistCover(JsonObject playlist) {
        if (!playlist.has("cover") || !playlist.get("cover").isJsonObject()) {
            return null;
        }
        JsonObject c = playlist.getAsJsonObject("cover");
        String uri = null;
        if (c.has("uri") && !c.get("uri").isJsonNull()) {
            uri = c.get("uri").getAsString();
        } else if (c.has("itemsUri") && c.get("itemsUri").isJsonArray() && c.getAsJsonArray("itemsUri").size() > 0) {
            uri = c.getAsJsonArray("itemsUri").get(0).getAsString();
        }
        return artwork(uri);
    }
    private static String artwork(String uri){
        if(uri==null||uri.isBlank())return null;
        return "https://"+uri.replaceFirst("^(https?:)?//","").replace("%%","200x200");
    }

    private static String str(JsonObject o, String key, String fallback) {
        return o.has(key) && !o.get(key).isJsonNull() ? o.get(key).getAsString() : fallback;
    }

    private static String timestampOf(JsonObject o) {
        return str(o, "timestamp", "");
    }

    /** "id:albumId", если альбом известен, иначе просто "id". */
    private static String shortId(JsonObject o) {
        String id = o.get("id").getAsString();
        if (o.has("albumId") && !o.get("albumId").isJsonNull()) {
            return id + ":" + o.get("albumId").getAsString();
        }
        return id;
    }

    private static String plainId(String id) {
        int i = id.indexOf(':');
        return i < 0 ? id : id.substring(0, i);
    }

    // -------------------------------------------------------------- сеть

    private HttpRequest.Builder builder(String url) {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(url))
                .timeout(Duration.ofSeconds(20))
                .header("X-Yandex-Music-Client", "YandexMusicAndroid/24023231")
                .header("User-Agent", "Yandex-Music-API");
        String host = URI.create(url).getHost();
        if (host != null && (host.endsWith(".yandex.net") || host.endsWith(".yandex.ru"))) {
            b.header("Authorization", "OAuth " + token);
        }
        return b;
    }

    private String get(String url) throws IOException, InterruptedException {
        return send(builder(url).build());
    }

    private String post(String url, String formBody) throws IOException, InterruptedException {
        return send(builder(url)
                .header("Content-Type", "application/x-www-form-urlencoded")
                .POST(HttpRequest.BodyPublishers.ofString(formBody))
                .build());
    }

    private String send(HttpRequest request) throws IOException, InterruptedException {
        HttpResponse<String> resp = HTTP.send(request, HttpResponse.BodyHandlers.ofString());
        int code = resp.statusCode();
        if (code == 401 || code == 403) {
            throw new IOException("токен не подошёл (HTTP " + code + ")");
        }
        if (code != 200) {
            throw new IOException("Яндекс ответил HTTP " + code);
        }
        return resp.body();
    }

    private static String tag(String xml, String name) throws IOException {
        Matcher m = Pattern.compile("<" + name + ">(.*?)</" + name + ">", Pattern.DOTALL).matcher(xml);
        if (!m.find()) {
            throw new IOException("неожиданный ответ сервера (нет поля " + name + ")");
        }
        return m.group(1).trim();
    }

    private static String md5(String s) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            return HexFormat.of().formatHex(md.digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
