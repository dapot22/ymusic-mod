package com.example.ymusic;

import com.example.ymusic.Icons.Icon;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Плоская минималистичная кнопка, нарисованная с нуля (без ванильных серых текстур).
 * Умеет быть текстовой, иконкой, строкой настройки с переключателем и просто невидимой областью клика.
 */
public class FlatButton extends Button {
    public enum Style { NORMAL, ACCENT, INVISIBLE }

    private static final int BG = 0xFF20252D;
    private static final int BG_HOVER = 0xFF303741;
    private static final int ACCENT = 0xFFFFDB4D;
    private static final int ACCENT_HOVER = 0xFFFFE680;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int TEXT_DARK = 0xFF111111;
    private static final int SWITCH_OFF = 0xFF49515D;

    private final Style style;
    private final Supplier<String> label;
    private final Supplier<String> value;
    private final BooleanSupplier toggle;
    private final Supplier<Icon> icon;

    private FlatButton(int x, int y, int w, int h, Style style, Supplier<String> label,
                       Supplier<String> value, BooleanSupplier toggle, Supplier<Icon> icon, OnPress onPress) {
        super(x, y, w, h, Component.empty(), onPress, DEFAULT_NARRATION);
        this.style = style;
        this.label = label;
        this.value = value;
        this.toggle = toggle;
        this.icon = icon;
    }

    /** Невидимая область клика: внешний вид рисует сам экран. */
    public static FlatButton hit(int x, int y, int w, int h, Runnable action) {
        return new FlatButton(x, y, w, h, Style.INVISIBLE, () -> "", null, null, null, b -> action.run());
    }

    /** Кнопка с текстом по центру. */
    public static FlatButton text(int x, int y, int w, int h, Style style, String label, Runnable action) {
        return new FlatButton(x, y, w, h, style, () -> label, null, null, null, b -> action.run());
    }

    /** Кнопка-иконка. */
    public static FlatButton icon(int x, int y, int w, int h, Supplier<Icon> icon, Runnable action) {
        return new FlatButton(x, y, w, h, Style.NORMAL, () -> "", null, null, icon, b -> action.run());
    }

    /** Строка настройки: подпись слева, справа переключатель (toggle) или текущее значение (value). */
    public static FlatButton row(int x, int y, int w, int h, String label,
                                 Supplier<String> value, BooleanSupplier toggle, Runnable action) {
        return new FlatButton(x, y, w, h, Style.NORMAL, () -> label, value, toggle, null, b -> action.run());
    }

    @Override
    public void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        if (style == Style.INVISIBLE) {
            return;
        }
        int x = getX();
        int y = getY();
        int w = this.width;
        int h = this.height;
        boolean hover = isHoveredOrFocused();
        int tint=CoverCache.accent();
        boolean accent = style == Style.ACCENT;
        Font font = Minecraft.getInstance().font;

        Ui.panel(g, x, y, x + w, y + h, accent ? (hover ? CoverCache.blend(tint,0xffffffff,.3) : tint) : (hover ? BG_HOVER : BG));

        if (icon != null) {
            Icons.draw(g, icon.get(), x + (w - 16) / 2, y + (h - 16) / 2, 16, hover);
            return;
        }

        int fg = accent ? TEXT_DARK : TEXT;
        int textY = y + (h - 8) / 2;
        String text = Ui.fit(font,label.get(),w-(toggle != null ? 52 : value != null ? 28+font.width(value.get()) : 8));

        if (toggle != null) {
            g.text(font, text, x + 10, textY, fg, false);
            int sw = 26;
            int sh = 12;
            int sx = x + w - 10 - sw;
            int sy = y + (h - sh) / 2;
            boolean on = toggle.getAsBoolean();
            Ui.panel(g, sx, sy, sx + sw, sy + sh, on ? tint : SWITCH_OFF);
            int knobX = on ? sx + sw - sh + 1 : sx + 1;
            Ui.panel(g, knobX, sy + 1, knobX + sh - 2, sy + sh - 1, on ? TEXT_DARK : TEXT);
        } else if (value != null) {
            g.text(font, text, x + 10, textY, fg, false);
            String v = value.get();
            g.text(font, v, x + w - 10 - font.width(v), textY, ACCENT, false);
        } else {
            g.text(font, text, x + (w - font.width(text)) / 2, textY, fg, false);
        }
    }
}
