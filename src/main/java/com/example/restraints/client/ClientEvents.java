package com.example.restraints.client;

import com.example.restraints.Restraints;
import com.example.restraints.State;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.player.Input;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.*;

@EventBusSubscriber(modid = Restraints.ID, value = Dist.CLIENT)
public final class ClientEvents {
    @SubscribeEvent
    static void click(InputEvent.InteractionKeyMappingTriggered e) {
        Player p = Minecraft.getInstance().player;
        if (p != null && State.restrained(p)) {
            e.setSwingHand(false);
            e.setCanceled(true);
        }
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
        if (State.restrained(mc.player)) {
            if (mc.screen instanceof AbstractContainerScreen) mc.player.closeContainer();
            if (mc.screen instanceof CuffScreen) mc.setScreen(null);
        }
        Trailing.tick(mc);
        if (State.has(mc.player, State.SHACKLED | State.DOWNED)) mc.player.setSprinting(false);
    }

    @SubscribeEvent
    static void movement(MovementInputUpdateEvent e) {
        if (!State.has(e.getEntity(), State.DOWNED)) return;
        Input in = e.getInput();
        in.jumping = false;
        in.shiftKeyDown = false;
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

    @SubscribeEvent
    static void prompt(RenderGuiEvent.Post e) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null && mc.screen == null && !State.restrained(mc.player)
                && mc.crosshairPickEntity instanceof Player t && State.has(t, State.DOWNED)) {
            GuiGraphics g = e.getGuiGraphics();
            g.drawCenteredString(mc.font, Component.translatable("restraints.revive"),
                    g.guiWidth() / 2, g.guiHeight() / 2 + 12, 0xFFFFFF);
        }
    }

    @SubscribeEvent
    static void leash(RenderLevelStageEvent e) {
        Minecraft mc = Minecraft.getInstance();
        if (e.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || mc.level == null) return;
        float pt = e.getPartialTick().getGameTimeDeltaPartialTick(false);
        Vec3 cam = e.getCamera().getPosition();
        PoseStack pose = e.getPoseStack();
        MultiBufferSource.BufferSource buffers = mc.renderBuffers().bufferSource();
        State.CLIENT_LEASH.forEach((victimId, holderId) -> {
            Player v = mc.level.getPlayerByUUID(victimId), h = mc.level.getPlayerByUUID(holderId);
            if (v == null || h == null) return;
            double height = State.has(v, State.DOWNED) ? 0.3 : 0.8;
            Vec3 a = v.getPosition(pt).add(0, height, 0).subtract(cam);
            Vec3 b = h.getPosition(pt).add(0, 0.9, 0).subtract(cam);
            Models.chain(pose, buffers, 15728880,
                    new Vector3f((float) a.x, (float) a.y, (float) a.z),
                    new Vector3f((float) b.x, (float) b.y, (float) b.z), Models.ROPE);
        });
        buffers.endBatch();
        Trailing.render(mc, pose, buffers, cam, pt);
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut e) {
        State.CLIENT_FLAGS.clear();
        State.CLIENT_LEASH.clear();
        Trailing.clear();
    }
}
