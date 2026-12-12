package com.power.powercables.client;

import com.power.powercables.menu.FilterMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Filter editor: click a ghost slot with an item on the cursor to set it, with an empty cursor to clear it. */
public class FilterScreen extends AbstractContainerScreen<FilterMenu> {
    private Button whitelistButton;
    private Button componentsButton;

    public FilterScreen(FilterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = menu.imageHeight();
        this.inventoryLabelY = imageHeight - 94;
    }

    private void press(int id) {
        Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void init() {
        super.init();
        whitelistButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(FilterMenu.BUTTON_TOGGLE_WHITELIST))
                .bounds(leftPos + 8, topPos + 16, 78, 20).build());
        componentsButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(FilterMenu.BUTTON_TOGGLE_COMPONENTS))
                .bounds(leftPos + 90, topPos + 16, 78, 20).build());
        refreshLabels();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refreshLabels();
    }

    private void refreshLabels() {
        if (whitelistButton == null) {
            return;
        }
        whitelistButton.setMessage(Component.translatable(menu.whitelist() ? "gui.powercables.whitelist" : "gui.powercables.blacklist"));
        componentsButton.setMessage(Component.translatable("gui.powercables.match_components",
                Component.translatable(menu.matchComponents() ? "gui.powercables.on" : "gui.powercables.off")));
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF2B2B2B);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFFC6C6C6);
        for (Slot slot : menu.slots) {
            graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF373737);
            graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF8B8B8B);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        renderTooltip(graphics, mouseX, mouseY);
    }
}
