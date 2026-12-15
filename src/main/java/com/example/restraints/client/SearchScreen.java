package com.example.restraints.client;

import com.example.restraints.SearchMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;

public class SearchScreen extends AbstractContainerScreen<SearchMenu> {
    private static final ResourceLocation CHEST = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private Button seat, sleep;

    SearchScreen(SearchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        imageHeight = 203;
        inventoryLabelY = imageHeight - 94;
    }

    private Component label() {
        return Component.translatable(menu.target.isPassenger() ? "restraints.stand" : "restraints.sit");
    }

    @Override
    protected void init() {
        super.init();
        seat = addRenderableWidget(Button.builder(label(),
                        b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 0))
                .bounds(leftPos + 50, topPos + 3, 58, 13).build());
        if (menu.target instanceof Player) {
            sleep = addRenderableWidget(Button.builder(sleepLabel(),
                            b -> minecraft.gameMode.handleInventoryButtonClick(menu.containerId, 1))
                    .bounds(leftPos + 111, topPos + 3, 59, 13).build());
        }
    }

    private Component sleepLabel() {
        return Component.translatable(((Player) menu.target).isSleeping() ? "restraints.wake" : "restraints.sleep");
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.renderLabels(g, mouseX, mouseY);
        if (menu.target instanceof Villager) {
            g.drawString(font, Component.translatable("restraints.goods"), 8, 43, 0x404040, false);
        }
    }

    @Override
    protected void containerTick() {
        seat.setMessage(label());
        if (sleep != null) sleep.setMessage(sleepLabel());
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        super.render(g, mouseX, mouseY, partial);
        renderTooltip(g, mouseX, mouseY);
    }

    @Override
    protected void renderBg(GuiGraphics g, float partial, int mouseX, int mouseY) {
        g.blit(CHEST, leftPos, topPos, 0, 0, imageWidth, 107);
        g.blit(CHEST, leftPos, topPos + 107, 0, 126, imageWidth, 96);
    }
}
