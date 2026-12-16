package com.example.restraints;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.ItemTags;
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
    public static final Map<UUID, BlockPos> CLIENT_ANCHOR = new ConcurrentHashMap<>();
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

    /** A prisoner may still dig, and nothing else. */
    public static boolean mayMine(LivingEntity e) {
        return has(e, CUFFED) && !has(e, DOWNED);
    }

    /** Digging is allowed only with a pickaxe in hand. */
    public static boolean mayDig(LivingEntity e) {
        return mayMine(e) && e.getMainHandItem().is(ItemTags.PICKAXES);
    }

    public static boolean restrained(LivingEntity e) {
        return has(e, DOWNED | CUFFED);
    }

    public static UUID holder(LivingEntity victim) {
        return (victim.level().isClientSide ? CLIENT_LEASH : LEASH).get(victim.getUUID());
    }

    public static BlockPos anchor(LivingEntity e) {
        if (e.level().isClientSide) return CLIENT_ANCHOR.get(e.getUUID());
        return e.hasData(Restraints.ANCHOR) ? BlockPos.of(e.getData(Restraints.ANCHOR)) : null;
    }

    public static void set(LivingEntity e, int flag, boolean on) {
        int f = flags(e);
        e.setData(Restraints.FLAGS, on ? f | flag : f & ~flag);
        if (on && (flag & (DOWNED | CUFFED)) != 0) {
            e.stopUsingItem();
            e.stopRiding();
            if (e.isSleeping()) e.stopSleeping();
            if (on && (flag & DOWNED) != 0) e.setData(Restraints.TIMER, 600);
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
