package com.power.powercables.client;

import com.power.powercables.conduit.RedstoneControl;
import com.power.powercables.menu.TankMenu;
import com.power.powercables.storage.IoMode;
import com.power.powercables.tank.FluidTankBlockEntity;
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
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;

/** Fluid tank GUI. Drawn with plain rectangles like the other Power Cables screens (no texture needed). */
public class TankScreen extends AbstractContainerScreen<TankMenu> {
    private static final int BAR_X = 8;
    private static final int BAR_Y = 18;
    private static final int BAR_W = 16;
    private static final int BAR_H = 66;
    private static final int INFO_X = 62;

    private final List<Button> faceButtons = new ArrayList<>();
    private Button inputButton;
    private Button outputButton;
    private Button barButton;

    public TankScreen(TankMenu menu, Inventory inventory, Component title) {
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
            final int id = TankMenu.BUTTON_CYCLE_FACE + i;
            Button button = addRenderableWidget(Button.builder(Component.empty(),
                    b -> press(id))
                    .bounds(leftPos + 8 + i * 27, topPos + 88, 26, 16).build());
            faceButtons.add(button);
        }
        inputButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(TankMenu.BUTTON_INPUT_CONTROL))
                .bounds(leftPos + 8, topPos + 107, 52, 16).build());
        outputButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(TankMenu.BUTTON_OUTPUT_CONTROL))
                .bounds(leftPos + 62, topPos + 107, 52, 16).build());
        barButton = addRenderableWidget(Button.builder(Component.empty(), b -> press(TankMenu.BUTTON_TOGGLE_BAR))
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
        FluidTankBlockEntity bank = menu.tank();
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
        // fluid bar of the whole tank (all connected blocks), drawn with the fluid's own texture and colour
        int x0 = leftPos + BAR_X;
        int y0 = topPos + BAR_Y;
        g.fill(x0 - 1, y0 - 1, x0 + BAR_W + 1, y0 + BAR_H + 1, 0xFF373737);
        g.fill(x0, y0, x0 + BAR_W, y0 + BAR_H, 0xFF1A1A1A);
        long amount = menu.value(TankMenu.VALUE_AMOUNT);
        long capacity = Math.max(1L, menu.value(TankMenu.VALUE_CAPACITY));
        int filled = (int) Math.min(BAR_H, amount * BAR_H / capacity);
        if (amount > 0 && filled == 0) {
            filled = 1;
        }
        FluidStack fluid = fluid();
        if (filled > 0 && !fluid.isEmpty()) {
            drawFluid(g, fluid, x0, y0 + BAR_H - filled, BAR_W, filled);
        }
        // arrows between the item slots and the bar
        g.drawString(font, "\u2190", leftPos + 25, topPos + 24, 0xFF404040, false);
        g.drawString(font, "\u2192", leftPos + 25, topPos + 60, 0xFF404040, false);
    }

    private FluidStack fluid() {
        FluidTankBlockEntity tank = menu.tank();
        return tank == null ? FluidStack.EMPTY : tank.displayFluid();
    }

    /** Tiles the fluid's still sprite (16x16 pieces) over the rectangle, tinted with the fluid colour. */
    private static void drawFluid(GuiGraphics g, FluidStack fluid, int x, int y, int w, int h) {
        IClientFluidTypeExtensions ext = IClientFluidTypeExtensions.of(fluid.getFluid());
        TextureAtlasSprite sprite = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS)
                .apply(ext.getStillTexture(fluid));
        int color = ext.getTintColor(fluid);
        float r = ((color >> 16) & 0xFF) / 255f;
        float gr = ((color >> 8) & 0xFF) / 255f;
        float b = (color & 0xFF) / 255f;
        for (int dy = 0; dy < h; dy += 16) {
            int ph = Math.min(16, h - dy);
            for (int dx = 0; dx < w; dx += 16) {
                int pw = Math.min(16, w - dx);
                // bottom-aligned pieces so the surface is the cut edge
                int py = y + h - dy - ph;
                g.blit(x + dx, py, 0, pw, ph, sprite, r, gr, b, 1f);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics g, int mouseX, int mouseY) {
        super.renderLabels(g, mouseX, mouseY);
        Component drain = Component.translatable("gui.powercables.tank_drain");
        Component fill = Component.translatable("gui.powercables.tank_fill");
        g.drawString(font, drain, 40 - font.width(drain) / 2, 38, 0x404040, false);
        g.drawString(font, fill, 40 - font.width(fill) / 2, 74, 0x404040, false);

        long amount = menu.value(TankMenu.VALUE_AMOUNT);
        long capacity = Math.max(1L, menu.value(TankMenu.VALUE_CAPACITY));
        FluidStack fluid = fluid();
        Component name = fluid.isEmpty() || amount <= 0 ? Component.translatable("gui.powercables.tank_empty")
                : fluid.getHoverName();
        int y = 18;
        for (Component line : List.of(
                name,
                Component.translatable("gui.powercables.tank_amount", compact(amount / 1000), compact(capacity / 1000)),
                Component.translatable("gui.powercables.percent", (int) Math.min(100L, amount * 100L / capacity)),
                Component.translatable("gui.powercables.tank_rate_in", compact(menu.value(TankMenu.VALUE_LAST_IN))),
                Component.translatable("gui.powercables.tank_rate_out", compact(menu.value(TankMenu.VALUE_LAST_OUT))),
                Component.translatable("gui.powercables.tank_max_io", compact(menu.value(TankMenu.VALUE_MAX_IO))))) {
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
            FluidStack fluid = fluid();
            List<Component> lines = List.of(
                    fluid.isEmpty() ? Component.translatable("gui.powercables.tank_empty") : fluid.getHoverName(),
                    Component.translatable("gui.powercables.tank_exact",
                            fmt(menu.value(TankMenu.VALUE_AMOUNT)), fmt(menu.value(TankMenu.VALUE_CAPACITY))),
                    Component.translatable("gui.powercables.blocks", menu.value(TankMenu.VALUE_BLOCKS)));
            g.renderComponentTooltip(font, lines, mouseX, mouseY);
        } else if (hoveredSlot != null && !hoveredSlot.hasItem() && hoveredSlot.index < 2) {
            g.renderTooltip(font, Component.translatable(hoveredSlot.index == FluidTankBlockEntity.SLOT_DRAIN
                    ? "gui.powercables.tank_drain_hint" : "gui.powercables.tank_fill_hint"), mouseX, mouseY);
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
