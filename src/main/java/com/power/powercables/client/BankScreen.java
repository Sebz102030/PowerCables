package com.power.powercables.client;

import com.power.powercables.conduit.RedstoneControl;
import com.power.powercables.menu.BankMenu;
import com.power.powercables.storage.IoMode;
import com.power.powercables.storage.StorageBankBlockEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/** Storage bank GUI. Drawn with plain rectangles like the other Power Cables screens (no texture needed). */
public class BankScreen extends AbstractContainerScreen<BankMenu> {
    private static final int BAR_X = 8;
    private static final int BAR_Y = 18;
    private static final int BAR_W = 16;
    private static final int BAR_H = 66;
    private static final int INFO_X = 62;

    private final List<Button> faceButtons = new ArrayList<>();
    private Button inputButton;
    private Button outputButton;
    private Button barButton;

    public BankScreen(BankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 219;
        this.inventoryLabelY = 126;
    }

    @Override
    protected void init() {
        super.init();
        faceButtons.clear();
        Direction[] faces = Direction.values();
        for (int i = 0; i < faces.length; i++) {
            final int id = BankMenu.BUTTON_CYCLE_FACE + i;
            Button button = addRenderableWidget(Button.builder(Component.empty(),
                    b -> press(id))
                    .bounds(leftPos + 8 + i * 27, topPos + 88, 26, 16).build());
            faceButtons.add(button);
        }
        inputButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(BankMenu.BUTTON_INPUT_CONTROL))
                .bounds(leftPos + 8, topPos + 107, 52, 16).build());
        outputButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(BankMenu.BUTTON_OUTPUT_CONTROL))
                .bounds(leftPos + 62, topPos + 107, 52, 16).build());
        barButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(BankMenu.BUTTON_TOGGLE_BAR))
                .bounds(leftPos + 116, topPos + 107, 52, 16).build());
        refreshButtons();
    }

    private void press(int id) {
        Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refreshButtons();
    }

    private void refreshButtons() {
        refreshControlButtons();
        Direction[] faces = Direction.values();
        for (int i = 0; i < faceButtons.size(); i++) {
            Direction face = faces[i];
            Button button = faceButtons.get(i);
            IoMode mode = menu.mode(face);
            Component faceName = Component.translatable("direction.powercables." + face.getSerializedName());
            if (mode == null) {
                button.active = false;
                button.setMessage(Component.literal(faceLetter(face) + ":-"));
                button.setTooltip(Tooltip.create(Component.translatable("gui.powercables.face_internal", faceName)));
            } else {
                button.active = true;
                button.setMessage(Component.literal(faceLetter(face) + ":").append(Component.translatable(mode.shortKey())));
                button.setTooltip(Tooltip.create(Component.translatable("gui.powercables.face_mode", faceName,
                        Component.translatable(mode.translationKey()))));
            }
        }
    }

    private static Component controlShort(RedstoneControl control) {
        return Component.translatable("redstone_control.powercables.short." + control.name().toLowerCase(Locale.ROOT));
    }

    private void refreshControlButtons() {
        StorageBankBlockEntity bank = menu.bank();
        if (bank == null || inputButton == null) {
            return;
        }
        inputButton.setMessage(Component.translatable("gui.powercables.input_short", controlShort(bank.inputControl())));
        inputButton.setTooltip(Tooltip.create(Component.translatable("gui.powercables.input_control",
                Component.translatable(bank.inputControl().translationKey()))));
        outputButton.setMessage(Component.translatable("gui.powercables.output_short", controlShort(bank.outputControl())));
        outputButton.setTooltip(Tooltip.create(Component.translatable("gui.powercables.output_control",
                Component.translatable(bank.outputControl().translationKey()))));
        barButton.setMessage(Component.translatable("gui.powercables.bar_short",
                Component.translatable(bank.showBar() ? "gui.powercables.on" : "gui.powercables.off")));
        barButton.setTooltip(Tooltip.create(Component.translatable("gui.powercables.bar_hint")));
    }

    private static String faceLetter(Direction face) {
        return Component.translatable("direction.powercables.short." + face.getSerializedName()).getString();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        g.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF2B2B2B);
        g.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFFC6C6C6);
        for (Slot slot : menu.slots) {
            g.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF373737);
            g.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF8B8B8B);
        }
        // energy bar of the whole bank (all connected blocks)
        int x0 = leftPos + BAR_X;
        int y0 = topPos + BAR_Y;
        g.fill(x0 - 1, y0 - 1, x0 + BAR_W + 1, y0 + BAR_H + 1, 0xFF373737);
        g.fill(x0, y0, x0 + BAR_W, y0 + BAR_H, 0xFF1A1A1A);
        long energy = menu.value(BankMenu.VALUE_ENERGY);
        long capacity = Math.max(1L, menu.value(BankMenu.VALUE_CAPACITY));
        int filled = (int) Math.min(BAR_H, energy * BAR_H / capacity);
        if (energy > 0 && filled == 0) {
            filled = 1;
        }
        g.fillGradient(x0, y0 + BAR_H - filled, x0 + BAR_W, y0 + BAR_H, 0xFFFF4040, 0xFF801010);
        // arrows between the item slots and the bar
        g.drawString(font, "\u2190", leftPos + 25, topPos + 24, 0xFF404040, false);
        g.drawString(font, "\u2192", leftPos + 25, topPos + 60, 0xFF404040, false);
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.renderLabels(g, mouseX, mouseY);
        Component drain = Component.translatable("gui.powercables.drain");
        Component charge = Component.translatable("gui.powercables.charge");
        g.drawString(font, drain, 40 - font.width(drain) / 2, 38, 0x404040, false);
        g.drawString(font, charge, 40 - font.width(charge) / 2, 74, 0x404040, false);

        long energy = menu.value(BankMenu.VALUE_ENERGY);
        long capacity = Math.max(1L, menu.value(BankMenu.VALUE_CAPACITY));
        int y = 18;
        for (Component line : List.of(
                Component.literal(compact(energy) + " / " + compact(capacity) + " FE"),
                Component.translatable("gui.powercables.percent", (int) Math.min(100L, energy * 100L / capacity)),
                Component.translatable("gui.powercables.rate_in", compact(menu.value(BankMenu.VALUE_LAST_IN))),
                Component.translatable("gui.powercables.rate_out", compact(menu.value(BankMenu.VALUE_LAST_OUT))),
                Component.translatable("gui.powercables.max_io", compact(menu.value(BankMenu.VALUE_MAX_IO))),
                Component.translatable("gui.powercables.blocks", menu.value(BankMenu.VALUE_BLOCKS)))) {
            g.drawString(font, line, INFO_X, y, 0x202020, false);
            y += 11;
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        int x0 = leftPos + BAR_X;
        int y0 = topPos + BAR_Y;
        if (mouseX >= x0 && mouseX < x0 + BAR_W && mouseY >= y0 && mouseY < y0 + BAR_H) {
            g.renderTooltip(font, Component.translatable("gui.powercables.energy_exact",
                    fmt(menu.value(BankMenu.VALUE_ENERGY)), fmt(menu.value(BankMenu.VALUE_CAPACITY))), mouseX, mouseY);
        } else if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < 2) {
            g.renderTooltip(font, Component.translatable(hoveredSlot.index == StorageBankBlockEntity.SLOT_DISCHARGE
                    ? "gui.powercables.drain_hint" : "gui.powercables.charge_hint"), mouseX, mouseY);
        } else {
            renderTooltip(g, mouseX, mouseY);
        }
    }

    private static String fmt(long value) {
        return String.format(Locale.ROOT, "%,d", value);
    }

    /** 1234 -> 1.2k, 25000000 -> 25M */
    static String compact(long value) {
        String[] units = {"", "k", "M", "G", "T", "P"};
        double v = value;
        int unit = 0;
        while (Math.abs(v) >= 1000 && unit < units.length - 1) {
            v /= 1000;
            unit++;
        }
        if (unit == 0) {
            return Long.toString(value);
        }
        return (v >= 100 ? String.format(Locale.ROOT, "%.0f", v) : String.format(Locale.ROOT, "%.1f", v)) + units[unit];
    }
}
