package com.example.ymusic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import java.util.*;
import java.util.concurrent.*;
import com.example.ymusic.YandexMusicApi.Track;

final class Hub extends Screen{
    static final String[] pages={"Ещё","Очередь","Воспроизведение","Внешний вид","Музыка мира","Комната","Поиск","Итоги","Что нового?","Discord"};
    final Screen parent;
    int page,offset,rows,x,y,w,total;
    EditBox input;
    String draft="";
    static boolean liking;
    Hub(Screen p,int n){super(Component.literal("YMusic"));parent=p;page=n;}
    void open(Screen s){Minecraft.getInstance().gui.setScreen(s);}
    public boolean isPauseScreen(){return false;}
    public void onClose(){if(page!=0&&parent!=null)go(0);else open(parent);}
    void go(int p){page=p;offset=0;draft="";rebuildWidgets();}
    static void like(Track t){
        if(liking||t==null)return;
        liking=true;
        CompletableFuture.supplyAsync(()->{
            try{return new YandexMusicApi(YmusicMod.config.token.trim()).toggleLike(t.id());}
            catch(Exception e){throw new CompletionException(e);}
        }).whenComplete((added,e)->Minecraft.getInstance().execute(()->{
            liking=false;PlayerScreen.invalidateLikes();
            Features.msg(e!=null?"Ошибка при изменении лайка":added?"Добавлено в любимые":"Лайк снят");
        }));
    }
    void btn(int a,int b,int size,String s,boolean on,Runnable action){
        addRenderableWidget(FlatButton.text(a,b,size,20,on?FlatButton.Style.ACCENT:FlatButton.Style.NORMAL,s,action));
    }
    void row(String s,boolean on,Runnable run){
        int i=total++-offset;
        if(i<0||i>=rows)return;
        btn(x,y+24*i,w,s,on,()->{
            if(input!=null)draft=input.getValue();
            run.run();
            if(Minecraft.getInstance().gui.screen()==this){YmusicMod.config.save();rebuildWidgets();}
        });
    }
    void scroll(int d){
        if(input!=null)draft=input.getValue();
        offset=Math.clamp(offset+d,0,Math.max(0,total-rows));rebuildWidgets();
    }
    public boolean mouseScrolled(double a,double b,double dx,double dy){scroll(dy>0?-3:3);return true;}
    protected void init(){
        var c=YmusicMod.config;
        w=Math.min(410,width-28);x=(width-w)/2;y=48;total=0;input=null;
        btn(x,12,32,"<",false,this::onClose);
        if(page==5||page==9){
            input=new EditBox(font,x,y,w,20,Component.literal("Ввод"));
            input.setMaxLength(page==5?16:22);
            input.setHint(Component.literal(page==5?"Ник игрока":"Discord Application ID"));
            input.setValue(page==9&&draft.isEmpty()?c.discordId:draft);addRenderableWidget(input);y+=26;
        }
        rows=Math.max(1,(height-y-40)/24);
        switch(page){
            case 0->{
                row("На весь экран",true,()->open(new Full(this)));
                for(int i=1;i<pages.length;i++){int p=i;row(pages[i],false,()->go(p));}
            }
            case 1->{
                var list=PlayQueue.list();
                if(list.isEmpty())row("Нажми + у песни, чтобы добавить её",false,()->{});
                for(int k=0;k<list.size();k++){
                    int i=total++-offset;if(i<0||i>=rows)continue;
                    int pos=k,yy=y+i*24;
                    btn(x,yy,w-90,Features.name(list.get(k)),k==PlayQueue.position(),()->{PlayQueue.select(pos);rebuildWidgets();});
                    for(int j=0;j<3;j++){
                        int d=new int[]{-1,1,0}[j];
                        btn(x+w-86+j*30,yy,26,new String[]{"↑","↓","×"}[j],false,()->{PlayQueue.edit(pos,d);scroll(0);});
                    }
                }
            }
            case 2->{
                row("Перемешивание",c.shuffle,()->c.shuffle=!c.shuffle);
                row("Повтор • "+new String[]{"Выкл","Трек","Весь список"}[c.repeat],c.repeat>0,()->c.repeat=(c.repeat+1)%3);
                row("Плавные переходы • 2,2 с",c.fade,()->c.fade=!c.fade);
                row("Стример • отключить музыку",Features.streamer,Features::toggle);
                var t=Features.savedTrack;
                if(t!=null)row("Продолжить • "+Ui.formatTime(Features.savedMs)+"  "+t.title(),false,()->PlayQueue.startAt(t,Features.savedMs,false));
                row("Управление • назначь клавиши в Minecraft",false,()->{});
            }
            case 3->{
                row("Тема • "+Features.themes[c.theme],true,()->c.theme=(c.theme+1)%6);
                row("Редактор HUD • перетащи карточку",false,()->open(new HudEdit(this)));
                row("Винил",c.vinyl,()->c.vinyl=!c.vinyl);
                row("Визуализатор",c.visual,()->c.visual=!c.visual);
                row("Анимации",c.animations,()->c.animations=!c.animations);
            }
            case 4->{
                row("Музыка биомов",c.world,()->c.world=!c.world);
                row("При получении урона",c.combat,()->c.combat=!c.combat);
                row("Под дождём",c.rain,()->c.rain=!c.rain);
                row("В транспорте",c.ride,()->c.ride=!c.ride);
                row("Колонка • здесь или на выбранном блоке",false,Features::home);
                row("Слушать только рядом с колонкой",c.radio,()->{if(!c.dimension.isEmpty())c.radio=!c.radio;});
                row("Радиус • "+c.radius+" блоков",false,()->c.radius=c.radius>=64?8:c.radius+8);
                row("Связать пластинку в руке с треком",false,()->{
                    String id=Features.disc(Minecraft.getInstance());var t=AudioPlayer.nowTrack();
                    if(t==null||id.isEmpty())Features.msg("Включи трек и возьми пластинку");
                    else {c.discs.put(id,t);Features.msg("Привязано • "+t.title());}
                });
                row("Отвязать пластинку в руке",false,()->c.discs.remove(Features.disc(Minecraft.getInstance())));
            }
            case 5->{
                if(ListenTogether.outgoingTo().isEmpty())row("Пригласить • гостей "+ListenTogether.guests.size()+"/5",false,()->ListenTogether.invite(draft));
                else row("Отменить • "+ListenTogether.outgoingTo(),false,ListenTogether::cancelInvite);
                if(!ListenTogether.guests.isEmpty())row(String.join(", ",ListenTogether.guests),false,()->{});
                row("Отправить ссылку игроку из поля выше",false,()->ListenTogether.share(draft));
                row("Голосовать за пропуск",false,ListenTogether::vote);
                if(!ListenTogether.shared.isEmpty()){
                    String id=ListenTogether.shared;
                    row("Принять в очередь • "+id,true,()->{
                        ListenTogether.shared="";
                        CompletableFuture.runAsync(()->{try{
                            var song=new YandexMusicApi(c.token.trim()).fetchTracks(List.of(id)).getFirst();
                            Minecraft.getInstance().execute(()->PlayQueue.add(song));
                        }catch(Exception e){Minecraft.getInstance().execute(()->Features.msg("Трек недоступен"));}});
                    });
                    row("Отклонить трек",false,()->ListenTogether.shared="");
                }
                row("Показывать гостям трек над моей головой",c.shareStatus,()->c.shareStatus=!c.shareStatus);
                row("Plasmo Voice • музыка "+c.musicMix+"%",false,()->c.musicMix=c.musicMix>=100?0:Math.min(100,c.musicMix+10));
                row("Plasmo Voice • микрофон "+c.micMix+"%",false,()->c.micMix=(c.micMix+10)%110);
                row("Выйти из комнаты",false,ListenTogether::leave);
            }
            case 6->{
                for(String q:c.queries)row(q,false,()->{var p=new PlayerScreen();open(p);p.query(q);});
                row("Очистить историю поиска",false,()->{c.queries.clear();offset=0;});
            }
            case 7->{for(String s:Features.summary())row(s,s.startsWith("•"),()->{});}
            case 8->{
                row("YMusic "+Features.VERSION,true,()->{});
                for(String line:News.lines)row(line,false,()->{});
                row("Открыть плеер",true,()->open(new PlayerScreen()));
            }
            case 9->{
                row("Discord • "+Presence.status,c.discord,()->{
                    if(c.discord)c.discord=false;
                    else if(draft.matches("[0-9]{15,22}")){c.discordId=draft;c.discord=true;}
                    else Features.msg("Введи Application ID");
                    if(!c.discord)Presence.update(null,"");
                });
                row("Windows • нужен запущенный Discord",false,()->{});
                row("Передаются название трека и артист",false,()->{});
            }
        }
        if(total>rows){
            btn(x,height-29,36,"<",false,()->scroll(-rows));
            btn(x+w-36,height-29,36,">",false,()->scroll(rows));
        }
    }
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float d){
        g.fill(0,0,width,height,0xfb0d1015);
        g.text(font,pages[page],x+45,18,CoverCache.accent(),false);
        if(total>rows)g.text(font,(offset+1)+" – "+Math.min(total,offset+rows)+" / "+total,width/2-32,height-23,0xffadb6c3,false);
        String msg=System.currentTimeMillis()<Features.until?Features.notice:page==5?ListenTogether.note():"";
        g.text(font,Ui.fit(font,msg,w),x,35,0xffffdb4d,false);
        super.extractRenderState(g,mx,my,d);
    }
}
