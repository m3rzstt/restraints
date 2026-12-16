package com.example.restraints.client;

import com.example.restraints.Interactions;
import com.example.restraints.Net;
import com.example.restraints.Restraints;
import com.example.restraints.State;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;

import java.util.UUID;

@EventBusSubscriber(modid = Restraints.ID, value = Dist.CLIENT)
public final class ClientEvents {
    @SubscribeEvent
    static void click(InputEvent.InteractionKeyMappingTriggered e) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || !State.restrained(p)) return;
        if (State.mayMine(p)) {
            ItemStack held = p.getItemInHand(e.getHand());
            boolean tool = p.getUUID().equals(Interactions.boundTo(held)) || held.is(Restraints.LOCKPICK.get());
            if (e.isUseItem() && e.getHand() == InteractionHand.MAIN_HAND && tool) {
                PacketDistributor.sendToServer(new Net.SelfUncuff());
            } else if (e.isUseItem() && Interactions.canSelfEat(p, held)) {
                return; // eating is allowed
            } else if (e.isAttack() && State.mayDig(p) && mc.hitResult != null && mc.hitResult.getType() == HitResult.Type.BLOCK) {
                return; // digging with a pickaxe is allowed, nothing else
            }
        }
        e.setSwingHand(false);
        e.setCanceled(true);
    }

    @SubscribeEvent
    static void screen(ScreenEvent.Opening e) {
        Player p = Minecraft.getInstance().player;
        if (p != null && State.restrained(p) && e.getNewScreen() instanceof AbstractContainerScreen) e.setCanceled(true);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (State.restrained(mc.player) && mc.screen instanceof AbstractContainerScreen) mc.player.closeContainer();
        if (mc.screen instanceof LockpickScreen l) {
            boolean stop = l.isSelf()
                    ? !State.mayMine(mc.player)
                    : State.restrained(mc.player);
            if (stop) mc.setScreen(null);
        }
        if (mc.screen instanceof CuffScreen c) {
            boolean stop = c.isSelf()
                    ? !State.has(mc.player, State.CUFFED) || State.has(mc.player, State.DOWNED)
                    : State.restrained(mc.player);
            if (stop) mc.setScreen(null);
        }
        Trailing.tick(mc);
    }

    @SubscribeEvent
    static void movement(MovementInputUpdateEvent e) {
        Player p = e.getEntity();
        Input in = e.getInput();
        if (State.has(p, State.DOWNED)) {
            in.jumping = false;
            in.shiftKeyDown = false;
        }
        // A cuffed passenger cannot row or steer.
        if (p.isPassenger() && State.has(p, State.CUFFED)) {
            in.forwardImpulse = 0;
            in.leftImpulse = 0;
            in.up = in.down = in.left = in.right = in.jumping = false;
        }
    }

    /** F1 would skip the GUI pass and with it the blindfold. */
    @SubscribeEvent
    static void frame(RenderFrameEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && State.has(mc.player, State.BAGGED)) mc.options.hideGui = false;
    }

    @SubscribeEvent
    static void blind(RenderGuiEvent.Pre e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && State.has(mc.player, State.BAGGED)) {
            GuiGraphics g = e.getGuiGraphics();
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0xFF000000);
            e.setCanceled(true);
        }
    }

    /** Fear: the view trembles and the edges of the screen darken. */
    @SubscribeEvent
    static void fearShake(ViewportEvent.ComputeCameraAngles e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.hasEffect(Restraints.FEAR)) return;
        float t = mc.player.tickCount + (float) e.getPartialTick();
        e.setRoll(e.getRoll() + (float) Math.sin(t * 2.3F) * 2.5F);
        e.setPitch(e.getPitch() + (float) Math.sin(t * 3.1F) * 0.8F);
    }

    @SubscribeEvent
    static void fearTint(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || !mc.player.hasEffect(Restraints.FEAR)) return;
        GuiGraphics g = e.getGuiGraphics();
        int w = g.guiWidth(), h = g.guiHeight();
        g.fill(0, 0, w, h, 0x28200010);
        g.fillGradient(0, 0, w, h / 4, 0xA0200010, 0x00200010);
        g.fillGradient(0, h - h / 4, w, h, 0x00200010, 0xA0200010);
    }

    @SubscribeEvent
    static void prompt(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null && !State.restrained(mc.player)
                && mc.crosshairPickEntity instanceof LivingEntity t && State.has(t, State.DOWNED)) {
            GuiGraphics g = e.getGuiGraphics();
            String key = t instanceof Villager ? "restraints.revive_villager" : "restraints.revive";
            g.drawCenteredString(mc.font, Component.translatable(key), g.guiWidth() / 2, g.guiHeight() / 2 + 12, 0xFFFFFF);
        }
    }

    /** A knocked down villager lies on the ground. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void lie(RenderLivingEvent.Pre<?, ?> e) {
        if (!(e.getEntity() instanceof Villager v) || !State.has(v, State.DOWNED)) return;
        PoseStack pose = e.getPoseStack();
        pose.pushPose();
        pose.translate(0, 0.3, 0);
        pose.mulPose(Axis.YP.rotationDegrees(-v.yBodyRot));
        pose.mulPose(Axis.XP.rotationDegrees(-90));
        pose.mulPose(Axis.YP.rotationDegrees(v.yBodyRot));
    }

    @SubscribeEvent
    static void lieEnd(RenderLivingEvent.Post<?, ?> e) {
        if (e.getEntity() instanceof Villager v && State.has(v, State.DOWNED)) e.getPoseStack().popPose();
    }

    @SubscribeEvent
    static void world(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        if (!State.CLIENT_LEASH.isEmpty() || !State.CLIENT_ANCHOR.isEmpty()) {
            for (Entity entity : mc.level.entitiesForRendering()) {
                UUID holderId = State.CLIENT_LEASH.get(entity.getUUID());
                BlockPos anchor = State.CLIENT_ANCHOR.get(entity.getUUID());
                if ((holderId == null && anchor == null) || !(entity instanceof LivingEntity v)) continue;
                Vec3 from = v.getPosition(pt).add(0, State.has(v, State.DOWNED) ? 0.3 : 0.9, 0);
                Vec3 to = anchor != null ? Vec3.atCenterOf(anchor).add(0, 0.25, 0) : null;
                // The holder may be a player or another prisoner.
                for (Entity h : mc.level.entitiesForRendering()) {
                    if (to == null && h.getUUID().equals(holderId)) to = h.getPosition(pt).add(0, 0.9, 0);
                }
                if (to == null) continue;
                int light = LevelRenderer.getLightColor(mc.level, BlockPos.containing(from));
                rope(pose, buffers, from.subtract(cam), to.subtract(cam), light);
            }
        }
        Trailing.render(mc, pose, buffers, cam, pt);
    }

    /** A thick two-tone lead like the vanilla one, built from two crossed strips. */
    private static void rope(PoseStack pose, MultiBufferSource.BufferSource buffers, Vec3 from, Vec3 to, int light) {
        Vec3 d = to.subtract(from);
        double flat = Math.sqrt(d.x * d.x + d.z * d.z);
        double half = 0.045;
        Vec3 side = flat < 1.0E-4 ? new Vec3(half, 0, 0) : new Vec3(d.z / flat * half, 0, -d.x / flat * half);
        double sag = Math.max(0, 3 - d.length()) * 0.15;
        VertexConsumer vc = buffers.getBuffer(RenderType.leash());
        Matrix4f matrix = pose.last().pose();
        for (int strip = 0; strip < 2; strip++) {
            for (int j = 0; j <= 24; j++) {
                int i = strip == 0 ? j : 24 - j;
                float f = i / 24F;
                Vec3 p = from.add(d.scale(f)).add(0, -Math.sin(Math.PI * f) * sag, 0);
                float shade = i % 2 == strip ? 0.65F : 1F;
                double y1 = strip == 0 ? half * 2 : 0;
                double y2 = strip == 0 ? 0 : half * 2;
                vertex(vc, matrix, p.add(-side.x, y1, -side.z), shade, light);
                vertex(vc, matrix, p.add(side.x, y2, side.z), shade, light);
            }
        }
        buffers.endBatch(RenderType.leash());
    }

    private static void vertex(VertexConsumer vc, Matrix4f matrix, Vec3 p, float shade, int light) {
        vc.addVertex(matrix, (float) p.x, (float) p.y, (float) p.z)
                .setColor(0.55F * shade, 0.42F * shade, 0.28F * shade, 1F)
                .setLight(light);
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut e) {
        State.CLIENT_FLAGS.clear();
        State.CLIENT_LEASH.clear();
        State.CLIENT_ANCHOR.clear();
        Trailing.clear();
    }
}
