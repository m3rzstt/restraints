package com.example.restraints;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.CommandEvent;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.item.ItemTossEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.CanContinueSleepingEvent;
import net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

@EventBusSubscriber(modid = Restraints.ID)
public final class ServerEvents {
    private static final ResourceLocation LOCK = ResourceLocation.fromNamespaceAndPath(Restraints.ID, "downed");
    private static final Set<String> SPEECH = Set.of("msg", "tell", "w", "me", "say", "teammsg", "tm");

    // ---- downed state ----
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void death(LivingDeathEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || !State.supports(e)) return;
        if (!State.has(e, State.DOWNED) && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setCanceled(true);
            e.setHealth(1);
            e.clearFire();
            State.set(e, State.DOWNED, true);
            return;
        }
        // Real death: give back the items that were on the body.
        if (State.has(e, State.CUFFED)) e.spawnAtLocation(new ItemStack(Restraints.HANDCUFFS.get()));
        if (State.has(e, State.BAGGED)) e.spawnAtLocation(new ItemStack(Restraints.BAG.get()));
        if (State.has(e, State.SHACKLED)) e.spawnAtLocation(new ItemStack(Restraints.SHACKLES.get()));
        Leads.drop(e);
        e.setData(Restraints.FLAGS, 0);
        State.refresh(e);
    }

    /** A knocked down body takes no damage, except a plain hit from a free player, which finishes it. */
    @SubscribeEvent
    static void damage(LivingIncomingDamageEvent event) {
        LivingEntity e = event.getEntity();
        if (e.level().isClientSide || !State.supports(e) || !State.has(e, State.DOWNED)
                || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (event.getSource().getDirectEntity() instanceof Player attacker && !State.restrained(attacker)) {
            event.setAmount(Float.MAX_VALUE);
        } else {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void target(LivingChangeTargetEvent event) {
        LivingEntity t = event.getNewAboutToBeSetTarget();
        if (t != null && State.supports(t) && State.has(t, State.DOWNED)) event.setCanceled(true);
    }

    // ---- per tick ----
    @SubscribeEvent
    static void tick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        boolean downed = State.has(player, State.DOWNED);
        if (downed) player.setForcedPose(Pose.SWIMMING);
        else if (player.getForcedPose() == Pose.SWIMMING) player.setForcedPose(null);
        if (!(player instanceof ServerPlayer p)) return;

        body(p);
        if (State.restrained(p)) {
            if (p.containerMenu != p.inventoryMenu) p.closeContainer();
            if (p.isFallFlying()) p.stopFallFlying();
            if (!downed) keyToHand(p);
        }
        Interactions.tickRevive(p);
    }

    @SubscribeEvent
    static void villagerTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager v) || v.level().isClientSide) return;
        boolean downed = State.has(v, State.DOWNED);
        lock(v.getAttribute(Attributes.MOVEMENT_SPEED), downed);
        if (downed) v.getNavigation().stop();
        body(v);
    }

    private static void body(LivingEntity e) {
        lock(e.getAttribute(Attributes.JUMP_STRENGTH), State.has(e, State.DOWNED));
        if (State.has(e, State.SHACKLED)) {
            e.setSprinting(false);
            MobEffectInstance slow = e.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if (slow == null || slow.getDuration() < 20) {
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 3, false, false, true));
            }
        }
        Leads.tick(e);
        if (State.has(e, State.DOWNED)) countdown(e);
    }

    private static void countdown(LivingEntity e) {
        int left = e.getData(Restraints.TIMER) - 1;
        e.setData(Restraints.TIMER, left);
        if (left <= 0) {
            e.hurt(e.damageSources().genericKill(), Float.MAX_VALUE);
        } else if (left % 20 == 0 && e instanceof ServerPlayer p) {
            p.displayClientMessage(Component.translatable("restraints.timer", left / 20), true);
        }
    }

    private static boolean isTool(ServerPlayer p, ItemStack stack) {
        return p.getUUID().equals(Interactions.boundTo(stack)) || stack.is(Restraints.LOCKPICK.get());
    }

    /** A cuffed player cannot open the inventory, so their own key or a lockpick moves into the selected slot. */
    private static void keyToHand(ServerPlayer p) {
        Inventory inv = p.getInventory();
        for (int i = 0; i < 9; i++) {
            if (isTool(p, inv.getItem(i))) return;
        }
        for (int i = 9; i < 36; i++) {
            ItemStack stack = inv.getItem(i);
            if (isTool(p, stack)) {
                inv.setItem(i, inv.getItem(inv.selected));
                inv.setItem(inv.selected, stack);
                return;
            }
        }
    }

    private static void lock(AttributeInstance a, boolean on) {
        if (a == null) return;
        if (on) a.addOrUpdateTransientModifier(new AttributeModifier(LOCK, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else a.removeModifier(LOCK);
    }

    // ---- interactions and restrictions ----
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void entity(PlayerInteractEvent.EntityInteract e) {
        if (State.restrained(e.getEntity())) {
            e.setCancellationResult(InteractionResult.FAIL);
            e.setCanceled(true);
        } else if (e.getTarget() instanceof LivingEntity t && State.supports(t)) {
            if (e.getHand() == InteractionHand.MAIN_HAND && Interactions.handle(e.getEntity(), t)) {
                e.setCancellationResult(InteractionResult.SUCCESS);
                e.setCanceled(true);
            } else if (t instanceof Villager && State.flags(t) != 0) {
                e.setCancellationResult(InteractionResult.FAIL);
                e.setCanceled(true);
            }
        }
    }

    @SubscribeEvent
    static void entityAt(PlayerInteractEvent.EntityInteractSpecific e) {
        if (State.restrained(e.getEntity())) {
            e.setCancellationResult(InteractionResult.FAIL);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void useBlock(PlayerInteractEvent.RightClickBlock e) {
        if (State.restrained(e.getEntity())) {
            // PASS lets a cuffed player still eat the food in hand.
            e.setCancellationResult(Interactions.canSelfEat(e.getEntity(), e.getItemStack())
                    ? InteractionResult.PASS : InteractionResult.FAIL);
            e.setCanceled(true);
        } else if (e.getHand() == InteractionHand.MAIN_HAND && Leads.fence(e.getEntity(), e.getPos())) {
            e.setCancellationResult(InteractionResult.SUCCESS);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void useItem(PlayerInteractEvent.RightClickItem e) {
        if (State.restrained(e.getEntity()) && !Interactions.canSelfEat(e.getEntity(), e.getItemStack())) {
            e.setCancellationResult(InteractionResult.FAIL);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void hitBlock(PlayerInteractEvent.LeftClickBlock e) {
        if (State.restrained(e.getEntity()) && !State.mayMine(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    static void attack(AttackEntityEvent e) {
        Player actor = e.getEntity();
        if (State.restrained(actor)) {
            e.setCanceled(true);
        } else if (e.getTarget() instanceof LivingEntity t && State.supports(t) && State.has(t, State.CUFFED)
                && actor.getMainHandItem().is(Restraints.WHIP.get())) {
            e.setCanceled(true);
            if (actor instanceof ServerPlayer p) lash(p, t);
        }
    }

    /** The whip hurries a prisoner along: half a heart, Haste II and fear for three seconds. */
    private static void lash(ServerPlayer actor, LivingEntity victim) {
        ItemStack whip = actor.getMainHandItem();
        if (actor.getCooldowns().isOnCooldown(whip.getItem())) return;
        actor.getCooldowns().addCooldown(whip.getItem(), 10);
        // Never lethal and never a knockdown: at least half a heart is always left.
        if (!State.has(victim, State.DOWNED) && victim.getHealth() > 1F) {
            victim.hurt(actor.damageSources().playerAttack(actor), Math.min(1F, victim.getHealth() - 1F));
        }
        victim.addEffect(new MobEffectInstance(MobEffects.DIG_SPEED, 60, 1, false, true, true));
        victim.addEffect(new MobEffectInstance(Restraints.FEAR, 60, 0, false, false, true));
        ((ServerLevel) victim.level()).sendParticles(Restraints.FEAR_PARTICLE.get(), victim.getX(),
                victim.getY() + victim.getBbHeight() + 0.35, victim.getZ(), 1, 0, 0, 0, 0);
        victim.level().playSound(null, victim.blockPosition(), Restraints.WHIP_SOUND.get(), SoundSource.PLAYERS, 1F, 1F);
        whip.hurtAndBreak(1, actor, EquipmentSlot.MAINHAND);
    }

    @SubscribeEvent
    static void breakBlock(BlockEvent.BreakEvent e) {
        if (State.restrained(e.getPlayer()) && !State.mayMine(e.getPlayer())) e.setCanceled(true);
    }

    @SubscribeEvent
    static void startUse(LivingEntityUseItemEvent.Start e) {
        if (e.getEntity() instanceof Player p && State.restrained(p) && !Interactions.canSelfEat(p, e.getItem())) e.setCanceled(true);
    }

    @SubscribeEvent
    static void swap(LivingSwapItemsEvent.Hands e) {
        if (e.getEntity() instanceof Player p && State.restrained(p)) e.setCanceled(true);
    }

    @SubscribeEvent
    static void toss(ItemTossEvent e) {
        if (e.getPlayer() instanceof ServerPlayer p && State.restrained(p)) {
            e.setCanceled(true);
            p.getInventory().add(e.getEntity().getItem());
            p.inventoryMenu.sendAllDataToRemote();
        }
    }

    @SubscribeEvent
    static void pickup(ItemEntityPickupEvent.Pre e) {
        if (State.has(e.getPlayer(), State.DOWNED) && !State.has(e.getPlayer(), State.CUFFED)) e.setCanPickup(TriState.FALSE);
    }

    /** Server only: the client must always follow what the server decides. */
    @SubscribeEvent
    static void mount(EntityMountEvent e) {
        if (e.getLevel().isClientSide || !(e.getEntityMounting() instanceof LivingEntity l) || !State.supports(l)
                || Seats.ALLOWED.contains(l.getUUID())) return;
        if (e.isMounting()) {
            // tickCount lets a saved seat be restored when the entity loads.
            if (State.restrained(l) && l.tickCount > 5) e.setCanceled(true);
        } else if (State.has(l, State.CUFFED) && l.isAlive() && !l.isRemoved()
                && e.getEntityBeingMounted() != null && !e.getEntityBeingMounted().isRemoved()) {
            e.setCanceled(true);
        }
    }

    // ---- speech ----
    @SubscribeEvent
    static void chat(ServerChatEvent e) {
        if (State.has(e.getPlayer(), State.TAPED)) e.setCanceled(true);
    }

    @SubscribeEvent
    static void command(CommandEvent e) {
        var source = e.getParseResults().getContext().getSource();
        if (!(source.getEntity() instanceof ServerPlayer p)) return;
        String name = e.getParseResults().getReader().getString().replaceFirst("^/", "").split(" ")[0];
        name = name.replaceFirst("^minecraft:", "");
        if (State.has(p, State.TAPED) && SPEECH.contains(name)) e.setCanceled(true);
        if (State.restrained(p) && !p.hasPermissions(2)) e.setCanceled(true);
    }

    // ---- sync ----
    @SubscribeEvent
    static void tracking(PlayerEvent.StartTracking e) {
        if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof LivingEntity t && State.supports(t)) {
            Net.syncTo(viewer, t);
        }
    }

    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        Seats.ALLOWED.remove(p.getUUID());
        State.refresh(p);
        List<ResourceLocation> recipes = Stream.of("handcuffs", "lockpick", "tape", "bag", "shackles", "whip")
                .map(n -> ResourceLocation.fromNamespaceAndPath(Restraints.ID, n)).toList();
        p.awardRecipesByKey(recipes);
    }

    @SubscribeEvent
    static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) State.refresh(p);
    }

    @SubscribeEvent
    static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) {
            p.removeData(Restraints.ANCHOR);
            State.refresh(p);
        }
    }

    @SubscribeEvent
    static void keepSleeping(CanContinueSleepingEvent e) {
        if (e.getEntity() instanceof Player p && State.has(p, State.CUFFED)
                && p.getSleepingPos().map(pos -> p.level().getBlockState(pos).getBlock() instanceof BedBlock).orElse(false)) {
            e.setContinueSleeping(true);
        }
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        // Lets vanilla detach and save the seat together with the player.
        Seats.ALLOWED.add(p.getUUID());
        // A fence tie is saved with the player; a lead in someone's hand is not.
        if (State.holder(p) != null) Leads.drop(p);
        State.MUTED.remove(p.getUUID());
        Interactions.forget(p.getUUID());
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent e) {
        State.LEASH.clear();
        Leads.CHAINED.clear();
        State.MUTED.clear();
        Seats.ALLOWED.clear();
    }
}
