package com.example.ymusic;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class YmusicConfig {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path PATH = FabricLoader.getInstance().getConfigDir().resolve("ymusic.json");

    /** OAuth-токен аккаунта Яндекса. Хранится открытым текстом, никому не показывай. */
    public String token = "";
    public volatile int bass, middle, treble;
    public boolean karaoke=false, followLyrics=false;
    public boolean dynamic = true, animations = true;
    public int mood=0,repeat,theme,hudSize=100,opacity=90,musicMix=36,micMix=100;
    public boolean shuffle,fade,vinyl,world,combat,rain,ride,shareStatus,discord,radio,visual=true;
    public String discordId="",seen="",dimension="";
    public double homeX,homeY,homeZ,hudX=-1,hudY=-1;
    public int radius=24;
    public java.util.List<String> queries=new java.util.ArrayList<>();
    public java.util.Map<String,YandexMusicApi.Track> discs=new java.util.HashMap<>();
    public volatile boolean autoUpdate=true;
    public float volume = 0.8f;

    /** Показывать карточку «сейчас играет» на экране. */
    public boolean showHud = true;
    /** true: карточка справа внизу, false: справа вверху. */
    public boolean hudBottom = false;
    /** Кнопки управления музыкой в главном меню, меню паузы и инвентаре. */
    public boolean miniControls = true;

    /** Команда личных сообщений на сервере (msg, w, tell, m, pm): через неё идут приглашения. */
    public String whisperCommand = "msg";
    /** Принимать приглашения слушать вместе. */
    public boolean acceptInvites = true;

    public static YmusicConfig load() {
        if (Files.exists(PATH)) {
            try {
                YmusicConfig cfg = GSON.fromJson(Files.readString(PATH), YmusicConfig.class);
                if (cfg != null) {
                    return cfg;
                }
            } catch (Exception e) {
                // файл не трогаем, чтобы не затереть токен
                YmusicMod.LOGGER.error("Не удалось прочитать config/ymusic.json", e);
            }
            return new YmusicConfig();
        }
        YmusicConfig cfg = new YmusicConfig();
        cfg.save();
        return cfg;
    }

    public void save() {
        try {
            Files.writeString(PATH, GSON.toJson(this));
        } catch (IOException e) {
            YmusicMod.LOGGER.error("Не удалось сохранить config/ymusic.json", e);
        }
    }
}
