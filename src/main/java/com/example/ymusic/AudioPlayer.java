package com.example.ymusic;

import com.example.ymusic.YandexMusicApi.Track;
import javazoom.jl.decoder.Bitstream;
import javazoom.jl.decoder.BitstreamException;
import javazoom.jl.decoder.Decoder;
import javazoom.jl.decoder.Header;
import javazoom.jl.decoder.SampleBuffer;
import org.lwjgl.openal.AL10;
import org.lwjgl.openal.AL11;
import org.lwjgl.openal.ALC10;

import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * Потоковое воспроизведение mp3 через OpenAL, то есть через тот же звуковой движок, что и сама игра.
 * (Java Sound в среде Minecraft недоступен: у него нет ни одного устройства вывода.)
 */
public final class AudioPlayer {
    private static final int BUFFER_COUNT = 8;

    private static final class Session {
        final String url;
        final Track track;
        final Runnable onEnd;
        final long startMs;
        volatile boolean stop;
        volatile boolean paused;
        volatile long elapsedMs;
        volatile long baseMs;

        Session(String url, Track track, Runnable onEnd, long startMs, boolean paused) {
            this.url = url;
            this.track = track;
            this.onEnd = onEnd;
            this.startMs = startMs;
            this.paused = paused;
            this.elapsedMs = startMs;
            this.baseMs = startMs;
        }
    }

    private static final HttpClient HTTP = HttpClient.newBuilder()
            .followRedirects(HttpClient.Redirect.NORMAL)
            .build();

    static Object stream(){return current;}
    private static volatile Session current;
    private static volatile float volume = 0.8f;
    private static volatile float volumeBeforeMute = 0.8f;
    private static volatile String lastError = "";

    private static volatile Session tail;
    private static volatile long fadeStart;
    public static synchronized void transition(String url,Track t,Runnable end,long ms,boolean paused){
        Session old=current;
        boolean blend=YmusicMod.config.fade && old!=null&&!old.paused&&!paused&&ms==0;
        if(blend)current=null;
        play(url,t,end,ms,paused);
        if(blend){fadeStart=System.nanoTime();tail=old;}
    }
    private AudioPlayer() {}

    public static void play(String url, Track track, Runnable onEnd) {
        play(url, track, onEnd, 0L, false);
    }

    /** Запускает трек с указанной позиции (startMs) и, при желании, сразу на паузе. */
    public static synchronized void play(String url, Track track, Runnable onEnd, long startMs, boolean paused) {
        stop();
        lastError = "";
        Session s = new Session(url, track, onEnd, startMs, paused);
        current = s;
        Thread t = new Thread(() -> run(s), "ymusic-audio");
        t.setDaemon(true);
        t.start();
    }

    public static synchronized void stop() {
        if(tail!=null){tail.stop=true;tail=null;}
        Session s = current;
        current = null;
        if (s != null) {
            s.stop = true;
        }
    }

    public static synchronized void togglePause() {
        Session s = current;
        if (s != null) {
            s.paused = !s.paused;
            if(tail!=null){tail.stop=true;tail=null;}
        }
    }

    public static Track nowTrack() {
        Session s = current;
        return s == null ? null : s.track;
    }

    public static boolean isPaused() {
        Session s = current;
        return s != null && s.paused;
    }

    public static long elapsedMs() {
        Session s = current;
        return s == null ? 0L : s.elapsedMs;
    }

    public static String lastError() {
        return lastError;
    }

    public static void clearError() {
        lastError = "";
    }

    public static float getVolume() {
        return volume;
    }

    public static void setVolume(float v) {
        volume = Math.max(0f, Math.min(1f, v));
    }

    public static boolean isMuted() {
        return volume <= 0.0001f;
    }

    /** Выключает звук, а при повторном вызове возвращает прежнюю громкость. */
    public static void toggleMute() {
        if (isMuted()) {
            setVolume(volumeBeforeMute > 0.0001f ? volumeBeforeMute : 0.5f);
        } else {
            volumeBeforeMute = volume;
            setVolume(0f);
        }
    }

    /** Один источник OpenAL с очередью буферов. Все вызовы идут из потока воспроизведения. */
    private static final class AlStream {
        final Session s;
        final int channels;
        final int rate;
        final int format;
        final int[] all = new int[BUFFER_COUNT];
        final ArrayDeque<Integer> free = new ArrayDeque<>();
        final Map<Integer, Integer> queued = new HashMap<>();
        int source;
        long playedFrames;
        float gain = -1f;

        AlStream(Session s, int channels, int rate) {
            this.s = s;
            this.channels = channels;
            this.rate = rate;
            this.format = channels == 1 ? AL10.AL_FORMAT_MONO16 : AL10.AL_FORMAT_STEREO16;
        }

