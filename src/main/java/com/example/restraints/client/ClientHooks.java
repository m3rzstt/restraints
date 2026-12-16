package com.example.restraints.client;

import com.example.restraints.Net;
import com.example.restraints.State;
import net.minecraft.client.Minecraft;

public final class ClientHooks {
    public static void sync(Net.Sync p) {
        State.CLIENT_FLAGS.put(p.player(), p.flags());
        if (p.anchor().isPresent()) State.CLIENT_ANCHOR.put(p.player(), p.anchor().get());
        else State.CLIENT_ANCHOR.remove(p.player());
        if (p.holder().isPresent()) State.CLIENT_LEASH.put(p.player(), p.holder().get());
        else State.CLIENT_LEASH.remove(p.player());
    }

    public static void openCuff(Net.OpenCuff p) {
        Minecraft mc = Minecraft.getInstance();
        if (p.mode() == 2) mc.setScreen(new LockpickScreen(p.target(), p.target().equals(mc.player.getUUID())));
        else mc.setScreen(new CuffScreen(p.target(), p.mode() == 1));
    }
}
