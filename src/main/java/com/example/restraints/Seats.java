package com.example.restraints;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.vehicle.Boat;
import net.minecraft.world.entity.vehicle.Minecart;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

/** Puts a cuffed player or villager on something within one block. */
public final class Seats {
    private static final TagKey<Block> TAG = TagKey.create(Registries.BLOCK,
            ResourceLocation.fromNamespaceAndPath(Restraints.ID, "seats"));
    private static final Pattern NAME = Pattern.compile("(^|_)(chair|seat|stool|sofa|couch|bench|armchair)(_|$)");
    /** Entities that may mount or dismount right now despite being cuffed. */
    static final Set<UUID> ALLOWED = new HashSet<>();

    static void toggle(ServerPlayer actor, LivingEntity target) {
        boolean already = ALLOWED.contains(target.getUUID());
        ALLOWED.add(target.getUUID());
        if (target.isPassenger()) target.stopRiding();
        else if (!sit(target)) actor.displayClientMessage(Component.translatable("restraints.no_seat"), true);
        if (!already) ALLOWED.remove(target.getUUID());
    }

    static void toggleSleep(ServerPlayer actor, ServerPlayer target) {
        if (target.isSleeping()) {
            target.stopSleepInBed(true, true);
            return;
        }
        BlockPos origin = target.blockPosition();
        for (BlockPos p : BlockPos.betweenClosed(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))) {
            BlockState state = target.level().getBlockState(p);
            if (!(state.getBlock() instanceof BedBlock)) continue;
            BlockPos head = state.getValue(BedBlock.PART) == BedPart.HEAD ? p.immutable()
                    : p.relative(state.getValue(BedBlock.FACING));
            BlockState top = target.level().getBlockState(head);
            if (!(top.getBlock() instanceof BedBlock) || top.getValue(BedBlock.OCCUPIED)) continue;
            if (target.isPassenger()) toggle(actor, target);
            target.startSleeping(head);
            return;
        }
        actor.displayClientMessage(Component.translatable("restraints.no_bed"), true);
    }

    private static boolean isVehicle(Entity e) {
        if (e instanceof Boat || e instanceof Minecart) return true;
        return !(e instanceof LivingEntity) && !(e instanceof Seat)
                && NAME.matcher(BuiltInRegistries.ENTITY_TYPE.getKey(e.getType()).getPath()).find();
    }

    private static boolean isSeat(BlockState state) {
        return state.is(BlockTags.BEDS) || state.is(TAG)
                || NAME.matcher(BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath()).find();
    }

    private static boolean sit(LivingEntity target) {
        ServerLevel level = (ServerLevel) target.level();
        AABB near = target.getBoundingBox().inflate(1, 0.5, 1);
        for (Entity vehicle : level.getEntities(target, near, Seats::isVehicle)) {
            if (target.startRiding(vehicle)) return true;
        }
        BlockPos origin = target.blockPosition();
        BlockPos pos = BlockPos.betweenClosedStream(origin.offset(-1, -1, -1), origin.offset(1, 1, 1))
                .map(BlockPos::immutable)
                .filter(p -> isSeat(level.getBlockState(p)) && level.getEntitiesOfClass(Seat.class, new AABB(p)).isEmpty())
                .min(Comparator.comparingDouble(p -> p.distSqr(origin)))
                .orElse(null);
        if (pos == null) return false;
        Seat seat = new Seat(Restraints.SEAT.get(), level);
        seat.setPos(pos.getX() + 0.5, pos.getY() + 0.45, pos.getZ() + 0.5);
        level.addFreshEntity(seat);
        return target.startRiding(seat, true);
    }
}
