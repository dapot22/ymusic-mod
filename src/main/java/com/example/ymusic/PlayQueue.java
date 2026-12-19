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

    private static boolean wave;
    private static int mood,round;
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
    private PlayQueue() {}

    public static synchronized void start(List<Track> list, int startIndex) {
        wave=false;
        tracks = List.copyOf(list);
        play(startIndex);
    }

    public static synchronized void next() {
        if(wave && index+1>=tracks.size()){
            if(!loading) requestWave(current()==null?"":current().id());
            return;
        }
        play(index + 1);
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
            AudioPlayer.play(url, t, PlayQueue::onEnded, startMs, paused);
        });
    }

    private static void onEnded() {
        next();
    }

    static String rootMessage(Throwable t) {
        while (t.getCause() != null) {
            t = t.getCause();
        }
        return t.getMessage() == null ? t.getClass().getSimpleName() : t.getMessage();
    }
}
