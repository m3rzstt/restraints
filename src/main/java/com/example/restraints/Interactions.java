package com.example.restraints;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class Interactions {
    private static final int REVIVE_TICKS = 100;

    private static final class Revive {
        UUID target;
        long lastClick;
        int progress;
    }

    private record Cuffing(UUID target, long start) {}

    private static final Map<UUID, Revive> REVIVES = new HashMap<>();
    private static final Map<UUID, Cuffing> CUFFING = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();

    static void forget(UUID id) {
        REVIVES.remove(id);
        CUFFING.remove(id);
        COOLDOWN.remove(id);
    }

    /** Runs on both sides so the client suppresses vanilla actions; changes happen on the server only. */
    static boolean handle(Player actor, Player target) {
        ItemStack stack = actor.getMainHandItem();
        int f = State.flags(target);
        boolean cuffed = (f & State.CUFFED) != 0, downed = (f & State.DOWNED) != 0;

        if (stack.is(Restraints.KEY.get()) && cuffed) {
            if (actor instanceof ServerPlayer a) uncuff(a, (ServerPlayer) target);
        } else if (stack.is(Restraints.HANDCUFFS.get()) && downed && !cuffed) {
            if (actor instanceof ServerPlayer a) startCuff(a, (ServerPlayer) target);
        } else if (stack.is(Items.LEAD) && cuffed && State.holder(target) == null) {
            if (actor instanceof ServerPlayer a) {
                stack.shrink(1);
                State.LEASH.put(target.getUUID(), a.getUUID());
                State.refresh((ServerPlayer) target);
            }
        } else if (stack.is(Restraints.TAPE.get()) && (f & (State.TAPED | State.BAGGED)) == 0) {
            apply(actor, target, stack, State.TAPED);
        } else if (stack.is(Restraints.BAG.get()) && (f & State.BAGGED) == 0) {
            apply(actor, target, stack, State.BAGGED);
        } else if (stack.is(Restraints.SHACKLES.get()) && (f & State.SHACKLED) == 0) {
            apply(actor, target, stack, State.SHACKLED);
        } else if (stack.isEmpty() && actor.isShiftKeyDown()
                && (actor.getUUID().equals(State.holder(target)) || (f & (State.BAGGED | State.TAPED | State.SHACKLED)) != 0)) {
            if (actor instanceof ServerPlayer a) removeOne(a, (ServerPlayer) target);
        } else if (stack.isEmpty() && !actor.isShiftKeyDown() && downed) {
            if (actor instanceof ServerPlayer a) {
                Revive r = REVIVES.computeIfAbsent(a.getUUID(), k -> new Revive());
                if (!target.getUUID().equals(r.target)) {
                    r.target = target.getUUID();
                    r.progress = 0;
                }
                r.lastClick = a.level().getGameTime();
            }
        } else {
            return false;
        }
        return true;
    }

    private static void apply(Player actor, Player target, ItemStack stack, int flag) {
        if (actor instanceof ServerPlayer) {
            stack.shrink(1);
            State.set((ServerPlayer) target, flag, true);
        }
    }

    private static void give(ServerPlayer p, Item item) {
        ItemHandlerHelper.giveItemToPlayer(p, new ItemStack(item));
    }

    private static void removeOne(ServerPlayer actor, ServerPlayer target) {
        long now = actor.level().getGameTime();
        if (now < COOLDOWN.getOrDefault(actor.getUUID(), 0L)) return;
        COOLDOWN.put(actor.getUUID(), now + 10);

        if (actor.getUUID().equals(State.holder(target))) {
            State.LEASH.remove(target.getUUID());
            give(actor, Items.LEAD);
            State.refresh(target);
        } else if (State.has(target, State.BAGGED)) {
            State.set(target, State.BAGGED, false);
            give(actor, Restraints.BAG.get());
        } else if (State.has(target, State.TAPED)) {
            State.set(target, State.TAPED, false);
        } else if (State.has(target, State.SHACKLED)) {
            State.set(target, State.SHACKLED, false);
            give(actor, Restraints.SHACKLES.get());
        }
    }

    private static void uncuff(ServerPlayer actor, ServerPlayer target) {
        if (State.LEASH.remove(target.getUUID()) != null) give(actor, Items.LEAD);
        State.set(target, State.CUFFED, false);
        give(actor, Restraints.HANDCUFFS.get());
    }

    private static boolean hasKey(Player p) {
        return p.getInventory().contains(new ItemStack(Restraints.KEY.get()));
    }

    private static void startCuff(ServerPlayer actor, ServerPlayer target) {
        if (!hasKey(actor)) {
            actor.displayClientMessage(Component.translatable("restraints.need_key"), true);
            return;
        }
        CUFFING.put(actor.getUUID(), new Cuffing(target.getUUID(), actor.level().getGameTime()));
        PacketDistributor.sendToPlayer(actor, new Net.OpenCuff(target.getUUID()));
    }

    static void finishCuff(ServerPlayer actor, Net.CuffResult result) {
        Cuffing c = CUFFING.remove(actor.getUUID());
        if (c == null || !result.success() || !c.target().equals(result.target())) return;
        long elapsed = actor.level().getGameTime() - c.start();
        ServerPlayer target = actor.server.getPlayerList().getPlayer(c.target());
        ItemStack held = actor.getMainHandItem();
        if (elapsed < 10 || elapsed > 600 || target == null || State.restrained(actor) || !hasKey(actor)
                || !held.is(Restraints.HANDCUFFS.get()) || target.level() != actor.level()
                || actor.distanceToSqr(target) > 16
                || !State.has(target, State.DOWNED) || State.has(target, State.CUFFED)) return;
        held.shrink(1);
        State.set(target, State.CUFFED, true);
    }

    static void tickRevive(ServerPlayer actor) {
        Revive r = REVIVES.get(actor.getUUID());
        if (r == null) return;
        ServerPlayer target = actor.server.getPlayerList().getPlayer(r.target);
        // Holding the use button repeats the interaction every 4 ticks.
        if (target == null || actor.level().getGameTime() - r.lastClick > 6 || State.restrained(actor)
                || target.level() != actor.level() || actor.distanceToSqr(target) > 16
                || !actor.getMainHandItem().isEmpty() || !State.has(target, State.DOWNED)) {
            REVIVES.remove(actor.getUUID());
            return;
        }
        r.progress++;
        actor.displayClientMessage(Component.translatable("restraints.reviving", r.progress * 100 / REVIVE_TICKS), true);
        if (r.progress >= REVIVE_TICKS) {
            REVIVES.remove(actor.getUUID());
            target.setHealth(target.getMaxHealth() / 2);
            State.set(target, State.DOWNED, false);
        }
    }
}
