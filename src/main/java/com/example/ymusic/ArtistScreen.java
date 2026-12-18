package com.example.ymusic;

import com.example.ymusic.YandexMusicApi.*;
import com.example.ymusic.FlatButton.Style;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

final class ArtistScreen extends Screen {
    final Screen parent;
    final Track source;
    Artist artist;
    final Album album;
    final List<Track> tracks=new ArrayList<>();
    final List<Album> albums=new ArrayList<>();
    boolean releases,loading,started,more=true,failed;
    int x,w,y,rows,offset,page,serial;
    String status="";
    ArtistScreen(Screen p,Track t,Artist a){this(p,t,a,null);}
    ArtistScreen(Screen p,Track t,Artist a,Album b){
        super(Component.literal("Исполнитель"));
        parent=p;source=t;artist=a;album=b;
    }
    public boolean isPauseScreen(){return false;}
    public void onClose(){Minecraft.getInstance().gui.setScreen(parent);}
    int size(){return releases?albums.size():tracks.size();}
    void tab(boolean value){
        if(releases==value&&!failed)return;
        releases=value;page=offset=0;tracks.clear();albums.clear();
        serial++;loading=false;more=true;request();rebuildWidgets();
    }
    void request(){
        if(loading||!more)return;
        started=loading=true;failed=false;status="Загрузка...";
        int key=++serial,index=page;
        boolean mode=releases;
        var api=new YandexMusicApi(YmusicMod.config.token.trim());
        Artist selected=artist;
        record Result(Artist artist,Page data){}
        CompletableFuture.supplyAsync(()->{
            try{
                Artist a=selected;
                if(a==null||!a.id().matches("[0-9]+")){
                    var credits=api.fetchTracks(List.of(source.id())).getFirst().credits();
                    a=credits.stream().filter(v->selected==null||v.name().equals(selected.name())).findFirst().orElseThrow();
                }
                if(!a.id().matches("[0-9]+"))throw new IllegalArgumentException();
                return new Result(a,api.catalogue(a,album,mode,index));
            }catch(Exception e){throw new java.util.concurrent.CompletionException(e);}
        }).whenComplete((res,error)->Minecraft.getInstance().execute(()->{
            if(key!=serial)return;
            loading=false;
            if(error!=null){
                status="Ошибка загрузки";failed=true;
            }else{
                artist=res.artist();var data=res.data();
                int before=size();
                tracks.addAll(data.tracks());albums.addAll(data.albums());
                if(before>0)offset=Math.min(before,Math.max(0,size()-rows));
                more=data.more();page++;status=size()==0&&!more?"Нет доступных записей":"";
            }
            rebuildWidgets();
        }));
    }
    void move(int delta){
        if(delta>0&&offset+rows>=size()&&more&&!loading){request();return;}
        offset=Math.clamp(offset+delta,0,Math.max(0,size()-rows));rebuildWidgets();
    }
    public boolean mouseScrolled(double a,double b,double dx,double dy){move(dy>0?-3:3);return true;}
    void button(int left,int top,int width,String label,boolean active,Runnable click){
        addRenderableWidget(FlatButton.text(left,top,width,20,active?Style.ACCENT:Style.NORMAL,label,click));
    }
    protected void init(){
        w=Math.min(560,width-24);x=(width-w)/2;y=100;rows=Math.max(1,(height-y-40)/34);
        if(!started)request();
        button(x,16,24,"<",false,this::onClose);
        if(album==null){
            button(x,70,72,"Треки",!releases,()->tab(false));
            button(x+76,70,76,"Альбомы",releases,()->tab(true));
        }
        if(!releases&&!tracks.isEmpty())button(x+w-98,70,98,"Слушать",true,()->PlayQueue.start(tracks,0));
        for(int i=0;i<rows&&offset+i<size();i++){
            int k=offset+i;
            addRenderableWidget(FlatButton.hit(x,y+i*34,w,32,()->{
                if(releases)Minecraft.getInstance().gui.setScreen(new ArtistScreen(this,source,artist,albums.get(k)));
                else PlayQueue.start(tracks,k);
            }));
        }
        button(x,height-32,32,"<",false,()->move(-rows));
        button(x+w-32,height-32,32,">",false,()->move(rows));
        if(failed||more&&!loading&&offset+rows>=size())
            button(x+w/2-52,height-32,104,failed?"Повторить":"Загрузить ещё",false,this::request);
    }
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
        int accent=CoverCache.accent();
        g.fill(0,0,width,height,0xfa0d1015);
        Ui.panel(g,x+32,10,x+w,62,CoverCache.blend(0xff151920,accent,.09));
        String name=artist==null?source.artists():artist.name();
        String image=album!=null?album.image():artist==null?null:artist.image();
        Ui.drawCover(g,image==null?source.coverUrl():image,x+38,16,40,0xff29313b);
        g.text(font,Ui.fit(font,album==null?name:album.title(),w-96),x+86,21,0xfff5f7fc,false);
        String sub=album==null?"Исполнитель":name+"  "+album.year();
        g.text(font,Ui.fit(font,sub+"   /   "+(status.isEmpty()?(releases?"Альбомы":"Треки")+"  "+size()+(more?"+":""):status),w-96),x+86,39,accent,false);
        for(int i=0;i<rows&&offset+i<size();i++){
            int k=i+offset,top=y+i*34;
            Track t=releases?null:tracks.get(k);
            Album b=releases?albums.get(k):null;
            Track now=PlayQueue.current();
            boolean current=t!=null&&now!=null&&t.id().equals(now.id());
            boolean hover=mx>=x&&mx<x+w&&my>=top&&my<top+32;
            if(current||hover)Ui.panel(g,x,top,x+w,top+32,current?CoverCache.blend(0xff151920,accent,.15):0xff202630);
            Ui.drawCover(g,releases?b.image():t.coverUrl(),x+4,top+3,26,0xff29313b);
            g.text(font,Ui.fit(font,releases?b.title():t.title(),w-90),x+38,top+5,current?accent:0xfff5f7fc,false);
            g.text(font,Ui.fit(font,releases?name:t.artists(),w-90),x+38,top+18,0xffadb6c3,false);
            String right=releases?b.year()+"  >":Ui.formatTime(t.durationMs());
            g.text(font,right,x+w-font.width(right)-6,top+12,0xffadb6c3,false);
        }
        if(!failed&&!loading&&size()>0&&(!more||offset+rows<size())){
            String range=(offset+1)+" – "+Math.min(size(),offset+rows);
            g.text(font,range,width/2-font.width(range)/2,height-26,0xffadb6c3,false);
        }
        super.extractRenderState(g,mx,my,delta);
    }
}
