package com.example.restraints.client;

import com.example.restraints.SearchMenu;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;

public class SearchScreen extends AbstractContainerScreen<SearchMenu> {
    private static final ResourceLocation CHEST = ResourceLocation.withDefaultNamespace("textures/gui/container/generic_54.png");
    private Button seat;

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
                .bounds(leftPos + 104, topPos + 3, 66, 13).build());
    }

    @Override
    protected void containerTick() {
        seat.setMessage(label());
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
