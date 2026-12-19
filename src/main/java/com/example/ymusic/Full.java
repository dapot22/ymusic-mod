package com.example.ymusic;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
class Full extends Screen {
    final Screen parent;
    Full(Screen p){super(Component.literal("Сейчас играет"));parent=p;}
    public boolean isPauseScreen(){return false;}
    public void onClose(){Minecraft.getInstance().gui.setScreen(parent);}
    protected void init(){
        Runnable[] actions={PlayQueue::prev,AudioPlayer::togglePause,PlayQueue::next};
        for(int i=0;i<3;i++){
            int k=i;
            addRenderableWidget(FlatButton.icon(width/2-54+i*40,height-36,28,24,
                ()->k==0?Icons.Icon.PREV:k==2?Icons.Icon.NEXT:AudioPlayer.isPaused()?Icons.Icon.PLAY:Icons.Icon.PAUSE,actions[k]));
        }
        addRenderableWidget(FlatButton.text(10,10,26,20,FlatButton.Style.NORMAL,"<",this::onClose));
    }
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float delta){
        int tint=CoverCache.accent(),cx=width/2;
        var c=YmusicMod.config;var t=AudioPlayer.nowTrack();
        g.fill(0,0,width,height,0xff0c1016);
        if(t!=null){
            var grid=t.coverUrl()==null?null:CoverCache.blur.get(t.coverUrl());
            if(grid!=null)for(int i=0;i<32;i++)for(int j=0;j<20;j++)
                g.fill(i*width/32,j*height/20,(i+1)*width/32,(j+1)*height/20,grid[j*32+i]);
            double time=c.animations?AudioPlayer.elapsedMs()/1000.:0;
            int side=Math.max(42,Math.min(width/2,height-162)),cy=side/2+14+(int)(Math.sin(time)*3);
            int size=side;
            if(c.vinyl){
                for(int j=-side/2;j<=side/2;j++){
                    int dx=(int)Math.sqrt(side*side/4.-j*j);
                    g.fill(cx-dx,cy+j,cx+dx+1,cy+j+1,0xff101218);
                }
                for(int i=0;i<64;i++){
                    int px=cx+(int)(Math.cos(time*2+i*.013)*side*.43),py=cy+(int)(Math.sin(time*2+i*.013)*side*.43);
                    g.fill(px,py,px+2,py+2,tint);
                }
                size=side/2;
            }
            var pose=g.pose();pose.pushMatrix();pose.translate(cx,cy);
            if(c.vinyl)pose.rotate((float)(time*2));
            Ui.drawCover(g,t.coverUrl(),-size/2,-size/2,size,0xff283243);
            pose.popMatrix();
            String title=Ui.fit(font,t.title(),width-32),artist=Ui.fit(font,t.artists(),width-32);
            g.text(font,title,cx-font.width(title)/2,side+25,0xffffffff,false);
            g.text(font,artist,cx-font.width(artist)/2,side+38,tint,false);
            Karaoke.draw(g,font,width,height,true);
            if(c.visual&&!AudioPlayer.isPaused())for(int i=0;i<28;i++){
                int x=cx-84+i*6,b=(int)(Features.bars[i]*14);
                g.fill(x,height-42-b,x+4,height-41,tint);
            }
        }else g.text(font,"Выбери трек",cx-35,height/2,tint,false);
        super.extractRenderState(g,mx,my,delta);
    }
}
