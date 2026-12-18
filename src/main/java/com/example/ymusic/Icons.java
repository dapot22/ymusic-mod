package com.example.ymusic;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/** Иконки из файла assets/ymusic/textures/gui/icons.png (ячейки 16x16, верхняя строка белая, нижняя жёлтая). */
public final class Icons {
    public enum Icon {
        PREV, PLAY, PAUSE, NEXT, STOP, VOLUME, MUTE, GEAR, SEARCH, HEART, LIST, NOTE, PLAY_CIRCLE, PAUSE_CIRCLE
    }

    private static final Identifier TEXTURE =
            Identifier.fromNamespaceAndPath(YmusicMod.MOD_ID, "textures/gui/icons.png");
    private static final Identifier CONTROLS = Identifier.fromNamespaceAndPath(YmusicMod.MOD_ID, "textures/gui/controls.png");
    private static final int CELL = 16;
    private static final int COLUMNS = Icon.values().length;
    private static final int ROWS = 2;

    private Icons() {}

    /** size лучше брать кратным 16 (16 или 32), тогда пиксели получаются ровными. */
    public static void draw(GuiGraphicsExtractor g, Icon icon, int x, int y, int size, boolean highlight) {
        int column = switch (icon) {
            case PREV -> 0;
            case PLAY -> 1;
            case PAUSE -> 2;
            case NEXT -> 3;
            case STOP -> 4;
            case PLAY_CIRCLE -> 5;
            case PAUSE_CIRCLE -> 6;
            default -> -1;
        };
        if (column >= 0) {
            final int cell = 96;
            g.blit(RenderPipelines.GUI_TEXTURED, CONTROLS, x, y,
                    column * cell, highlight ? cell : 0,
                    size, size, cell, cell, 7 * cell, 2 * cell);
            return;
        }
        g.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, x, y,
                icon.ordinal() * CELL, highlight ? CELL : 0,
                size, size, CELL, CELL, COLUMNS * CELL, ROWS * CELL);
    }
}

