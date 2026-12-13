package com.power.powercables.client;

import com.power.powercables.menu.StorageLineMenu;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;

/** Lists the inventories of a storage line; each row has an On/Off button (used by storage buses). */
public class StorageLineScreen extends AbstractContainerScreen<StorageLineMenu> {
    private static final int ROW = 20;
    private static final int ROWS = 8;
    private final List<Button> toggles = new ArrayList<>();
    private int scroll;

    public StorageLineScreen(StorageLineMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 220;
        this.imageHeight = 24 + ROWS * ROW + 8;
    }

    @Override
    protected void init() {
        super.init();
        toggles.clear();
        for (int row = 0; row < ROWS; row++) {
            final int r = row;
            toggles.add(addRenderableWidget(Button.builder(Component.empty(), b -> {
                int index = scroll + r;
                Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, index);
            }).bounds(leftPos + imageWidth - 44, topPos + 20 + row * ROW, 36, 18).build()));
        }
        refresh();
    }

    private void refresh() {
        int count = menu.clientEntries().size();
        for (int row = 0; row < toggles.size(); row++) {
            int index = scroll + row;
            Button button = toggles.get(row);
            button.visible = index < count;
            if (button.visible) {
                button.setMessage(Component.translatable(menu.enabled(index) ? "gui.powercables.on" : "gui.powercables.off"));
            }
        }
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refresh();
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        int max = Math.max(0, menu.clientEntries().size() - ROWS);
        scroll = Math.max(0, Math.min(max, scroll - (int) Math.signum(scrollY)));
        refresh();
        return true;
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF2B2B2B);
        g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFFC6C6C6);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        g.drawString(font, title, 8, 6, 0x404040, false);
        List<StorageLineMenu.ClientEntry> entries = menu.clientEntries();
        if (entries.isEmpty()) {
            g.drawWordWrap(font, Component.translatable("gui.powercables.storage_line_empty"), 8, 24, imageWidth - 16, 0x404040);
            return;
        }
        for (int row = 0; row < ROWS && scroll + row < entries.size(); row++) {
            StorageLineMenu.ClientEntry entry = entries.get(scroll + row);
            int y = 20 + row * ROW;
            g.renderItem(entry.icon(), 8, y + 1);
            String name = font.plainSubstrByWidth(entry.name().getString(), imageWidth - 80);
            g.drawString(font, name, 28, y + 1, 0x202020, false);
            g.drawString(font, entry.pos().toShortString(), 28, y + 10, 0x606060, false);
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        renderTooltip(g, mouseX, mouseY);
    }
}
