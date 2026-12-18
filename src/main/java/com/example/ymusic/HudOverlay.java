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
        Karaoke.draw(g,font,mc.getWindow().getGuiScaledWidth(),mc.getWindow().getGuiScaledHeight());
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
        Track t = AudioPlayer.nowTrack();
        if (t == null) {
            t = PlayQueue.current();
        }
        if (t == null) {
            return;
        }

        int y;
        if (YmusicMod.config.hudBottom) {
            y = mc.getWindow().getGuiScaledHeight() - H - 6;
        } else {
            y = topY + (invite ? 36 : 0);
        }

        Ui.panel(g, x, y, x + W, y + H, 0xE612161D);
        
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
    }
}
