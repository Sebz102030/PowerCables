package com.power.powercables.client;

import com.power.powercables.filter.FilterTooltip;
import java.util.List;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.item.ItemStack;

/** Draws the items of a filter as a grid of slots (9 per row) inside its tooltip, framed green (whitelist) or red (blacklist). */
public class FilterTooltipRenderer implements ClientTooltipComponent {
    private static final int COLUMNS = 9;
    private static final int CELL = 18;

    private final List<ItemStack> items;
    private final boolean whitelist;

    public FilterTooltipRenderer(FilterTooltip tooltip) {
        this.items = tooltip.data().items();
        this.whitelist = tooltip.data().whitelist();
    }

    private int columns() {
        return Math.min(COLUMNS, Math.max(1, items.size()));
    }

    private int rows() {
        return (items.size() + COLUMNS - 1) / COLUMNS;
    }

    @Override
    public int getHeight() {
        return rows() * CELL + 4;
    }

    @Override
    public int getWidth(Font font) {
        return columns() * CELL + 2;
    }

    @Override
    public void renderImage(Font font, int x, int y, GuiGraphics graphics) {
        int frame = whitelist ? 0xFF3FA34D : 0xFFB03030;
        int width = columns() * CELL;
        int height = rows() * CELL;
        graphics.fill(x, y, x + width + 2, y + height + 2, frame);
        graphics.fill(x + 1, y + 1, x + width + 1, y + height + 1, 0xFF8B8B8B);
        for (int i = 0; i < items.size(); i++) {
            int cx = x + 1 + (i % COLUMNS) * CELL;
            int cy = y + 1 + (i / COLUMNS) * CELL;
            graphics.fill(cx, cy, cx + CELL, cy + 1, 0xFF373737);
            graphics.fill(cx, cy, cx + 1, cy + CELL, 0xFF373737);
            graphics.renderItem(items.get(i), cx + 1, cy + 1);
        }
    }
}
