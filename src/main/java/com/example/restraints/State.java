package com.example.restraints;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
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

    public static boolean supports(LivingEntity e) {
        return e instanceof Player || e instanceof Villager;
    }

    public static int flags(LivingEntity e) {
        return e.level().isClientSide ? CLIENT_FLAGS.getOrDefault(e.getUUID(), 0) : e.getData(Restraints.FLAGS);
    }

    public static boolean has(LivingEntity e, int flag) {
        return (flags(e) & flag) != 0;
    }

    public static boolean restrained(LivingEntity e) {
        return has(e, DOWNED | CUFFED);
    }

    public static UUID holder(LivingEntity victim) {
        return (victim.level().isClientSide ? CLIENT_LEASH : LEASH).get(victim.getUUID());
    }

    public static void set(LivingEntity e, int flag, boolean on) {
        int f = flags(e);
        e.setData(Restraints.FLAGS, on ? f | flag : f & ~flag);
        if (on && (flag & (DOWNED | CUFFED)) != 0) {
            e.stopUsingItem();
            e.stopRiding();
            if (e.isSleeping()) e.stopSleeping();
            if (e instanceof ServerPlayer p) p.closeContainer();
        }
        if (e instanceof Villager v) v.setSilent(has(v, TAPED));
        refresh(e);
    }

    public static void refresh(LivingEntity e) {
        if (e instanceof Player) {
            if (has(e, TAPED)) MUTED.add(e.getUUID());
            else MUTED.remove(e.getUUID());
        }
        Net.sync(e);
    }
}
