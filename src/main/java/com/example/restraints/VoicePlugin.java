package com.example.restraints;

import de.maxhenkel.voicechat.api.ForgeVoicechatPlugin;
import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;

/** Loaded only by Simple Voice Chat, so the mod also runs without it. */
@ForgeVoicechatPlugin
public class VoicePlugin implements VoicechatPlugin {
    @Override
    public String getPluginId() {
        return Restraints.ID;
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, event -> {
            VoicechatConnection c = event.getSenderConnection();
            if (c != null && State.MUTED.contains(c.getPlayer().getUuid())) event.cancel();
        });
    }
}
