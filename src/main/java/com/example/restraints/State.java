package com.example.restraints;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Server: the attachment is authoritative. Client: a synced copy. */
public final class State {
    public static final int DOWNED = 1, CUFFED = 2, TAPED = 4, BAGGED = 8, SHACKLED = 16;

    public static final Map<UUID, Integer> CLIENT_FLAGS = new ConcurrentHashMap<>();
    /** victim -> holder */
    public static final Map<UUID, UUID> CLIENT_LEASH = new ConcurrentHashMap<>();
    public static final Map<UUID, UUID> LEASH = new ConcurrentHashMap<>();
    /** Read from the voice chat thread. */
    public static final Set<UUID> MUTED = ConcurrentHashMap.newKeySet();

    public static int flags(Player p) {
        return p.level().isClientSide ? CLIENT_FLAGS.getOrDefault(p.getUUID(), 0) : p.getData(Restraints.FLAGS);
    }

    public static boolean has(Player p, int flag) {
        return (flags(p) & flag) != 0;
    }

    public static boolean restrained(Player p) {
        return has(p, DOWNED | CUFFED);
    }

    public static UUID holder(Player victim) {
        return (victim.level().isClientSide ? CLIENT_LEASH : LEASH).get(victim.getUUID());
    }

    public static void set(ServerPlayer p, int flag, boolean on) {
        int f = flags(p);
        p.setData(Restraints.FLAGS, on ? f | flag : f & ~flag);
        if (on && (flag & (DOWNED | CUFFED)) != 0) {
            p.stopUsingItem();
            p.stopRiding();
            p.closeContainer();
        }
        refresh(p);
    }

    public static void refresh(ServerPlayer p) {
        if (has(p, TAPED)) MUTED.add(p.getUUID());
        else MUTED.remove(p.getUUID());
        Net.sync(p);
    }
}
