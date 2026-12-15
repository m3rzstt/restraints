package com.example.restraints;

import com.example.restraints.client.ClientHooks;
import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.core.UUIDUtil;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.Optional;
import java.util.UUID;

public final class Net {
    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> type(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Restraints.ID, name));
    }

    public record Sync(UUID player, int flags, Optional<UUID> holder, Optional<BlockPos> anchor) implements CustomPacketPayload {
        public static final Type<Sync> TYPE = Net.type("sync");
        public static final StreamCodec<ByteBuf, Sync> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, Sync::player,
                ByteBufCodecs.VAR_INT, Sync::flags,
                ByteBufCodecs.optional(UUIDUtil.STREAM_CODEC), Sync::holder,
                ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Sync::anchor,
                Sync::new);
        @Override public Type<Sync> type() { return TYPE; }
    }

    public record OpenCuff(UUID target, int mode) implements CustomPacketPayload {
        public static final Type<OpenCuff> TYPE = Net.type("open_cuff");
        public static final StreamCodec<ByteBuf, OpenCuff> CODEC =
                StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, OpenCuff::target, ByteBufCodecs.VAR_INT, OpenCuff::mode, OpenCuff::new);
        @Override public Type<OpenCuff> type() { return TYPE; }
    }

    /** outcome: 0 cancelled, 1 success, 2 lockpick broke */
    public record CuffResult(UUID target, int outcome) implements CustomPacketPayload {
        public static final Type<CuffResult> TYPE = Net.type("cuff_result");
        public static final StreamCodec<ByteBuf, CuffResult> CODEC = StreamCodec.composite(
                UUIDUtil.STREAM_CODEC, CuffResult::target,
                ByteBufCodecs.VAR_INT, CuffResult::outcome,
                CuffResult::new);
        @Override public Type<CuffResult> type() { return TYPE; }
    }

    public record SelfUncuff() implements CustomPacketPayload {
        public static final Type<SelfUncuff> TYPE = Net.type("self_uncuff");
        public static final StreamCodec<ByteBuf, SelfUncuff> CODEC = StreamCodec.unit(new SelfUncuff());
        @Override public Type<SelfUncuff> type() { return TYPE; }
    }

    static void register(RegisterPayloadHandlersEvent e) {
        PayloadRegistrar r = e.registrar("1");
        r.playToClient(Sync.TYPE, Sync.CODEC, (p, ctx) -> ClientHooks.sync(p));
        r.playToClient(OpenCuff.TYPE, OpenCuff.CODEC, (p, ctx) -> ClientHooks.openCuff(p));
        r.playToServer(SelfUncuff.TYPE, SelfUncuff.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) Interactions.startSelf(sp);
        });
        r.playToServer(CuffResult.TYPE, CuffResult.CODEC, (p, ctx) -> {
            if (ctx.player() instanceof ServerPlayer sp) Interactions.finishCuff(sp, p);
        });
    }

    private static Sync packet(LivingEntity e) {
        return new Sync(e.getUUID(), State.flags(e), Optional.ofNullable(State.holder(e)),
                Optional.ofNullable(State.anchor(e)));
    }

    static void sync(LivingEntity e) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(e, packet(e));
    }

    static void syncTo(ServerPlayer viewer, LivingEntity target) {
        PacketDistributor.sendToPlayer(viewer, packet(target));
    }
}
