package com.example.restraints;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Leads held by a player, tied between two prisoners, or tied to a fence. */
public final class Leads {
    /** Followers whose holder is another prisoner. */
    static final Set<UUID> CHAINED = new HashSet<>();
    /** actor -> first prisoner picked for a chain */
    private static final Map<UUID, UUID> FIRST = new HashMap<>();

    static boolean attached(LivingEntity e) {
        return State.holder(e) != null || State.anchor(e) != null;
    }

    static boolean detach(LivingEntity e) {
        boolean had = attached(e);
        State.LEASH.remove(e.getUUID());
        CHAINED.remove(e.getUUID());
        e.removeData(Restraints.ANCHOR);
        if (had) State.refresh(e);
        return had;
    }

    static void drop(LivingEntity e) {
        if (detach(e)) e.spawnAtLocation(new ItemStack(Items.LEAD));
    }

    static void follow(LivingEntity follower, LivingEntity holder, boolean chain) {
        detach(follower);
        State.LEASH.put(follower.getUUID(), holder.getUUID());
        if (chain) CHAINED.add(follower.getUUID());
        State.refresh(follower);
    }

    /** Sneak-click one prisoner, then a second one: the second follows the first. */
    static void chain(ServerPlayer actor, LivingEntity target, ItemStack lead) {
        UUID id = FIRST.remove(actor.getUUID());
        Entity found = id == null ? null : actor.serverLevel().getEntity(id);
        if (!(found instanceof LivingEntity first) || !State.has(first, State.CUFFED)) {
            FIRST.put(actor.getUUID(), target.getUUID());
            actor.displayClientMessage(Component.translatable("restraints.chain_first"), true);
            return;
        }
        UUID up = first.getUUID();
        for (int i = 0; up != null && i < 64; i++) {
            if (up.equals(target.getUUID())) {
                actor.displayClientMessage(Component.translatable("restraints.chain_fail"), true);
                return;
            }
            up = State.LEASH.get(up);
        }
        if (first.distanceToSqr(target) > 64) {
            actor.displayClientMessage(Component.translatable("restraints.chain_fail"), true);
            return;
        }
        if (!attached(target)) lead.shrink(1);
        follow(target, first, true);
    }

    /** Ties everyone the actor leads to the fence, or with an empty hand takes them back. */
    static boolean fence(Player actor, BlockPos pos) {
        boolean client = actor.level().isClientSide;
        if (!actor.level().getBlockState(pos).is(BlockTags.FENCES)) return false;
        if ((client ? State.CLIENT_LEASH : State.LEASH).containsValue(actor.getUUID())) {
            if (!client) {
                ServerLevel level = (ServerLevel) actor.level();
                List<UUID> led = State.LEASH.entrySet().stream()
                        .filter(e -> e.getValue().equals(actor.getUUID())).map(Map.Entry::getKey).toList();
                for (UUID id : led) {
                    if (level.getEntity(id) instanceof LivingEntity v && v.distanceToSqr(Vec3.atCenterOf(pos)) <= 64) {
                        detach(v);
                        v.setData(Restraints.ANCHOR, pos.asLong());
                        State.refresh(v);
                    }
                }
            }
            return true;
        }
        if (!actor.getMainHandItem().isEmpty()) return false;
        if (client) return State.CLIENT_ANCHOR.containsValue(pos);
        List<LivingEntity> tied = actor.level().getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(12),
                e -> State.supports(e) && pos.equals(State.anchor(e)));
        tied.forEach(v -> follow(v, actor, false));
        return !tied.isEmpty();
    }

    static void tick(LivingEntity e) {
        BlockPos anchor = State.anchor(e);
        if (anchor != null) {
            if (!e.level().getBlockState(anchor).is(BlockTags.FENCES)) {
                drop(e);
                return;
            }
            if (e.tickCount % 20 == 0) State.refresh(e);
            pull(e, Vec3.atBottomCenterOf(anchor), 2.5);
            return;
        }
        UUID id = State.holder(e);
        if (id == null) return;
        boolean chain = CHAINED.contains(e.getUUID());
        if (!(((ServerLevel) e.level()).getEntity(id) instanceof LivingEntity h) || !h.isAlive() || h.isSpectator()
                || (chain ? !State.has(h, State.CUFFED) : State.restrained(h))) {
            drop(e);
            return;
        }
        // Keeps late-arriving viewers up to date.
        if (e.tickCount % 20 == 0) State.refresh(e);
        pull(e, h.position(), chain ? 2 : 3);
    }

    private static void pull(LivingEntity e, Vec3 to, double slack) {
        if (e.isPassenger() || e.isSleeping()) return;
        Vec3 d = to.subtract(e.position());
        double dist = d.length();
        if (dist > slack + 7) {
            e.teleportTo(to.x, to.y, to.z);
        } else if (dist > slack) {
            Vec3 force = d.normalize().scale(Math.min(0.4, (dist - slack) * 0.15 + 0.1));
            double y = e.getDeltaMovement().y;
            if (d.y > 0.5 && e.onGround()) y = 0.42;
            e.setDeltaMovement(force.x, y, force.z);
            e.hurtMarked = true;
        }
    }
}
