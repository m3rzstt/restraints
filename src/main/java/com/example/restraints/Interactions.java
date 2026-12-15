package com.example.restraints;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.List;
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
    private static final Map<UUID, Long> LAST_USE = new HashMap<>();

    static void forget(UUID id) {
        REVIVES.remove(id);
        CUFFING.remove(id);
        LAST_USE.remove(id);
    }

    /** Runs on both sides so the client suppresses vanilla actions; changes happen on the server only. */
    static boolean handle(Player actor, Player target) {
        ItemStack stack = actor.getMainHandItem();
        int f = State.flags(target);
        boolean cuffed = (f & State.CUFFED) != 0, downed = (f & State.DOWNED) != 0;
        boolean removable = actor.getUUID().equals(State.holder(target))
                || (f & (State.BAGGED | State.TAPED | State.SHACKLED)) != 0;

        if (stack.is(Restraints.KEY.get()) && cuffed) {
            if (actor instanceof ServerPlayer a) {
                if (target.getUUID().equals(boundTo(stack))) {
                    stack.shrink(1);
                    uncuff(a, (ServerPlayer) target);
                } else {
                    a.displayClientMessage(Component.translatable("restraints.wrong_key"), true);
                }
            }
        } else if (stack.is(Restraints.HANDCUFFS.get()) && downed && !cuffed) {
            if (actor instanceof ServerPlayer a) startCuff(a, (ServerPlayer) target);
        } else if (stack.is(Items.LEAD) && cuffed && State.holder(target) == null) {
            if (actor instanceof ServerPlayer a) {
                stack.shrink(1);
                State.LEASH.put(target.getUUID(), a.getUUID());
                State.refresh((ServerPlayer) target);
            }
        } else if (cuffed && stack.is(Restraints.TAPE.get()) && (f & (State.TAPED | State.BAGGED)) == 0) {
            apply(actor, target, stack, State.TAPED);
        } else if (cuffed && stack.is(Restraints.BAG.get()) && (f & State.BAGGED) == 0) {
            apply(actor, target, stack, State.BAGGED);
        } else if (cuffed && stack.is(Restraints.SHACKLES.get()) && (f & State.SHACKLED) == 0) {
            apply(actor, target, stack, State.SHACKLED);
        } else if (stack.isEmpty() && cuffed && actor.isShiftKeyDown()) {
            if (actor instanceof ServerPlayer a && !held(a)) Search.open(a, (ServerPlayer) target);
        } else if (stack.isEmpty() && downed && !actor.isShiftKeyDown()) {
            if (actor instanceof ServerPlayer a) {
                held(a);
                Revive r = REVIVES.computeIfAbsent(a.getUUID(), k -> new Revive());
                if (!target.getUUID().equals(r.target)) {
                    r.target = target.getUUID();
                    r.progress = 0;
                }
                r.lastClick = a.level().getGameTime();
            }
        } else if (stack.isEmpty() && cuffed && removable) {
            if (actor instanceof ServerPlayer a && !held(a)) removeOne(a, (ServerPlayer) target);
        } else {
            return false;
        }
        return true;
    }

    /** True while the use button is still held from an earlier click. */
    private static boolean held(ServerPlayer actor) {
        long now = actor.level().getGameTime();
        Long previous = LAST_USE.put(actor.getUUID(), now);
        return previous != null && now - previous <= 6;
    }

    private static UUID boundTo(ItemStack key) {
        CompoundTag tag = key.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.hasUUID("target") ? tag.getUUID("target") : null;
    }

    private static ItemStack keyFor(ServerPlayer target) {
        ItemStack key = new ItemStack(Restraints.KEY.get());
        CompoundTag tag = new CompoundTag();
        tag.putUUID("target", target.getUUID());
        key.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        key.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("restraints.key_for", target.getGameProfile().getName()))));
        return key;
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

    /** Everything else depends on the cuffs, so it all comes off with them. */
    private static void uncuff(ServerPlayer actor, ServerPlayer target) {
        if (State.LEASH.remove(target.getUUID()) != null) give(actor, Items.LEAD);
        if (State.has(target, State.BAGGED)) give(actor, Restraints.BAG.get());
        if (State.has(target, State.SHACKLED)) give(actor, Restraints.SHACKLES.get());
        State.set(target, State.CUFFED | State.BAGGED | State.TAPED | State.SHACKLED, false);
        give(actor, Restraints.HANDCUFFS.get());
    }

    private static void startCuff(ServerPlayer actor, ServerPlayer target) {
        CUFFING.put(actor.getUUID(), new Cuffing(target.getUUID(), actor.level().getGameTime()));
        PacketDistributor.sendToPlayer(actor, new Net.OpenCuff(target.getUUID()));
    }

    static void finishCuff(ServerPlayer actor, Net.CuffResult result) {
        Cuffing c = CUFFING.remove(actor.getUUID());
        if (c == null || !result.success() || !c.target().equals(result.target())) return;
        long elapsed = actor.level().getGameTime() - c.start();
        ServerPlayer target = actor.server.getPlayerList().getPlayer(c.target());
        ItemStack held = actor.getMainHandItem();
        if (elapsed < 10 || elapsed > 600 || target == null || State.restrained(actor)
                || !held.is(Restraints.HANDCUFFS.get()) || target.level() != actor.level()
                || actor.distanceToSqr(target) > 16
                || !State.has(target, State.DOWNED) || State.has(target, State.CUFFED)) return;
        held.shrink(1);
        State.set(target, State.CUFFED, true);
        ItemHandlerHelper.giveItemToPlayer(actor, keyFor(target));
        // Leave a personal escape key at the restrained player's feet to be picked up.
        target.spawnAtLocation(keyFor(target));
    }


    /** A personal key picked up by its owner releases every restraint at once. */
    static void trySelfRelease(ServerPlayer player) {
        if (!State.has(player, State.CUFFED)) return;
        for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
            ItemStack stack = player.getInventory().getItem(i);
            if (stack.is(Restraints.KEY.get()) && player.getUUID().equals(boundTo(stack))) {
                stack.shrink(1);
                uncuff(player, player);
                player.getInventory().setChanged();
                return;
            }
        }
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
            target.setHealth(6); // three hearts
            State.set(target, State.DOWNED, false);
        }
    }
}
