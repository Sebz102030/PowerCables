package com.power.powercables.client;

import com.power.powercables.menu.PriorityMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Priority screen of the Storage Connect Interface: -10 / -1 / +1 / +10 and reset. */
public class PriorityScreen extends AbstractContainerScreen<PriorityMenu> {
    public PriorityScreen(PriorityMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 80;
    }

    private void press(int id) {
        Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void init() {
        super.init();
        String[] labels = {"-10", "-1", "+1", "+10"};
        int[] xs = {8, 40, 108, 140};
        for (int i = 0; i < labels.length; i++) {
            final int id = i;
            addRenderableWidget(Button.builder(Component.literal(labels[i]), b -> press(id))
                    .bounds(leftPos + xs[i], topPos + 24, 28, 20).build());
        }
        addRenderableWidget(Button.builder(Component.translatable("gui.powercables.reset"), b -> press(PriorityMenu.RESET))
                .bounds(leftPos + 58, topPos + 52, 60, 20).build());
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF2B2B2B);
        g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFFC6C6C6);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, 0x404040, false);
        String value = Integer.toString(menu.priority());
        g.drawString(font, value, 88 - font.width(value) / 2, 30, 0x202020, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
