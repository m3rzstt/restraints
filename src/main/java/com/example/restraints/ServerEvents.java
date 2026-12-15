package com.example.restraints;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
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
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.Set;
import java.util.UUID;

@EventBusSubscriber(modid = Restraints.ID)
public final class ServerEvents {
    private static final ResourceLocation LOCK = ResourceLocation.fromNamespaceAndPath(Restraints.ID, "downed");
    private static final Set<String> SPEECH = Set.of("msg", "tell", "w", "me", "say", "teammsg", "tm");

    // ---- downed state ----
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void death(LivingDeathEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        if (!State.has(p, State.DOWNED) && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            e.setCanceled(true);
            p.setHealth(1);
            p.clearFire();
            State.set(p, State.DOWNED, true);
            return;
        }
        // Real death: give back the items that were on the player.
        if (State.has(p, State.CUFFED)) p.spawnAtLocation(new ItemStack(Restraints.HANDCUFFS.get()));
        if (State.has(p, State.BAGGED)) p.spawnAtLocation(new ItemStack(Restraints.BAG.get()));
        if (State.has(p, State.SHACKLED)) p.spawnAtLocation(new ItemStack(Restraints.SHACKLES.get()));
        if (State.LEASH.remove(p.getUUID()) != null) p.spawnAtLocation(new ItemStack(Items.LEAD));
        p.setData(Restraints.FLAGS, 0);
        State.refresh(p);
    }

    @SubscribeEvent
    static void damage(LivingIncomingDamageEvent e) {
        if (e.getEntity() instanceof ServerPlayer p && State.has(p, State.DOWNED)
                && !e.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) e.setCanceled(true);
    }

    @SubscribeEvent
    static void target(LivingChangeTargetEvent e) {
        if (e.getNewAboutToBeSetTarget() instanceof Player p && State.has(p, State.DOWNED)) e.setCanceled(true);
    }

    // ---- per tick ----
    @SubscribeEvent
    static void tick(PlayerTickEvent.Post e) {
        Player player = e.getEntity();
        boolean downed = State.has(player, State.DOWNED);
        if (downed) player.setForcedPose(Pose.SWIMMING);
        else if (player.getForcedPose() == Pose.SWIMMING) player.setForcedPose(null);
        if (!(player instanceof ServerPlayer p)) return;

        Interactions.trySelfRelease(p);
        lock(p.getAttribute(Attributes.JUMP_STRENGTH), downed);

        if (downed) p.setSprinting(false);
        if (State.has(p, State.SHACKLED)) {
            p.setSprinting(false);
            MobEffectInstance slow = p.getEffect(MobEffects.MOVEMENT_SLOWDOWN);
            if (slow == null || slow.getDuration() < 20) {
                p.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 40, 2, false, false, true));
            }
        }
        if (State.restrained(p)) {
            if (p.containerMenu != p.inventoryMenu) p.closeContainer();
            if (p.isFallFlying()) p.stopFallFlying();
        }
        Interactions.tickRevive(p);
        tickLeash(p);
    }

    private static void lock(AttributeInstance a, boolean on) {
        if (a == null) return;
        if (on) a.addOrUpdateTransientModifier(new AttributeModifier(LOCK, -1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        else a.removeModifier(LOCK);
    }

    private static void tickLeash(ServerPlayer p) {
        UUID id = State.holder(p);
        if (id == null) return;
        ServerPlayer h = p.server.getPlayerList().getPlayer(id);
        if (h == null || !h.isAlive() || h.isSpectator() || h.level() != p.level() || State.restrained(h)) {
            State.LEASH.remove(p.getUUID());
            p.spawnAtLocation(new ItemStack(Items.LEAD));
            State.refresh(p);
            return;
        }
        // Keeps late-arriving viewers up to date.
        if (p.tickCount % 20 == 0) State.refresh(p);
        Vec3 d = h.position().subtract(p.position());
        double dist = d.length();
        if (dist > 10) {
            p.teleportTo(h.getX(), h.getY(), h.getZ());
        } else if (dist > 3) {
            Vec3 pull = d.normalize().scale(Math.min(0.4, (dist - 3) * 0.15 + 0.1));
            double y = p.getDeltaMovement().y;
            if (d.y > 0.5 && p.onGround()) y = 0.42;
            p.setDeltaMovement(pull.x, y, pull.z);
            p.hurtMarked = true;
        }
    }

    // ---- interactions and restrictions ----
    @SubscribeEvent(priority = EventPriority.HIGH)
    static void entity(PlayerInteractEvent.EntityInteract e) {
        if (State.restrained(e.getEntity())) {
            e.setCancellationResult(InteractionResult.FAIL);
            e.setCanceled(true);
        } else if (e.getHand() == InteractionHand.MAIN_HAND && e.getTarget() instanceof Player t
                && Interactions.handle(e.getEntity(), t)) {
            e.setCancellationResult(InteractionResult.SUCCESS);
            e.setCanceled(true);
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
            e.setCancellationResult(InteractionResult.FAIL);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void useItem(PlayerInteractEvent.RightClickItem e) {
        if (State.restrained(e.getEntity())) {
            e.setCancellationResult(InteractionResult.FAIL);
            e.setCanceled(true);
        }
    }

    @SubscribeEvent
    static void hitBlock(PlayerInteractEvent.LeftClickBlock e) {
        if (State.restrained(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    static void attack(AttackEntityEvent e) {
        if (State.restrained(e.getEntity())) e.setCanceled(true);
    }

    @SubscribeEvent
    static void breakBlock(BlockEvent.BreakEvent e) {
        if (State.restrained(e.getPlayer())) e.setCanceled(true);
    }

    @SubscribeEvent
    static void startUse(LivingEntityUseItemEvent.Start e) {
        if (e.getEntity() instanceof Player p && State.restrained(p)) e.setCanceled(true);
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
    static void pickup(net.neoforged.neoforge.event.entity.player.ItemEntityPickupEvent.Pre e) {
        if (State.has(e.getPlayer(), State.DOWNED) && !State.has(e.getPlayer(), State.CUFFED)) e.setCanPickup(TriState.FALSE);
    }

    @SubscribeEvent
    static void mount(EntityMountEvent e) {
        if (e.isMounting() && e.getEntityMounting() instanceof Player p && State.restrained(p)) e.setCanceled(true);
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
        if (e.getEntity() instanceof ServerPlayer viewer && e.getTarget() instanceof ServerPlayer t) Net.syncTo(viewer, t);
    }

    @SubscribeEvent
    static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) State.refresh(p);
    }

    @SubscribeEvent
    static void respawn(PlayerEvent.PlayerRespawnEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) State.refresh(p);
    }

    @SubscribeEvent
    static void dimension(PlayerEvent.PlayerChangedDimensionEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) State.refresh(p);
    }

    @SubscribeEvent
    static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (!(e.getEntity() instanceof ServerPlayer p)) return;
        UUID holder = State.LEASH.remove(p.getUUID());
        if (holder != null) p.spawnAtLocation(new ItemStack(Items.LEAD));
        State.MUTED.remove(p.getUUID());
        Interactions.forget(p.getUUID());
    }

    @SubscribeEvent
    static void stopped(ServerStoppedEvent e) {
        State.LEASH.clear();
        State.MUTED.clear();
    }
}
