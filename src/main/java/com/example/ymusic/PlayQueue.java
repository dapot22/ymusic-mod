package com.example.ymusic;

import com.example.ymusic.YandexMusicApi.Track;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** Очередь треков: следующий/предыдущий и автопереход после окончания трека. */
public final class PlayQueue {
    private static volatile List<Track> tracks = List.of();
    private static volatile int index = -1;
    private static volatile boolean loading;
    private static volatile String error = "";
    private static volatile int ticket;

    static boolean wave;
    static int mood,round;
    static synchronized void startWave(){
        wave=true;
        mood=YmusicMod.config.mood;round=0;
        requestWave("");
    }
    private static void requestWave(String previous){
        int seq=++ticket,choice=mood,batch=round++;
        loading=true;
        error="";
        String key=YmusicMod.config.token.trim();
        CompletableFuture.supplyAsync(()->{
            try{var api=new YandexMusicApi(key);return choice==0?api.wave(previous):api.moodTracks(choice,batch,previous);}
            catch(Exception e){throw new RuntimeException(e);}
        }).whenComplete((list,ex)->{
            synchronized(PlayQueue.class){
                if(ticket!=seq)return;
                loading=false;
                if(ex!=null){error="Не удалось загрузить волну: "+rootMessage(ex);wave=false;return;}
                tracks=List.copyOf(list);
                play(0);
            }
        });
    }
    static synchronized List<Track> list(){return tracks;}
    static synchronized int position(){return index;}
    static synchronized void select(int i){play(i);}
    static synchronized void add(Track t){
        if(t==null)return;
        var copy=new java.util.ArrayList<>(tracks);
        copy.add(t);tracks=List.copyOf(copy);
    }
    static synchronized void edit(int i,int delta){
        if(i<0||i>=tracks.size())return;
        var copy=new java.util.ArrayList<>(tracks);
        if(delta==0){
            if(i==index)return;
            copy.remove(i);if(index>i)index--;
        }else{
            int j=i+delta;if(j<0||j>=copy.size())return;
            java.util.Collections.swap(copy,i,j);
            if(index==i)index=j;else if(index==j)index=i;
        }
        tracks=List.copyOf(copy);
    }
    static synchronized void context(int value){
        wave=true;mood=value;round=0;requestWave("");
    }
    static synchronized void advance(boolean automatic){
        var c=YmusicMod.config;
        if(automatic&&ListenTogether.role()==ListenTogether.Role.GUEST)return;
        if(automatic&&c.repeat==1&&index>=0){play(index);return;}
        if(c.shuffle&&tracks.size()>1){
            play((index+1+java.util.concurrent.ThreadLocalRandom.current().nextInt(tracks.size()-1))%tracks.size());return;
        }
        if(index+1<tracks.size())play(index+1);
        else if(wave&&!loading)requestWave(current()==null?"":current().id());
        else if(c.repeat==2&&!tracks.isEmpty())play(0);
    }
    private PlayQueue() {}

    public static synchronized void start(List<Track> list, int startIndex) {
        wave=false;
        tracks = List.copyOf(list);
        play(startIndex);
    }

    public static synchronized void next() {
        if(wave && !YmusicMod.config.shuffle && index+1>=tracks.size()){
            if(!loading) requestWave(current()==null?"":current().id());
            return;
        }
        Features.skip();advance(false);
    }

    public static synchronized void prev() {
        play(index - 1);
    }

    /** Перематывает текущий трек на позицию ms. */
    public static synchronized void seek(long ms) {
        Track t = AudioPlayer.nowTrack();
        if (t == null) {
            return;
        }
        String token = YmusicMod.config.token == null ? "" : YmusicMod.config.token.trim();
        if (token.isEmpty()) {
            return;
        }
        long target = Math.max(0L, Math.min(ms, Math.max(0L, t.durationMs() - 1500L)));
        boolean paused = AudioPlayer.isPaused();
        int myTicket = ++ticket;
        loading = true;
        error = "";
        CompletableFuture.supplyAsync(() -> {
            try {
                // ссылка на mp3 живёт недолго, поэтому для перемотки берём новую
                return new YandexMusicApi(token).resolveStreamUrl(t.id());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).whenComplete((url, err) -> {
            if (myTicket != ticket) {
                return;
            }
            loading = false;
            if (err != null) {
                error = "Не удалось перемотать: " + rootMessage(err);
                return;
            }
            AudioPlayer.play(url, t, PlayQueue::onEnded, target, paused);
        });
    }

    public static synchronized void stopAll() {
        wave=false;
        ticket++;
        loading = false;
        index = -1;
        error = "";
        AudioPlayer.stop();
        AudioPlayer.clearError();
    }

    public static Track current() {
        List<Track> list = tracks;
        int i = index;
        return (i >= 0 && i < list.size()) ? list.get(i) : null;
    }

    public static boolean isLoading() {
        return loading;
    }

    public static void clearError() {
        error = "";
    }

    public static String error() {
        return error;
    }

    /** Запускает один трек с нужной позиции (для совместного прослушивания). */
    public static synchronized void startAt(Track track, long startMs, boolean paused) {
        wave=false;
        tracks = List.of(track);
        play(0, startMs, paused);
    }

    private static void play(int i) {
        play(i, 0L, false);
    }

    private static void play(int i, long startMs, boolean paused) {
        if (i < 0 || i >= tracks.size()) {
            return;
        }
        String token = YmusicMod.config.token == null ? "" : YmusicMod.config.token.trim();
        if (token.isEmpty()) {
            error = "Впиши токен в config/ymusic.json и перезапусти игру";
            return;
        }
        index = i;
        Track t = tracks.get(i);
        int myTicket = ++ticket;
        loading = true;
        error = "";
        AudioPlayer.clearError();
        CompletableFuture.supplyAsync(() -> {
            try {
                return new YandexMusicApi(token).resolveStreamUrl(t.id());
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        }).whenComplete((url, err) -> {
            if (myTicket != ticket) {
                return;
            }
            loading = false;
            if (err != null) {
                error = "Не удалось получить ссылку: " + rootMessage(err);
                return;
            }
            if(myTicket==ticket)AudioPlayer.transition(url,t,PlayQueue::onEnded,startMs,paused);
        });
    }

    private static synchronized void onEnded() {
        if(!loading)advance(true);
    }

    static String rootMessage(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }
}
