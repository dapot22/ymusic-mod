package com.example.ymusic;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.components.AbstractWidget;
import com.example.ymusic.FlatButton.Style;
import com.example.ymusic.Icons.Icon;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;

import java.lang.reflect.Method;

/** Кнопки управления музыкой в главном меню, меню паузы и инвентаре (левый верхний угол). */
public final class MiniControls {
    /**
     * Метод Screen.addRenderableWidget защищённый, а в Fabric API его обёртка называется по-разному
     * в разных версиях, поэтому вызываем его напрямую через рефлексию.
     */
    private static final Method ADD_WIDGET = findAddWidget();

    private MiniControls() {}

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) -> {
            if (!YmusicMod.config.miniControls) {
                return;
            }
            if (!(screen instanceof TitleScreen)
                    && !(screen instanceof PauseScreen)
                    && !(screen instanceof AbstractContainerScreen<?>)) {
                return;
            }
            int x = 8;
            int y = 8;

            add(screen, FlatButton.icon(x, y, 20, 20, () -> Icon.PREV, PlayQueue::prev));
            add(screen, FlatButton.icon(x + 22, y, 20, 20,
                    () -> AudioPlayer.isPaused() || AudioPlayer.nowTrack() == null ? Icon.PLAY : Icon.PAUSE,
                    AudioPlayer::togglePause));
            add(screen, FlatButton.icon(x + 44, y, 20, 20, () -> Icon.NEXT, PlayQueue::next));
            add(screen, FlatButton.icon(x + 66, y, 20, 20, () -> Icon.STOP, PlayQueue::stopAll));
            add(screen, FlatButton.text(x + 88, y, 56, 20, Style.ACCENT, "Плеер",
                    () -> client.gui.setScreen(new PlayerScreen())));
        });
    }

    private static Method findAddWidget() {
        for (Method m : Screen.class.getDeclaredMethods()) {
            if (m.getName().equals("addRenderableWidget") && m.getParameterCount() == 1) {
                m.setAccessible(true);
                return m;
            }
        }
        YmusicMod.LOGGER.error("Не найден метод Screen.addRenderableWidget: кнопки в меню паузы не появятся");
        return null;
    }

    private static void add(Screen screen, AbstractWidget widget) {
        if (ADD_WIDGET == null) {
            return;
        }
        try {
            ADD_WIDGET.invoke(screen, widget);
        } catch (ReflectiveOperationException e) {
            YmusicMod.LOGGER.error("Не удалось добавить кнопку на экран", e);
        }
    }
}
