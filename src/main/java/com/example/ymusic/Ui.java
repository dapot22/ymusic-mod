package com.example.ymusic;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Общие мелочи для рисования интерфейса. */
public final class Ui {
    private Ui() {}

    static void panel(GuiGraphicsExtractor g, int x, int y, int r, int b, int color) {
        if (r-x < 6 || b-y < 6) {
            if (r>x && b>y) g.fill(x,y,r,b,color);
            return;
        }
        g.fill(x+3,y,r-3,y+1,color);
        g.fill(x+1,y+1,r-1,y+3,color);
        g.fill(x,y+3,r,b-3,color);
        g.fill(x+1,b-3,r-1,b-1,color);
        g.fill(x+3,b-1,r-3,b,color);
    }

    static void wave(GuiGraphicsExtractor g, int x, int y, int color) {
        for (int i=0; i<5; i++) {
            int h = switch(i) {case 1 -> 6; case 2 -> 4; case 3 -> 7; default -> 2;};
            if(YmusicMod.config.animations && AudioPlayer.nowTrack()!=null && !AudioPlayer.isPaused())
                h=2+(int)(5.5*(.5+.5*Math.sin(System.nanoTime()/145000000.+i*1.7)));
            g.fill(x+i*3,y-h,x+i*3+2,y+h,color);
        }
    }

    public static String fit(Font font, String s, int maxWidth) {
        if (font.width(s) <= maxWidth) {
            return s;
        }
        String ellipsis = "...";
        while (!s.isEmpty() && font.width(s + ellipsis) > maxWidth) {
            s = s.substring(0, s.length() - 1);
        }
        return s + ellipsis;
    }

    public static String formatTime(long ms) {
        long sec = Math.max(0, ms) / 1000;
        return (sec / 60) + ":" + String.format("%02d", sec % 60);
    }

    public static void drawCover(GuiGraphicsExtractor g, String coverUrl, int x, int y, int size, int placeholder) {
        Identifier id = CoverCache.get(coverUrl);
        if (id != null) {
            g.blit(RenderPipelines.GUI_TEXTURED, id, x, y, 0, 0, size, size,
                    CoverCache.SIZE, CoverCache.SIZE, CoverCache.SIZE, CoverCache.SIZE);
        } else {
            panel(g, x, y, x + size, y + size, placeholder);
            wave(g,x+size/2-7,y+size/2,0xFF88919D);
        }
    }
}
