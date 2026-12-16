package com.example.restraints.client;

import com.example.restraints.Net;
import com.mojang.math.Axis;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.UUID;

/**
 * Slide the pick along the bar to find the one spot where the lock turns, and hold to turn it.
 * Pushing at the wrong spot strains the pick until it snaps.
 */
public class LockpickScreen extends Screen {
    private static final int STAGES = 3, BREAK_TICKS = 22;

    private final UUID target;
    private final boolean self;
    private final RandomSource random = RandomSource.create();
    private float sweet, turn;
    private int stage, strain, mouseX;
    private boolean down, sent;

    LockpickScreen(UUID target, boolean self) {
        super(Component.translatable("restraints.lockpick_title"));
        this.target = target;
        this.self = self;
        newSweet();
    }

    boolean isSelf() {
        return self;
    }

    private void newSweet() {
        sweet = 0.12F + random.nextFloat() * 0.76F;
    }

    private int barX() {
        return width / 2 - 120;
    }

    private float pick() {
        return Mth.clamp((mouseX - barX()) / 240F, 0F, 1F);
    }

    @Override
    public void tick() {
        float distance = Math.abs(pick() - sweet);
        float limit = distance < 0.025F ? 1F : Mth.clamp(1F - distance / 0.2F, 0F, 0.92F);
        if (down) {
            if (turn > limit) {
                turn = Math.max(limit, turn - 0.06F);
                strain++;
            } else if (turn < limit) {
                turn = Math.min(limit, turn + 0.045F);
                strain = 0;
            } else if (limit < 1F) {
                strain++;
            }
        } else {
            turn = Math.max(0F, turn - 0.08F);
            strain = 0;
        }
        if (strain > BREAK_TICKS) {
            finish(2);
            onClose();
        } else if (turn >= 1F) {
            turn = 0F;
            strain = 0;
            if (++stage == STAGES) {
                finish(1);
                onClose();
            } else {
                newSweet();
            }
        }
    }

    private void finish(int outcome) {
        if (!sent) PacketDistributor.sendToServer(new Net.CuffResult(target, outcome));
        sent = true;
    }

    @Override
    public void removed() {
        finish(0);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            down = true;
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean keyReleased(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) down = false;
        return super.keyReleased(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0) down = true;
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        if (button == 0) down = false;
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {}

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        mouseX = mx;
        int cx = width / 2, cy = height / 2 - 30, r = 34, x = barX(), y = height / 2 + 32;
        g.fill(cx - 130, cy - r - 24, cx + 130, y + 36, 0xC0000000);
        g.drawCenteredString(font, Component.translatable("restraints.lockpick_title")
                .append(" " + (stage + 1) + "/" + STAGES), cx, cy - r - 16, 0xFFFFFF);
        // the lock body
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.sqrt(r * r - dy * dy);
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, 0xFF6E6E78);
        }
        for (int dy = -r + 6; dy <= r - 6; dy++) {
            int half = (int) Math.sqrt((r - 6) * (r - 6) - dy * dy);
            g.fill(cx - half, cy + dy, cx + half, cy + dy + 1, 0xFF2A2A30);
        }
        // the cylinder turns as the lock gives way
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().mulPose(Axis.ZP.rotationDegrees(turn * 90F));
        g.fill(-4, -20, 4, 20, 0xFFC8C8D0);
        g.fill(-2, -12, 2, 12, 0xFF101014);
        g.pose().popPose();
        // the bar and the pick
        float tension = Mth.clamp(strain / (float) BREAK_TICKS, 0F, 1F);
        int shake = strain > 0 ? (random.nextInt(3) - 1) : 0;
        g.fill(x, y, x + 240, y + 6, 0xFF555560);
        int px = x + (int) (pick() * 240) + shake;
        g.fill(px - 1, y - 9, px + 2, y + 15, tension > 0.5F ? 0xFFFF5555 : 0xFFEDEDF2);
        g.fill(x, y + 22, x + (int) (240 * tension), y + 25, 0xFFCC3333);
        g.drawCenteredString(font, Component.translatable("restraints.lockpick_hint"), cx, y + 28, 0xAAAAAA);
    }
}
