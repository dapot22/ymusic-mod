package com.example.ymusic;
import su.plo.voice.api.addon.*;
import su.plo.voice.api.addon.annotation.Addon;
import su.plo.voice.api.client.PlasmoVoiceClient;
import su.plo.voice.api.client.event.audio.capture.AudioCaptureEvent;
import su.plo.voice.api.event.EventSubscribe;

@Addon(id="ymusic",name="YMusic",scope=AddonLoaderScope.CLIENT,version="0.11.0",authors={"YMusic"})
public final class VoiceAddon implements AddonInitializer {
    static void load(){PlasmoVoiceClient.getAddonsLoader().load(new VoiceAddon());}
    public void onAddonInitialize(){VoiceMusic.ready=true;}
    public void onAddonShutdown(){VoiceMusic.ready=VoiceMusic.enabled=false;}
    @EventSubscribe
    public void capture(AudioCaptureEvent event){
        if(!VoiceMusic.enabled)return;
        var fmt=event.getDevice().getFormat();
        VoiceMusic.mix(event.getSamples(),fmt.getChannels(),fmt.getSampleRate());
    }
}
