package com.power.powercables.client;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.RedstoneControl;
import com.power.powercables.menu.BankMenu;
import com.power.powercables.storage.StorageBankBlockEntity;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;

/**
 * Power bank GUI (Artur's layout, 176 x 186).
 * Background: textures/gui/power_bank.png (256x256 sheet, GUI in the top left 176x186) if the file exists,
 * otherwise plain rectangles. Arrow icons: textures/gui/bank_output_arrow.png and bank_input_arrow.png (16x16).
 * Left: charge bar of the whole bank. Top row: Max Output field + output redstone button, charge slot.
 * Bottom row: Max Input field + input redstone button, drain slot.
 */
public class BankScreen extends AbstractContainerScreen<BankMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/gui/power_bank.png");
    private static final ResourceLocation OUTPUT_ARROW =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/gui/bank_output_arrow.png");
    private static final ResourceLocation INPUT_ARROW =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/gui/bank_input_arrow.png");

    private static final int BAR_X0 = 8;
    private static final int BAR_Y0 = 20;
    private static final int BAR_X1 = 28;
    private static final int BAR_Y1 = 88;
    private static final int BAR_COLOR_TOP = 0xFFC060FF;
    private static final int BAR_COLOR_BOTTOM = 0xFF6A1FA0;

    /** Max Input box / button = input (bottom row), Max Output box / button = output (top row). */
    private static final MachineControls.Layout LAYOUT = new MachineControls.Layout(
            73, 76, 68,     // Max Input box
            73, 45, 67,     // Max Output box
            146, 69,        // input redstone button
            146, 38,        // output redstone button
            false);

    private MachineControls controls;
    private boolean hasTexture;

    public BankScreen(BankMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 186;
        this.titleLabelX = 7;
        this.titleLabelY = 6;
        this.inventoryLabelX = 8;
        this.inventoryLabelY = 92;
    }

    @Override
    protected void init() {
        super.init();
        hasTexture = Minecraft.getInstance().getResourceManager().getResource(TEXTURE).isPresent();
        controls = new MachineControls(font, menu.pos(), "FE/t",
                () -> menu.value(BankMenu.VALUE_IN_LIMIT), () -> menu.value(BankMenu.VALUE_OUT_LIMIT),
                () -> menu.value(BankMenu.VALUE_MAX_IO),
                () -> menu.bank() == null ? RedstoneControl.IGNORED : menu.bank().inputControl(),
                () -> menu.bank() == null ? RedstoneControl.IGNORED : menu.bank().outputControl())
                .layout(LAYOUT);
        controls.init(leftPos, topPos, w -> addRenderableWidget((AbstractWidget) w),
                () -> press(BankMenu.BUTTON_INPUT_CONTROL), () -> press(BankMenu.BUTTON_OUTPUT_CONTROL));
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        return controls.keyPressed(key, scan, modifiers) || super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void removed() {
        controls.commit();
        super.removed();
    }

    private void press(int id) {
        Minecraft.getInstance().gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        controls.tick();
    }

    @Override
    protected void renderBg(GuiGraphics g, float partialTick, int mouseX, int mouseY) {
        if (hasTexture) {
            g.blit(TEXTURE, leftPos, topPos, 0, 0, imageWidth, imageHeight);
        } else {
            drawPlainBackground(g);
        }
        // charge bar of the whole bank (all connected blocks)
        int x0 = leftPos + BAR_X0;
        int y0 = topPos + BAR_Y0;
        int x1 = leftPos + BAR_X1;
        int y1 = topPos + BAR_Y1;
        g.fill(x0, y0, x1, y1, 0x80000000);
        int height = BAR_Y1 - BAR_Y0;
        long energy = menu.value(BankMenu.VALUE_ENERGY);
        long capacity = Math.max(1L, menu.value(BankMenu.VALUE_CAPACITY));
        int filled = (int) Math.min(height, energy * height / capacity);
        if (energy > 0 && filled == 0) {
            filled = 1;
        }
        if (filled > 0) {
            g.fillGradient(x0, y1 - filled, x1, y1, BAR_COLOR_TOP, BAR_COLOR_BOTTOM);
        }
        g.blit(OUTPUT_ARROW, leftPos + 31, topPos + 40, 0, 0, 16, 16, 16, 16);
        g.blit(INPUT_ARROW, leftPos + 31, topPos + 71, 0, 0, 16, 16, 16, 16);
    }

    /** Vanilla-like panel and slots, used until textures/gui/power_bank.png exists. */
    private void drawPlainBackground(GuiGraphics g) {
        int l = leftPos;
        int t = topPos;
        int r = leftPos + imageWidth;
        int b = topPos + imageHeight;
        g.fill(l, t, r, b, 0xFF000000);
        g.fill(l + 1, t + 1, r - 1, b - 1, 0xFFFFFFFF);
        g.fill(l + 3, t + 3, r - 1, b - 1, 0xFF555555);
        g.fill(l + 3, t + 3, r - 3, b - 3, 0xFFC6C6C6);
        for (Slot slot : menu.slots) {
            int x = leftPos + slot.x;
            int y = topPos + slot.y;
            g.fill(x - 1, y - 1, x + 17, y + 17, 0xFF373737);
            g.fill(x, y, x + 17, y + 17, 0xFFFFFFFF);
            g.fill(x, y, x + 16, y + 16, 0xFF8B8B8B);
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.renderLabels(g, mouseX, mouseY);
        long energy = menu.value(BankMenu.VALUE_ENERGY);
        long capacity = Math.max(1L, menu.value(BankMenu.VALUE_CAPACITY));
        g.drawString(font, Component.translatable("gui.powercables.bank_charge_level",
                (int) Math.min(100L, energy * 100L / capacity)), 32, 16, 0x404040, false);
        g.drawString(font, Component.translatable("gui.powercables.bank_stored",
                compact(energy), compact(menu.value(BankMenu.VALUE_CAPACITY))), 31, 26, 0x404040, false);
        g.drawString(font, Component.translatable("gui.powercables.bank_max_output"), 74, 36, 0x404040, false);
        g.drawString(font, Component.translatable("gui.powercables.bank_max_input"), 74, 66, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        controls.renderIcons(g);
        if (mouseX >= leftPos + BAR_X0 && mouseX < leftPos + BAR_X1 && mouseY >= topPos + BAR_Y0 && mouseY < topPos + BAR_Y1) {
            g.renderComponentTooltip(font, List.of(
                    Component.translatable("gui.powercables.energy_exact",
                            fmt(menu.value(BankMenu.VALUE_ENERGY)), fmt(menu.value(BankMenu.VALUE_CAPACITY))),
                    Component.translatable("gui.powercables.rate_in", compact(menu.value(BankMenu.VALUE_LAST_IN))),
                    Component.translatable("gui.powercables.rate_out", compact(menu.value(BankMenu.VALUE_LAST_OUT))),
                    Component.translatable("gui.powercables.max_io", compact(menu.value(BankMenu.VALUE_MAX_IO))),
                    Component.translatable("gui.powercables.blocks", menu.value(BankMenu.VALUE_BLOCKS))),
                    mouseX, mouseY);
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
