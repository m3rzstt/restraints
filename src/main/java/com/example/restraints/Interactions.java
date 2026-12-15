package com.example.restraints;

import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.entity.LivingEntity;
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

    /** mode: 0 cuffing, 1 own key, 2 lockpick */
    private record Cuffing(UUID target, long start, int mode) {}

    private static final Map<UUID, Revive> REVIVES = new HashMap<>();
    private static final Map<UUID, Cuffing> CUFFING = new HashMap<>();
    private static final Map<UUID, Long> LAST_USE = new HashMap<>();

    static void forget(UUID id) {
        REVIVES.remove(id);
        CUFFING.remove(id);
        LAST_USE.remove(id);
    }

    /** Runs on both sides so the client suppresses vanilla actions; changes happen on the server only. */
    static boolean handle(Player actor, LivingEntity target) {
        ItemStack stack = actor.getMainHandItem();
        int f = State.flags(target);
        boolean cuffed = (f & State.CUFFED) != 0, downed = (f & State.DOWNED) != 0;
        boolean removable = Leads.attached(target)
                || (f & (State.BAGGED | State.TAPED | State.SHACKLED)) != 0;

        if (stack.is(Restraints.KEY.get()) && cuffed) {
            if (actor instanceof ServerPlayer a) {
                if (target.getUUID().equals(boundTo(stack))) {
                    stack.shrink(1);
                    uncuff(a, target);
                } else {
                    a.displayClientMessage(Component.translatable("restraints.wrong_key"), true);
                }
            }
        } else if (stack.is(Restraints.LOCKPICK.get()) && cuffed) {
            if (actor instanceof ServerPlayer a && !held(a)) startLockpick(a, target);
        } else if (cuffed && target instanceof Player && stack.has(DataComponents.FOOD)) {
            if (actor instanceof ServerPlayer a) feed(a, (Player) target, stack);
        } else if (stack.is(Restraints.HANDCUFFS.get()) && downed && !cuffed) {
            if (actor instanceof ServerPlayer a) startCuff(a, target);
        } else if (stack.is(Items.LEAD) && cuffed) {
            if (actor instanceof ServerPlayer a && !held(a)) {
                if (a.isShiftKeyDown()) {
                    Leads.chain(a, target, stack);
                } else if (!Leads.attached(target)) {
                    stack.shrink(1);
                    Leads.follow(target, a, false);
                }
            }
        } else if (cuffed && stack.is(Restraints.TAPE.get()) && (f & (State.TAPED | State.BAGGED)) == 0) {
            apply(actor, target, stack, State.TAPED);
        } else if (cuffed && stack.is(Restraints.BAG.get()) && (f & State.BAGGED) == 0) {
            apply(actor, target, stack, State.BAGGED);
        } else if (cuffed && stack.is(Restraints.SHACKLES.get()) && (f & State.SHACKLED) == 0) {
            apply(actor, target, stack, State.SHACKLED);
        } else if (stack.isEmpty() && cuffed && actor.isShiftKeyDown()) {
            if (actor instanceof ServerPlayer a && !held(a)) SearchMenu.open(a, target);
        } else if (stack.isEmpty() && downed && !actor.isShiftKeyDown()) {
            if (actor instanceof ServerPlayer a) channel(a, target);
        } else if (stack.isEmpty() && cuffed && removable) {
            if (actor instanceof ServerPlayer a && !held(a)) removeOne(a, target);
        } else {
            return false;
        }
        return true;
    }

    /** Starts or keeps up the held revive. */
    private static void channel(ServerPlayer actor, LivingEntity target) {
        held(actor);
        Revive r = REVIVES.computeIfAbsent(actor.getUUID(), k -> new Revive());
        if (!target.getUUID().equals(r.target)) {
            r.target = target.getUUID();
            r.progress = 0;
        }
        r.lastClick = actor.level().getGameTime();
    }

    /** True while the use button is still held from an earlier click. */
    private static boolean held(ServerPlayer actor) {
        long now = actor.level().getGameTime();
        Long previous = LAST_USE.put(actor.getUUID(), now);
        return previous != null && now - previous <= 6;
    }

    public static UUID boundTo(ItemStack key) {
        CompoundTag tag = key.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
        return tag.hasUUID("target") ? tag.getUUID("target") : null;
    }

    private static ItemStack keyFor(LivingEntity target) {
        ItemStack key = new ItemStack(Restraints.KEY.get());
        CompoundTag tag = new CompoundTag();
        tag.putUUID("target", target.getUUID());
        key.set(DataComponents.CUSTOM_DATA, CustomData.of(tag));
        key.set(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("restraints.key_for", target.getName().getString()))));
        return key;
    }

    private static void apply(Player actor, LivingEntity target, ItemStack stack, int flag) {
        if (actor instanceof ServerPlayer) {
            stack.shrink(1);
            State.set(target, flag, true);
        }
    }

    private static void give(ServerPlayer p, Item item) {
        ItemHandlerHelper.giveItemToPlayer(p, new ItemStack(item));
    }

    private static void removeOne(ServerPlayer actor, LivingEntity target) {
        UUID holder = State.holder(target);
        if (actor.getUUID().equals(holder) || Leads.CHAINED.contains(target.getUUID()) || State.anchor(target) != null) {
            Leads.detach(target);
            give(actor, Items.LEAD);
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
    private static void uncuff(ServerPlayer actor, LivingEntity target) {
        int flags = State.flags(target);
        boolean leashed = Leads.detach(target);
        State.set(target, State.CUFFED | State.BAGGED | State.TAPED | State.SHACKLED, false);
        if (leashed) give(actor, Items.LEAD);
        if ((flags & State.BAGGED) != 0) give(actor, Restraints.BAG.get());
        if ((flags & State.SHACKLED) != 0) give(actor, Restraints.SHACKLES.get());
        give(actor, Restraints.HANDCUFFS.get());
    }

    /** A cuffed player may eat the food in hand. */
    public static boolean canSelfEat(Player p, ItemStack stack) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        return food != null && State.mayMine(p) && p.canEat(food.canAlwaysEat());
    }

    private static void feed(ServerPlayer actor, Player target, ItemStack stack) {
        FoodProperties food = stack.get(DataComponents.FOOD);
        if (food == null || !target.canEat(food.canAlwaysEat()) || actor.getCooldowns().isOnCooldown(stack.getItem())) return;
        actor.getCooldowns().addCooldown(stack.getItem(), 32);
        target.getFoodData().eat(food);
        for (FoodProperties.PossibleEffect effect : food.effects()) {
            if (target.getRandom().nextFloat() < effect.probability()) target.addEffect(effect.effect());
        }
        target.level().playSound(null, target.blockPosition(), target.getEatingSound(stack), SoundSource.PLAYERS, 1F, 1F);
        ItemStack remainder = food.usingConvertsTo().map(ItemStack::copy).orElse(ItemStack.EMPTY);
        stack.consume(1, actor);
        if (!remainder.isEmpty()) ItemHandlerHelper.giveItemToPlayer(actor, remainder);
    }

    static void startSelf(ServerPlayer p) {
        if (!State.has(p, State.CUFFED) || State.has(p, State.DOWNED)) return;
        ItemStack held = p.getMainHandItem();
        int mode = p.getUUID().equals(boundTo(held)) ? 1 : held.is(Restraints.LOCKPICK.get()) ? 2 : 0;
        if (mode == 0) return;
        CUFFING.put(p.getUUID(), new Cuffing(p.getUUID(), p.level().getGameTime(), mode));
        PacketDistributor.sendToPlayer(p, new Net.OpenCuff(p.getUUID(), mode));
    }

    private static void startCuff(ServerPlayer actor, LivingEntity target) {
        CUFFING.put(actor.getUUID(), new Cuffing(target.getUUID(), actor.level().getGameTime(), 0));
        PacketDistributor.sendToPlayer(actor, new Net.OpenCuff(target.getUUID(), 0));
    }

    private static void startLockpick(ServerPlayer actor, LivingEntity target) {
        CUFFING.put(actor.getUUID(), new Cuffing(target.getUUID(), actor.level().getGameTime(), 2));
        PacketDistributor.sendToPlayer(actor, new Net.OpenCuff(target.getUUID(), 2));
    }

    static void finishCuff(ServerPlayer actor, Net.CuffResult result) {
        Cuffing c = CUFFING.remove(actor.getUUID());
        if (c == null || !c.target().equals(result.target()) || result.outcome() == 0) return;
        long elapsed = actor.level().getGameTime() - c.start();
        if (elapsed < 10 || elapsed > 2400) return;
        ItemStack held = actor.getMainHandItem();
        boolean self = c.target().equals(actor.getUUID());
        if (c.mode() == 2) {
            LivingEntity t = self ? actor : actor.serverLevel().getEntity(c.target()) instanceof LivingEntity l ? l : null;
            if (t == null || !held.is(Restraints.LOCKPICK.get()) || !State.has(t, State.CUFFED)
                    || (self ? State.has(actor, State.DOWNED) : State.restrained(actor) || actor.distanceToSqr(t) > 25)) return;
            if (result.outcome() == 2) {
                held.shrink(1);
                actor.displayClientMessage(Component.translatable("restraints.lockpick_broke"), true);
            } else {
                uncuff(actor, t);
            }
            return;
        }
        if (result.outcome() != 1) return;
        if (c.mode() == 1) {
            if (State.has(actor, State.CUFFED) && !State.has(actor, State.DOWNED) && actor.getUUID().equals(boundTo(held))) {
                held.shrink(1);
                uncuff(actor, actor);
            }
            return;
        }
        if (!(actor.serverLevel().getEntity(c.target()) instanceof LivingEntity target) || State.restrained(actor)
                || !held.is(Restraints.HANDCUFFS.get()) || actor.distanceToSqr(target) > 16
                || !State.has(target, State.DOWNED) || State.has(target, State.CUFFED)) return;
        held.shrink(1);
        State.set(target, State.CUFFED, true);
        ItemHandlerHelper.giveItemToPlayer(actor, keyFor(target));
    }

    static void tickRevive(ServerPlayer actor) {
        Revive r = REVIVES.get(actor.getUUID());
        if (r == null) return;
        LivingEntity target = actor.serverLevel().getEntity(r.target) instanceof LivingEntity l ? l : null;
        // Holding the use button repeats the interaction every 4 ticks.
        if (target == null || actor.level().getGameTime() - r.lastClick > 6 || State.restrained(actor)
                || target.level() != actor.level() || actor.distanceToSqr(target) > 16
                || !actor.getMainHandItem().isEmpty() || !State.has(target, State.DOWNED)) {
            REVIVES.remove(actor.getUUID());
            return;
        }
        r.progress++;
        actor.displayClientMessage(Component.translatable("restraints.reviving", r.progress * 100 / REVIVE_TICKS), true);
        if (r.progress < REVIVE_TICKS) return;
        REVIVES.remove(actor.getUUID());
        target.setHealth(6); // three hearts
        State.set(target, State.DOWNED, false);
    }
}
