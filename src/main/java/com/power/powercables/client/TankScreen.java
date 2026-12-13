package com.power.powercables.client;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.RedstoneControl;
import com.power.powercables.menu.TankMenu;
import com.power.powercables.tank.FluidTankBlockEntity;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.neoforged.neoforge.client.extensions.common.IClientFluidTypeExtensions;
import net.neoforged.neoforge.fluids.FluidStack;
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
 * Fluid tank GUI, same layout as the power bank (176 x 186).
 * Background: textures/gui/fluid_tank.png (256x256 sheet, GUI in the top left 176x186) if the file exists,
 * otherwise plain rectangles. Arrow icons: textures/gui/tank_output_arrow.png and tank_input_arrow.png (16x16).
 * Left: level bar of the whole tank (fluid texture). Top row: Max Output field + output redstone button, fill slot
 * (fills a bucket / container from the tank). Bottom row: Max Input field + input redstone button, drain slot.
 */
public class TankScreen extends AbstractContainerScreen<TankMenu> {
    private static final ResourceLocation TEXTURE =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/gui/fluid_tank.png");
    private static final ResourceLocation OUTPUT_ARROW =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/gui/tank_output_arrow.png");
    private static final ResourceLocation INPUT_ARROW =
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "textures/gui/tank_input_arrow.png");

    private static final int BAR_X0 = 8;
    private static final int BAR_Y0 = 20;
    private static final int BAR_X1 = 28;
    private static final int BAR_Y1 = 88;

    /** Max Input box / button = input (bottom row), Max Output box / button = output (top row). */
    private static final MachineControls.Layout LAYOUT = new MachineControls.Layout(
            73, 76, 68,     // Max Input box
            73, 45, 67,     // Max Output box
            146, 69,        // input redstone button
            146, 38,        // output redstone button
            false);

    private MachineControls controls;
    private boolean hasTexture;

    public TankScreen(TankMenu menu, Inventory inventory, Component title) {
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
        controls = new MachineControls(font, menu.pos(), "mB/t",
                () -> menu.value(TankMenu.VALUE_IN_LIMIT), () -> menu.value(TankMenu.VALUE_OUT_LIMIT),
                () -> menu.value(TankMenu.VALUE_MAX_IO),
                () -> menu.tank() == null ? RedstoneControl.IGNORED : menu.tank().inputControl(),
                () -> menu.tank() == null ? RedstoneControl.IGNORED : menu.tank().outputControl())
                .layout(LAYOUT);
        controls.init(leftPos, topPos, w -> addRenderableWidget((AbstractWidget) w),
                () -> press(TankMenu.BUTTON_INPUT_CONTROL), () -> press(TankMenu.BUTTON_OUTPUT_CONTROL));
    }

    /** Container on the cursor + click on the bar: left = put 1 bucket into the tank, right = take 1 bucket out. */
    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if ((button == 0 || button == 1) && !menu.getCarried().isEmpty()
                && mouseX >= leftPos + BAR_X0 && mouseX < leftPos + BAR_X1
                && mouseY >= topPos + BAR_Y0 && mouseY < topPos + BAR_Y1) {
            press(button == 1 ? TankMenu.BUTTON_BAR_FILL_ITEM : TankMenu.BUTTON_BAR_EMPTY_ITEM);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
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
        long amount = menu.value(TankMenu.VALUE_AMOUNT);
        long capacity = Math.max(1L, menu.value(TankMenu.VALUE_CAPACITY));
        int filled = (int) Math.min(height, amount * height / capacity);
        if (amount > 0 && filled == 0) {
            filled = 1;
        }
        FluidStack fluid = fluid();
        if (filled > 0 && !fluid.isEmpty()) {
            drawFluid(g, fluid, x0, y1 - filled, BAR_X1 - BAR_X0, filled);
        }
        g.blit(OUTPUT_ARROW, leftPos + 31, topPos + 40, 0, 0, 16, 16, 16, 16);
        g.blit(INPUT_ARROW, leftPos + 31, topPos + 71, 0, 0, 16, 16, 16, 16);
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
                int py = y + h - dy - ph; // bottom-aligned pieces so the surface is the cut edge
                g.blit(x + dx, py, 0, pw, ph, sprite, r, gr, b, 1f);
            }
        }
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
        long amount = menu.value(TankMenu.VALUE_AMOUNT);
        long capacity = Math.max(1L, menu.value(TankMenu.VALUE_CAPACITY));
        FluidStack fluid = fluid();
        Component name = fluid.isEmpty() || amount <= 0 ? Component.translatable("gui.powercables.tank_empty")
                : fluid.getHoverName();
        g.drawString(font, Component.translatable("gui.powercables.tank_fill_level", name,
                (int) Math.min(100L, amount * 100L / capacity)), 32, 16, 0x404040, false);
        g.drawString(font, Component.translatable("gui.powercables.tank_stored",
                compact(amount / 1000), compact(capacity / 1000)), 31, 26, 0x404040, false);
        g.drawString(font, Component.translatable("gui.powercables.tank_max_output"), 74, 36, 0x404040, false);
        g.drawString(font, Component.translatable("gui.powercables.tank_max_input"), 74, 66, 0x404040, false);
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        super.render(g, mouseX, mouseY, partialTick);
        controls.renderIcons(g);
        if (mouseX >= leftPos + BAR_X0 && mouseX < leftPos + BAR_X1 && mouseY >= topPos + BAR_Y0 && mouseY < topPos + BAR_Y1) {
            FluidStack fluid = fluid();
            g.renderComponentTooltip(font, List.of(
                    fluid.isEmpty() ? Component.translatable("gui.powercables.tank_empty") : fluid.getHoverName(),
                    Component.translatable("gui.powercables.tank_exact",
                            fmt(menu.value(TankMenu.VALUE_AMOUNT)), fmt(menu.value(TankMenu.VALUE_CAPACITY))),
                    Component.translatable("gui.powercables.tank_rate_in", compact(menu.value(TankMenu.VALUE_LAST_IN))),
                    Component.translatable("gui.powercables.tank_rate_out", compact(menu.value(TankMenu.VALUE_LAST_OUT))),
                    Component.translatable("gui.powercables.tank_max_io", compact(menu.value(TankMenu.VALUE_MAX_IO))),
                    Component.translatable("gui.powercables.blocks", menu.value(TankMenu.VALUE_BLOCKS)),
                    Component.translatable("gui.powercables.tank_bar_hint")),
                    mouseX, mouseY);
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
