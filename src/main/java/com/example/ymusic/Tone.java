package com.example.ymusic;
import com.example.ymusic.YandexMusicApi.Track;
import java.util.*;
import java.nio.file.*;
import com.google.gson.Gson;
import net.fabricmc.loader.api.FabricLoader;

final class Tone {
    boolean logged;
    private final double[] low=new double[2], mid=new double[2];
    void apply(short[] data,int n,int channels,int rate){
        var c=YmusicMod.config;
        double l=Math.pow(10,c.bass/20.), m=Math.pow(10,c.middle/20.), h=Math.pow(10,c.treble/20.);
        double a=1-Math.exp(-2*Math.PI*240/rate), b=1-Math.exp(-2*Math.PI*3500/rate);
        for(int i=0;i<n;i++){
            int k=i%channels;
            double x=data[i];
            low[k]+=a*(x-low[k]);
            mid[k]+=b*(x-mid[k]);
            data[i]=(short)Math.clamp(Math.round(l*low[k]+m*(mid[k]-low[k])+h*(x-mid[k])),-32768,32767);
        }
    }
    static final Path path=FabricLoader.getInstance().getConfigDir().resolve("ymusic-history.json");
    static final Gson gson=new Gson();
    static volatile List<Track> history=read();
    static List<Track> read(){
        try {return List.of(gson.fromJson(Files.readString(path),Track[].class));}
        catch(Exception e){return List.of();}
    }
    static synchronized void remember(Track t){
        var list=new ArrayList<>(history);
        if(t==null) list.clear();
        else {
            if(!list.isEmpty() && list.getFirst().id().equals(t.id()))return;
            list.addFirst(t);
            if(list.size()>100) list.removeLast();
        }
        history=List.copyOf(list);
        try {Files.writeString(path,gson.toJson(history));}
        catch(Exception ex){YmusicMod.LOGGER.warn("Не удалось сохранить историю",ex);}
    }
}
