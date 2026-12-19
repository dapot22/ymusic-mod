package com.example.ymusic;

final class VoiceMusic {
    static volatile boolean ready,enabled;
    private static Object session;
    private static final short[] ring=new short[384000];
    private static long end,base;
    private static int rate;
    private static double cursor=-1;
    static synchronized void push(Object s,short[] pcm,int channels,int hz,long frame,long start){
        if(!ready)return;
        if(session!=s){session=s;rate=hz;base=start;cursor=-1;end=0;}
        for(int i=0;i+channels<=pcm.length;i+=channels){
            int sum=0;
            for(int j=0;j<channels;j++)sum+=pcm[i+j];
            ring[(int)(frame++%ring.length)]=(short)(sum/channels);
        }
        end=frame;
    }
    static synchronized void mix(short[] mic,int channels,float hz){
        if(Features.streamer || !enabled || session==null || session!=AudioPlayer.stream() || AudioPlayer.isPaused()
                || AudioPlayer.isMuted() || hz<=0 || channels<1){cursor=-1;return;}
        double now=(AudioPlayer.elapsedMs()-base)*rate/1000.;
        if(now<0 || now>=end || now<end-ring.length)return;
        if(cursor<0 || Math.abs(cursor-now)>rate*.055)cursor=now;
        double step=rate/(double)hz;
        for(int i=0;i+channels<=mic.length && cursor<end;i+=channels,cursor+=step){
            long k=(long)cursor;
            double a=ring[(int)(k%ring.length)],b=ring[(int)(Math.min(end-1,k+1)%ring.length)];
            int music=(int)((a+(b-a)*(cursor-k))*YmusicMod.config.musicMix/100.0);
            for(int j=0;j<channels;j++)mic[i+j]=(short)Math.clamp(mic[i+j]*YmusicMod.config.micMix/100+music,-32768,32767);
        }
    }
}
