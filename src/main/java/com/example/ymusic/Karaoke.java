package com.example.ymusic;
import com.example.ymusic.YandexMusicApi.Track;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.Font;
import java.util.*;
import java.util.concurrent.CompletableFuture;

final class Karaoke {
    private static volatile Track cached;
    private static List<Studio.Line> data=List.of();
    static synchronized List<Studio.Line> load(Track t)throws Exception{
        if(!t.equals(cached)){
            data=Studio.fetch(t);
            cached=t;
        }
        return data;
    }
    private static Track current;
    private static List<Studio.Line> lines=List.of();
    private static int previous=-2;
    private static long changed;
    private static String message="";
    static void draw(GuiGraphicsExtractor g,Font font,int width,int height){draw(g,font,width,height,false);}
    static void draw(GuiGraphicsExtractor g,Font font,int width,int height,boolean full){
        var c=YmusicMod.config;
        if(VoiceMusic.enabled)g.text(font,"PV • Музыка + микрофон",8,height-22,0xffffbf72,true);
        if(!full&&!c.karaoke && !(c.followLyrics && ListenTogether.role()==ListenTogether.Role.GUEST && ListenTogether.sharedLyrics))return;
        Track t=AudioPlayer.nowTrack();
        if(t==null)return;
        if(!t.equals(current)){
            current=t;lines=List.of();previous=-2;message="Ищу текст...";
            CompletableFuture.supplyAsync(()->{
                try{return load(t);}catch(Exception e){throw new RuntimeException(e);}
            }).whenComplete((list,ex)->net.minecraft.client.Minecraft.getInstance().execute(()->{
                if(!t.equals(current))return;
                message=ex!=null?"Текст недоступен":list.isEmpty()?"Текст не найден":"";
                if(ex==null)lines=list;
            }));
        }
        long ms=AudioPlayer.elapsedMs();
        int i=-1;
        boolean timed=false;
        for(int k=0;k<lines.size();k++){
            long at=lines.get(k).time();
            if(at>=0){timed=true;if(at<=ms)i=k;}
        }
        if(!timed && !lines.isEmpty())i=(int)Math.clamp(ms*lines.size()/Math.max(1,t.durationMs()),0,lines.size()-1);
        if(!message.isEmpty() && ms>6000)return;
        if(previous!=i){previous=i;changed=System.nanoTime();}
        double f=c.animations?Math.min(1,(System.nanoTime()-changed)/220000000.):1;
        int y=height-95+(int)(5*(1-f)),cx=width/2;
        String a=i<0?(message.isEmpty()?t.title():message):lines.get(i).text();
        String b=i+1<lines.size()?lines.get(i+1).text():"";
        if(a.isBlank())a="• • •";
        a=Ui.fit(font,a,width-36);b=Ui.fit(font,b,width-36);
        int half=Math.max(font.width(a),font.width(b))/2+12;
        Ui.panel(g,cx-half,y,cx+half,y+34,0xd410141c);
        int color=CoverCache.accent();
        g.text(font,a,cx-font.width(a)/2,y+7,CoverCache.blend(0xffafb8c3,color,f),false);
        g.text(font,b,cx-font.width(b)/2,y+20,0xffbdc4cf,false);
        if(timed && i>=0){
            long at=lines.get(i).time(),len=(i+1<lines.size()?lines.get(i+1).time():t.durationMs())-at;
            if(len>0){
                int edge=(int)Math.clamp(font.width(a)*(ms-at)/len,0,font.width(a));
                if(!lines.get(i).times().isEmpty())edge=font.width(a.substring(0,Math.min(a.length(),lines.get(i).reached(ms))));
                int pos=cx-font.width(a)/2;
                if(edge>0){
                    g.enableScissor(pos,y+5,pos+edge,y+18);
                    g.text(font,a,pos,y+7,0xffffffff,false);
                    g.disableScissor();
                }
            }
            int progress=(int)Math.clamp((ms-at)*(2*half-10)/Math.max(1,len),0,2*half-10);
            if(progress>0)g.fill(cx-half+5,y+32,cx-half+5+progress,y+33,color);
        }
    }
}
