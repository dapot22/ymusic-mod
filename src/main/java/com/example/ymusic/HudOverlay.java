package com.example.ymusic;

import com.example.ymusic.YandexMusicApi.Track;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;

/** Карточка «сейчас играет» в правом верхнем углу экрана. */
public final class HudOverlay {
    private static final int W = 170;
    private static final int H = 42;
    private static final int ACCENT = 0xFFFFDB4D;

    private HudOverlay() {}

    public static void register() {
        HudElementRegistry.attachElementBefore(
                VanillaHudElements.CHAT,
                Identifier.fromNamespaceAndPath(YmusicMod.MOD_ID, "now_playing"),
                HudOverlay::extract);
    }

    private static void extract(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Font font = mc.font;
        if(mc.gui.screen()==null&&System.currentTimeMillis()<Features.until)g.text(font,Features.notice,8,48,0xffffdb4d,true);
        if(mc.gui.screen()==null)nameTag(g,mc,font);
        if(mc.gui.screen()==null)Karaoke.draw(g,font,mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight());
        int x = mc.getWindow().getGuiScaledWidth() - W - 6;
        int topY = 4;
        // не закрываем значки эффектов зелий
        if (mc.player != null && !mc.player.getActiveEffects().isEmpty()) {
            topY += 52;
        }

        // приглашение слушать вместе показываем всегда, даже если карточка музыки выключена
        String inviter = ListenTogether.pendingFrom();
        boolean invite = !inviter.isEmpty();
        if (invite) {
            Ui.panel(g, x, topY, x + W, topY + 30, 0xE612161D);
            
            g.text(font, Ui.fit(font, inviter + " зовёт слушать вместе", W - 12), x + 8, topY + 6, 0xFFFFFFFF, false);
            g.text(font, "Нажми Y, вкладка «Вместе»", x + 8, topY + 18, 0xFFB3BAC4, false);
        }

        if (!YmusicMod.config.showHud) {
            return;
        }
        card(g,mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight(),topY+(invite?36:0),false);
    }
    static void nameTag(GuiGraphicsExtractor g,Minecraft mc,Font font){
        if(!ListenTogether.showHost||mc.level==null||mc.player==null||AudioPlayer.nowTrack()==null)return;
        for(var p:mc.level.players())if(p.getName().getString().equalsIgnoreCase(ListenTogether.partner())&&mc.player.distanceTo(p)<24&&!p.isInvisible()&&mc.player.hasLineOfSight(p)){
            var v=mc.gameRenderer.projectPointToScreen(p.position().add(0,p.getBbHeight()+.65,0));
            if(v.z<0||v.z>1)return;
            String s=Ui.fit(font,AudioPlayer.nowTrack().title(),120);
            g.text(font,s,(int)((v.x+1)*mc.getWindow().getGuiScaledWidth()/2)-font.width(s)/2,(int)((1-v.y)*mc.getWindow().getGuiScaledHeight()/2),CoverCache.accent(),true);
        }
    }
    static void card(GuiGraphicsExtractor g,int width,int height,int topY,boolean preview){
        Minecraft mc=Minecraft.getInstance();var font=mc.font;
        var c=YmusicMod.config;
        Track t = AudioPlayer.nowTrack();
        if(t==null&&preview)t=new Track("0","YMusic","Перетащи карточку",100,null,null);
        if (t == null) {
            t = PlayQueue.current();
        }
        if (t == null) {
            return;
        }

        int x=width-W-6;int y;
        if (YmusicMod.config.hudBottom) {
            y = mc.getWindow().getGuiScaledHeight() - H - 6;
        } else {
            y = topY;
        }

        float scale=c.hudSize/100f;
        x=c.hudX<0?(int)(width-W*scale-6):(int)((width-W*scale)*c.hudX);
        if(c.hudY>=0)y=(int)((height-H*scale)*c.hudY);
        else if(c.hudBottom)y=(int)(height-H*scale-6);
        g.pose().pushMatrix();g.pose().translate(x,y);g.pose().scale(scale,scale);x=y=0;
        Ui.panel(g,x,y,x+W,y+H,(c.opacity*255/100<<24)|0x12161d);
        
        Ui.drawCover(g, t.coverUrl(), x + 6, y + 5, 32, 0xFF35353C);

        int tx = x + 44;
        int tw = W - 50;
        String prefix = AudioPlayer.isPaused() ? "Пауза: " : "";
        g.text(font, Ui.fit(font, prefix + t.title(), tw), tx, y + 7, 0xFFFFFFFF, false);
        g.text(font, Ui.fit(font, t.artists(), tw), tx, y + 19, 0xFFB3BAC4, false);

        long total = Math.max(1L, t.durationMs());
        long elapsed = Math.min(total, AudioPlayer.elapsedMs());
        g.fill(tx, y + 32, tx + tw, y + 34, 0xFF414855);
        g.fill(tx, y + 32, tx + (int) (tw * elapsed / total), y + 34, CoverCache.accent());
        g.pose().popMatrix();
    }
}
