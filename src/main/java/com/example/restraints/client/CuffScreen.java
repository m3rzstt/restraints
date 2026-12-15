package com.example.restraints.client;

import com.example.restraints.Net;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

import java.util.UUID;

/** Three timed presses: left hand, right hand, turn the key. A miss starts over. */
public class CuffScreen extends Screen {
    private final UUID target;
    private final boolean self;
    private int stage, ticks;
    private float marker;
    private boolean sent;

    CuffScreen(UUID target, boolean self) {
        super(Component.translatable("restraints.minigame"));
        this.target = target;
        this.self = self;
    }

    @Override
    public void tick() {
        ticks++;
        float phase = (ticks * (0.035F + stage * 0.01F)) % 2F;
        marker = phase > 1 ? 2 - phase : phase;
    }

    boolean isSelf() {
        return self;
    }

    private void press() {
        if (marker >= 0.4F && marker <= 0.6F) {
            if (++stage == 3) {
                finish(true);
                super.onClose();
            }
        } else {
            stage = 0;
        }
    }

    private void finish(boolean success) {
        if (!sent) PacketDistributor.sendToServer(new Net.CuffResult(target, success ? 1 : 0));
        sent = true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE) {
            press();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (button == 0) press();
        return true;
    }

    @Override
    public void removed() {
        finish(false);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void renderBackground(GuiGraphics g, int mouseX, int mouseY, float partial) {}

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        int x = width / 2 - 100, y = height / 2 + 30;
        g.fill(x - 10, y - 30, x + 210, y + 24, 0xC0000000);
        g.drawCenteredString(font, Component.translatable((self ? "restraints.self" : "restraints.stage") + Math.min(stage, 2)), width / 2, y - 22, 0xFFFFFF);
        g.fill(x, y - 4, x + 200, y + 6, 0xFF555555);
        g.fill(x + 80, y - 4, x + 120, y + 6, 0xFF33AA33);
        int m = x + (int) (marker * 198);
        g.fill(m, y - 7, m + 2, y + 9, 0xFFFFFFFF);
        g.drawCenteredString(font, Component.translatable("restraints.hint"), width / 2, y + 12, 0xAAAAAA);
    }
}