        void open() {
            if (ALC10.alcGetCurrentContext() == 0L) {
                throw new IllegalStateException("звуковой движок Minecraft не готов (нет контекста OpenAL)");
            }
            AL10.alGetError();
            int[] src = new int[1];
            AL10.alGenSources(src);
            source = src[0];
            AL10.alGenBuffers(all);
            check("создание источника звука");
            AL10.alSourcei(source, AL10.AL_SOURCE_RELATIVE, AL10.AL_TRUE);
            for (int b : all) {
                free.add(b);
            }
        }

        void write(short[] data, int len) throws InterruptedException {
            while (free.isEmpty() && !s.stop) {
                pump();
                if (free.isEmpty()) {
                    Thread.sleep(10);
                }
            }
            if (s.stop) {
                return;
            }
            int b = free.poll();
            short[] copy = len == data.length ? data : Arrays.copyOf(data, len);
            if(current==s) VoiceMusic.push(s,copy,channels,rate,playedFrames+queued.values().stream().mapToLong(Integer::longValue).sum(),s.baseMs);
            if(current==s)Features.analyze(copy,channels);
            Features.spatial(copy,channels);
            AL10.alBufferData(b, format, copy, rate);
            AL10.alSourceQueueBuffers(source, new int[] {b});
            queued.put(b, len / channels);
            check("отправка звука");
            pump();
        }

        void finish() throws InterruptedException {
            while (!queued.isEmpty() && !s.stop) {
                pump();
                Thread.sleep(30);
            }
        }

        void pump() {
            if (ALC10.alcGetCurrentContext() == 0L) {
                throw new IllegalStateException("звуковой движок Minecraft стал недоступен");
            }
            int processed = AL10.alGetSourcei(source, AL10.AL_BUFFERS_PROCESSED);
            int[] one = new int[1];
            while (processed-- > 0) {
                AL10.alSourceUnqueueBuffers(source, one);
                Integer frames = queued.remove(one[0]);
                if (frames != null) {
                    playedFrames += frames;
                }
                free.add(one[0]);
            }
            float v = volume*Features.gain;
            if(tail!=null){
                float f=Math.min(1,(System.nanoTime()-fadeStart)/2200000000f);
                if(s==tail){v*=1-f;if(f>=1){s.stop=true;tail=null;}}
                else if(s==current)v*=f;
            }
            if (v != gain) {
                AL10.alSourcef(source, AL10.AL_GAIN, v);
                gain = v;
            }
            int state = AL10.alGetSourcei(source, AL10.AL_SOURCE_STATE);
            if (s.paused) {
                if (state == AL10.AL_PLAYING) {
                    AL10.alSourcePause(source);
                }
            } else if (!queued.isEmpty() && state != AL10.AL_PLAYING) {
                AL10.alSourcePlay(source);
            }
            float offset = AL10.alGetSourcef(source, AL11.AL_SEC_OFFSET);
            s.elapsedMs = s.baseMs + (long) (playedFrames * 1000.0 / rate + offset * 1000.0);
        }

        void close() {
            try {
                if (source != 0) {
                    AL10.alSourceStop(source);
                    AL10.alSourcei(source, AL10.AL_BUFFER, 0);
                    AL10.alDeleteSources(new int[] {source});
                }
                AL10.alDeleteBuffers(all);
            } catch (Throwable ignored) {
            }
        }

        private static void check(String what) {
            int err = AL10.alGetError();
            if (err != AL10.AL_NO_ERROR) {
                throw new IllegalStateException("OpenAL: " + what + ", код ошибки " + err);
            }
        }
    }

    /**
     * Читает mp3 по сети в темпе воспроизведения. Если сервер оборвал соединение,
     * тихо подключается заново с того же места (запросом Range), поэтому трек не прерывается.
     */
    private static final class ResumableStream extends InputStream {
        private final Session s;
        private InputStream cur;
        private long pos;
        private long total = -1;
        private int retries;

        ResumableStream(Session s) throws IOException, InterruptedException {
            this.s = s;
            open(0);
        }

        private void open(long from) throws IOException, InterruptedException {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create(s.url))
                    .timeout(Duration.ofSeconds(60))
                    .header("User-Agent", "Mozilla/5.0");
            if (from > 0) {
                b.header("Range", "bytes=" + from + "-");
            }
            HttpResponse<InputStream> r = HTTP.send(b.build(), HttpResponse.BodyHandlers.ofInputStream());
            int code = r.statusCode();
            if (code != 200 && code != 206) {
                throw new IOException("сервер музыки ответил HTTP " + code);
            }
            cur = r.body();
            if (from == 0 && total < 0) {
                total = r.headers().firstValueAsLong("Content-Length").orElse(-1L);
            }
            if (from > 0 && code == 200) {
                // сервер не умеет докачку: пропускаем то, что уже прочитано
                long toSkip = from;
                while (toSkip > 0) {
                    long n = cur.skip(toSkip);
                    if (n <= 0) {
                        if (cur.read() < 0) {
                            throw new EOFException();
                        }
                        n = 1;
                    }
                    toSkip -= n;
                }
            }
        }

