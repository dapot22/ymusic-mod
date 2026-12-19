package com.example.ymusic;

import com.example.ymusic.YandexMusicApi.Track;
import com.example.ymusic.FlatButton.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;
import java.util.concurrent.*;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.*;
import com.google.gson.JsonParser;

final class Studio extends Screen {
    final PlayerScreen parent;
    final String[] tabs={"Моя волна","Текст","Звук","История"};
    int page,x,w,top,limit,offset,serial;
    String note="";
    boolean pending,manual;
    Track song;
    List<Track> recent=List.of();
    record Line(long time,String text,List<Long> times,List<Integer> offsets){
        Line(long time,String text){this(time,text,List.of(),List.of());}
        int reached(long ms){
            int end=0;
            for(int i=0;i<times.size();i++)if(ms>=times.get(i))end=i+1<times.size()?offsets.get(i+1):text.length();
            return end;
        }
    }
    static Line enhanced(long at,String raw){
        var m=Pattern.compile("<(\\d+):(\\d+(?:\\.\\d+)?)>").matcher(raw);
        List<Long> times=new ArrayList<>();List<Integer> offsets=new ArrayList<>();
        StringBuilder text=new StringBuilder();int start=0;
        while(m.find()){
            text.append(raw,start,m.start());offsets.add(text.length());
            times.add((long)(60000*Long.parseLong(m.group(1))+1000*Double.parseDouble(m.group(2))));
            start=m.end();
        }
        return new Line(at,text.append(raw.substring(start)).toString(),times,offsets);
    }
    List<Line> lines=List.of();
    Studio(PlayerScreen p){super(Component.literal("Моя волна"));parent=p;}
    public void onClose(){Minecraft.getInstance().gui.setScreen(parent);}
    void button(int a,int b,int size,String name,boolean active,Runnable action){
        addRenderableWidget(FlatButton.text(a,b,size,20,active?Style.ACCENT:Style.NORMAL,name,action));
    }
    void select(int n){
        page=n;offset=0;manual=false;note="";serial++;
        song=AudioPlayer.nowTrack();
        if(n==1)lyrics();
        rebuildWidgets();
    }
    protected void init(){
        w=Math.min(440,width-24);x=(width-w)/2;top=Math.max(12,(height-340)/2);
        limit=Math.max(1,(height-top-104)/22);
        button(x,top,26,"<",false,this::onClose);
        int part=(w-30)/4;
        for(int i=0;i<4;i++){
            int n=i;
            button(x+30+i*part,top,part-3,tabs[i],page==i,()->select(n));
        }
        int y=top+62;
        var c=YmusicMod.config;
        if(page==0){
            int count=YandexMusicApi.MOODS.length;
            c.mood=Math.floorMod(c.mood,count);
            button(x,y,28,"<",false,()->mood(-1));
            button(x+32,y,w-64,"Настроение • "+YandexMusicApi.MOODS[c.mood],false,()->mood(1));
            button(x+w-28,y,28,">",false,()->mood(1));
            button(x,y+24,w,c.mood==0?"Включить мою волну":"Включить подборку",true,()->{
                if(c.token==null||c.token.isBlank()){note="Сначала добавь токен в настройках";return;}
                PlayQueue.startWave();onClose();
            });
            button(x,y+48,w/2-2,"Пауза / Продолжить",false,AudioPlayer::togglePause);
            button(x+w/2+2,y+48,w/2-2,"Следующий",false,PlayQueue::next);
            button(x,y+72,w,"Поставить / снять лайк",false,this::like);
            button(x,y+96,w,VoiceMusic.enabled?"Plasmo Voice • Остановить передачу":"Plasmo Voice • Передавать музыку",VoiceMusic.enabled,()->{
                if(!VoiceMusic.ready){note="Plasmo Voice не подключён";return;}
                if(Minecraft.getInstance().player==null){note="Сначала зайди в мир";return;}
                VoiceMusic.enabled=!VoiceMusic.enabled;
                note=VoiceMusic.enabled?"Музыка + микрофон • уровни в меню «Ещё»":"Передача выключена";
                rebuildWidgets();
            });
        }else if(page==2){
            for(int i=0;i<3;i++){
                int k=i;
                int v=i==0?c.bass:i==1?c.middle:c.treble;
                button(x,y+i*24,34,"-",false,()->change(k,v-1));
                button(x+w-34,y+i*24,34,"+",false,()->change(k,v+1));
                button(x+38,y+i*24,w-76,new String[]{"Бас","Середина","Высокие"}[i]+"   "+(v>0?"+":"")+v+" дБ",v!=0,()->change(k,0));
            }
            button(x,y+102,w,c.autoUpdate?"Автообновление GitHub • Вкл":"Автообновление GitHub • Выкл",c.autoUpdate,()->{
                c.autoUpdate=!c.autoUpdate;c.save();if(c.autoUpdate)Updates.check();rebuildWidgets();
            });
            button(x,y+76,w/2-2,"Цвет обложки",c.dynamic,()->{c.dynamic=!c.dynamic;c.save();rebuildWidgets();});
            button(x+w/2+2,y+76,w/2-2,"Анимации",c.animations,()->{c.animations=!c.animations;c.save();rebuildWidgets();});
        }else{
            int bottom=y+limit*22+3;
            button(x,bottom,36,"<",false,()->scroll(-limit));
            button(x+w-36,bottom,36,">",false,()->scroll(limit));
            if(page==3){
                recent=Tone.history;
                offset=Math.min(offset,Math.max(0,recent.size()-limit));
                for(int i=0;i<limit && offset+i<recent.size();i++){
                    int k=offset+i;Track t=recent.get(k);
                    button(x+24,y+i*22,w-24,t.title()+"  /  "+t.artists(),false,()->{PlayQueue.start(recent,k);onClose();});
                }
                button(x+40,bottom,w-80,"Очистить историю",false,()->{Tone.remember(null);rebuildWidgets();});
            }else {
                int half=(w-84)/2;
                button(x+40,bottom,half,"Караоке",c.karaoke,()->{c.karaoke=!c.karaoke;c.save();rebuildWidgets();});
                button(x+44+half,bottom,half,"За другом",c.followLyrics,()->{c.followLyrics=!c.followLyrics;c.save();rebuildWidgets();});
                if(manual)button(x+w-76,top+39,74,"К строке",false,()->{manual=false;rebuildWidgets();});
            }
        }
    }
    void mood(int direction){
        var c=YmusicMod.config;
        c.mood=Math.floorMod(c.mood+direction,YandexMusicApi.MOODS.length);
        c.save();rebuildWidgets();
    }
    void change(int band,int value){
        var c=YmusicMod.config;
        int v=Math.clamp(value,-9,9);
        if(band==0)c.bass=v;else if(band==1)c.middle=v;else c.treble=v;
        c.save();rebuildWidgets();
    }
    void scroll(int delta){
        if(page!=1&&page!=3)return;
        manual=true;
        offset=Math.clamp(offset+delta,0,Math.max(0,(page==1?lines.size():recent.size())-limit));
        rebuildWidgets();
    }
    public boolean mouseScrolled(double a,double b,double dx,double dy){scroll(dy>0?-2:2);return true;}
    void like(){
        Track t=AudioPlayer.nowTrack();
        if(pending)return;
        if(t==null){note="Сначала включи трек";return;}
        var api=new YandexMusicApi(YmusicMod.config.token.trim());
        pending=true;note="Обновляю коллекцию...";
        CompletableFuture.supplyAsync(()->{
            try{return api.toggleLike(t.id());}catch(Exception e){throw new CompletionException(e);}
        }).whenComplete((added,e)->Minecraft.getInstance().execute(()->{
            pending=false;
            PlayerScreen.invalidateLikes();
            if(page==0)note=e!=null?"Не удалось изменить лайк":(added?"Добавлено: ":"Удалено: ")+t.title();
        }));
    }
    static String encode(String s){return URLEncoder.encode(s,StandardCharsets.UTF_8);}
    static List<Line> fetch(Track t)throws Exception{
        if(t.id().matches("[0-9]+")){
            var local=net.fabricmc.loader.api.FabricLoader.getInstance().getConfigDir().resolve("ymusic-lyrics").resolve(t.id()+".lrc");
            if(java.nio.file.Files.isRegularFile(local)&&java.nio.file.Files.size(local)<500000)return parse(java.nio.file.Files.readString(local));
        }
        String url="https://lrclib.net/api/search?track_name="+encode(t.title())+"&artist_name="+encode(t.artists().split(",")[0]);
        var req=HttpRequest.newBuilder(URI.create(url)).timeout(java.time.Duration.ofSeconds(12))
            .header("User-Agent","YMusic-Fabric/0.7.0").build();
        var resp=HttpClient.newHttpClient().send(req,HttpResponse.BodyHandlers.ofString());
        if(resp.statusCode()!=200)throw new java.io.IOException();
        String best="";double score=Double.MAX_VALUE;
        for(var item:JsonParser.parseString(resp.body()).getAsJsonArray()){
            var o=item.getAsJsonObject();
            boolean sync=o.has("syncedLyrics")&&!o.get("syncedLyrics").isJsonNull();
            var text=o.get(sync?"syncedLyrics":"plainLyrics");
            if(text==null||text.isJsonNull())continue;
            double diff=Math.abs(o.get("duration").getAsDouble()-t.durationMs()/1000.);
            if(t.durationMs()>0 && diff>12)continue;
            double rank=diff+(sync?0:4);
            if(rank<score){score=rank;best=text.getAsString();}
        }
        return parse(best);
    }
    static List<Line> parse(String best){
        var result=new ArrayList<Line>();
        var pattern=Pattern.compile("^\\[(\\d+):(\\d+(?:\\.\\d+)?)\\]\\s*(.*)");
        for(String row:best.lines().toList()){
            var m=pattern.matcher(row);
            if(m.matches())result.add(enhanced((long)(60000*Long.parseLong(m.group(1))+1000*Double.parseDouble(m.group(2))),m.group(3)));
            else result.add(new Line(-1,row));
        }
        return result;
    }
    void lyrics(){
        lines=List.of();
        Track t=song;
        if(t==null){note="Сначала включи трек";return;}
        note="Ищу текст в LRCLIB...";
        int ticket=serial;
        CompletableFuture.supplyAsync(()->{
            try{return Karaoke.load(t);}catch(Exception ex){throw new CompletionException(ex);}
        }).whenComplete((data,e)->Minecraft.getInstance().execute(()->{
            if(ticket!=serial)return;
            if(e!=null){note="LRCLIB недоступен";return;}
            lines=data;note=data.isEmpty()?"Текст не найден":"";
        }));
    }
    public void tick(){
        if(page==1&&!Objects.equals(song,AudioPlayer.nowTrack()))select(1);
    }
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
        g.fill(0,0,width,height,0xfa0d1015);
        int color=CoverCache.accent();
        Track t=AudioPlayer.nowTrack();
        String title=page==2?"Эквалайзер   /   Нажми на полосу для сброса":page==3?"История   /   "+recent.size()+" из 100":t==null?"Ничего не играет":t.title()+"   /   "+t.artists();
        g.text(font,Ui.fit(font,title,w-38),x+(page==0?38:0),top+34,color,false);
        g.text(font,Ui.fit(font,page==2?(YmusicMod.config.autoUpdate?Updates.status:"Автообновление выключено"):note,w-38),x+(page==0?38:0),top+47,0xffadb6c3,false);
        if(page==1){
            int active=-1;
            long time=AudioPlayer.elapsedMs();
            for(int j=0;j<lines.size();j++)if(lines.get(j).time>=0&&lines.get(j).time<=time)active=j;
            if(!manual)offset=Math.clamp(active-limit/2,0,Math.max(0,lines.size()-limit));
            for(int i=0;i<limit&&offset+i<lines.size();i++){
                String s=Ui.fit(font,lines.get(offset+i).text,w);
                g.text(font,s,x+(w-font.width(s))/2,top+68+i*22,offset+i==active?color:0xffc2cad6,false);
            }
        }
        if(page==0 && t!=null)Ui.drawCover(g,t.coverUrl(),x,top+26,32,0xff29313b);
        if(page==3)for(int i=0;i<limit && offset+i<recent.size();i++)
            Ui.drawCover(g,recent.get(offset+i).coverUrl(),x,top+62+i*22,20,0xff29313b);
        super.extractRenderState(g,mx,my,delta);
    }
}
