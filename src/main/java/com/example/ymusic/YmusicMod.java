package com.example.ymusic;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class YmusicMod implements ClientModInitializer {
    public static final String MOD_ID = "ymusic";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    public static YmusicConfig config;
    private static KeyMapping openKey;

    @Override
    public void onInitializeClient() {
        config = YmusicConfig.load();
        AudioPlayer.setVolume(config.volume);
        Updates.start();

        KeyMapping.Category category = KeyMapping.Category.register(
                Identifier.fromNamespaceAndPath(MOD_ID, "main"));

        openKey = KeyMappingHelper.registerKeyMapping(new KeyMapping(
                "key.ymusic.open",
                InputConstants.KEY_Y,
                category));

        if(net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("plasmovoice")){
            try{VoiceAddon.load();}catch(LinkageError|RuntimeException ex){LOGGER.warn("Plasmo Voice недоступен",ex);}
        }
        Features.init(category);
        HudOverlay.register();
        MiniControls.register();
        ListenTogether.register();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            Features.tick(client);
            if(client.player==null)VoiceMusic.enabled=false;
            while (openKey.consumeClick()) {
                client.gui.setScreen(new PlayerScreen());
            }
        });
    }
}