        private void reopen() throws IOException {
            try {
                cur.close();
            } catch (IOException ignored) {
            }
            try {
                open(pos);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IOException(e);
            }
        }

        @Override
        public int read() throws IOException {
            byte[] one = new byte[1];
            int n = read(one, 0, 1);
            return n < 0 ? -1 : (one[0] & 0xFF);
        }

        @Override
        public int read(byte[] buf, int off, int len) throws IOException {
            while (true) {
                try {
                    int n = cur.read(buf, off, len);
                    if (n > 0) {
                        pos += n;
                        retries = 0;
                        return n;
                    }
                    if (n < 0 && total > 0 && pos < total && !s.stop && retries++ < 5) {
                        reopen();
                        continue;
                    }
                    return n;
                } catch (IOException e) {
                    if (s.stop || retries++ >= 5) {
                        throw e;
                    }
                    reopen();
                }
            }
        }

        @Override
        public void close() throws IOException {
            if (cur != null) {
                cur.close();
            }
        }
    }

    private static boolean nearEnd(Session s) {
        long total = s.track.durationMs();
        return total > 0 && total - s.elapsedMs < 6000L;
    }

    private static void run(Session s) {
        boolean ended = false;
        AlStream st = null;
        try {
            // музыка читается потоком, в памяти лежит только маленький буфер, на диск ничего не пишется
            try (InputStream in = new BufferedInputStream(new ResumableStream(s), 1 << 16)) {
                Bitstream bitstream = new Bitstream(in);
                Decoder decoder = new Decoder();
                Tone tone = new Tone();
                short[] chunk = null;
                int fill = 0;
                Header header;
                if (s.startMs > 0) {
                    // перемотка: пропускаем кадры без декодирования, последние ~120 мс декодируем нормально
                    float skipped = 0f;
                    while (!s.stop && skipped < s.startMs - 120 && (header = bitstream.readFrame()) != null) {
                        skipped += header.ms_per_frame();
                        bitstream.closeFrame();
                    }
                    s.baseMs = (long) skipped;
                    s.elapsedMs = s.baseMs;
                }
                try {
                while (!s.stop && (header = bitstream.readFrame()) != null) {
                    SampleBuffer pcm = (SampleBuffer) decoder.decodeFrame(header, bitstream);
                    if (st == null) {
                        int channels = decoder.getOutputChannels();
                        int rate = decoder.getOutputFrequency();
                        st = new AlStream(s, channels, rate);
                        st.open();
                        int size = rate * channels / 5;
                        chunk = new short[Math.max(channels, size - size % channels)];
                    }
                    short[] samples = pcm.getBuffer();
                    int count = pcm.getBufferLength();
                    tone.apply(samples,count,decoder.getOutputChannels(),decoder.getOutputFrequency());
                    if(!s.stop && !s.paused && !tone.logged) {
                        tone.logged=true;
                        Tone.remember(s.track);
                    }
                    int pos = 0;
                    while (pos < count && !s.stop) {
                        int n = Math.min(chunk.length - fill, count - pos);
                        System.arraycopy(samples, pos, chunk, fill, n);
                        fill += n;
                        pos += n;
                        if (fill == chunk.length) {
                            st.write(chunk, fill);
                            fill = 0;
                        }
                    }
                    bitstream.closeFrame();
                }
                } catch (BitstreamException e) {
                    // в самом конце файла бывает мусор после последнего кадра: это не ошибка
                    if (!nearEnd(s)) {
                        throw e;
                    }
                }
                if (!s.stop) {
                    if (st == null) {
                        if (s.startMs <= 0) {
                            throw new IllegalStateException("в потоке нет звука");
                        }
                        ended = true;
                    } else {
                        if (fill > 0) {
                            st.write(chunk, fill);
                        }
                        st.finish();
                        ended = !s.stop;
                    }
                }
            }
        } catch (Throwable e) {
            if (!s.stop) {
                String extra = e instanceof LinkageError ? " [Java " + System.getProperty("java.version") + "]" : "";
                lastError = e.getClass().getSimpleName() + ": " + (e.getMessage() == null ? "" : e.getMessage()) + extra;
                YmusicMod.LOGGER.error("Ошибка воспроизведения", e);
            }
        } finally {
            if (st != null) {
                st.close();
            }
            synchronized (AudioPlayer.class) {
                if(tail==s)tail=null;
                if (current == s) {
                    current = null;
                }
            }
        }
        if (ended && current==null && !s.stop && s.onEnd != null) {
            try {
                s.onEnd.run();
            } catch (Throwable ignored) {
            }
        }
    }
}
