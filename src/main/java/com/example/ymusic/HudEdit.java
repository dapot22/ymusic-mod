package com.example.ymusic;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
class HudEdit extends Screen {
    final Screen parent;
    HudEdit(Screen p){super(Component.literal("HUD"));parent=p;}
    public void onClose(){YmusicMod.config.save();Minecraft.getInstance().gui.setScreen(parent);}
    protected void init(){
        var c=YmusicMod.config;
        String[] labels={"Размер "+c.hudSize+"%","Фон "+c.opacity+"%","Сброс","Готово"};
        for(int i=0;i<4;i++){
            int k=i;
            addRenderableWidget(FlatButton.text(4+i*(width-8)/4,height-30,(width-8)/4-3,20,FlatButton.Style.NORMAL,labels[i],()->{
                if(k==0)c.hudSize=c.hudSize>=150?70:c.hudSize+10;
                if(k==1)c.opacity=c.opacity>=100?20:c.opacity+10;
                if(k==2){c.hudX=c.hudY=-1;c.hudSize=100;c.opacity=90;}
                if(k==3)onClose();else rebuildWidgets();
            }));
        }
    }
    void place(MouseButtonEvent e){
        var c=YmusicMod.config;double s=c.hudSize/100.;
        c.hudX=Math.clamp((e.x()-85*s)/Math.max(1,width-170*s),0.,1.);
        c.hudY=Math.clamp((e.y()-21*s)/Math.max(1,height-42*s),0.,1.);c.showHud=true;
    }
    public boolean mouseClicked(MouseButtonEvent e,boolean twice){if(e.y()<height-34){place(e);return true;}return super.mouseClicked(e,twice);}
    public boolean mouseDragged(MouseButtonEvent e,double dx,double dy){place(e);return true;}
    public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float d){
        g.fill(0,0,width,height,0x99091218);HudOverlay.card(g,width,height,6,true);super.extractRenderState(g,mx,my,d);
    }
}
