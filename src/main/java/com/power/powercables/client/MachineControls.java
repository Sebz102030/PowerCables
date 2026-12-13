package com.power.powercables.client;

import com.power.powercables.conduit.RedstoneControl;
import com.power.powercables.menu.MachineLimitPayload;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;

/**
 * Bottom part of the power bank / fluid tank GUI: "Max in" / "Max out" number fields and the two
 * redstone control icon buttons (input, output). Side modes and the level bar are set with the wrench.
 */
final class MachineControls {
    static final int FIELDS_Y = 90;
    static final int BUTTONS_Y = 106;

    /** Where the fields and buttons go (GUI-relative). labels = draw the default labels next to them. */
    record Layout(int inBoxX, int inBoxY, int inBoxW, int outBoxX, int outBoxY, int outBoxW,
                  int inButtonX, int inButtonY, int outButtonX, int outButtonY, boolean labels) {}

    /** Fluid tank layout: fields in one row, redstone buttons in the row below. */
    static final Layout DEFAULT = new Layout(44, FIELDS_Y, 40, 130, FIELDS_Y, 40, 8, BUTTONS_Y, 92, BUTTONS_Y, true);

    private Layout layout = DEFAULT;

    private final Font font;
    private final BlockPos pos;
    private final String unit;
    private final LongSupplier currentIn;
    private final LongSupplier currentOut;
    private final LongSupplier tierMax;
    private final Supplier<RedstoneControl> inControl;
    private final Supplier<RedstoneControl> outControl;
    private EditBox inBox;
    private EditBox outBox;
    private Button inButton;
    private Button outButton;
    private long sentIn = -1;
    private long sentOut = -1;

    MachineControls(Font font, BlockPos pos, String unit, LongSupplier currentIn, LongSupplier currentOut,
                    LongSupplier tierMax, Supplier<RedstoneControl> inControl, Supplier<RedstoneControl> outControl) {
        this.font = font;
        this.pos = pos;
        this.unit = unit;
        this.currentIn = currentIn;
        this.currentOut = currentOut;
        this.tierMax = tierMax;
        this.inControl = inControl;
        this.outControl = outControl;
    }

    MachineControls layout(Layout layout) {
        this.layout = layout;
        return this;
    }

    void init(int left, int top, Consumer<Object> add, Runnable pressIn, Runnable pressOut) {
        inBox = box(left + layout.inBoxX(), top + layout.inBoxY(), layout.inBoxW());
        outBox = box(left + layout.outBoxX(), top + layout.outBoxY(), layout.outBoxW());
        add.accept(inBox);
        add.accept(outBox);
        inButton = Button.builder(Component.empty(), b -> pressIn.run()).bounds(left + layout.inButtonX(), top + layout.inButtonY(), 20, 20).build();
        outButton = Button.builder(Component.empty(), b -> pressOut.run()).bounds(left + layout.outButtonX(), top + layout.outButtonY(), 20, 20).build();
        add.accept(inButton);
        add.accept(outButton);
        sentIn = -1;
        sentOut = -1;
        tick();
    }

    private EditBox box(int x, int y, int width) {
        EditBox box = new EditBox(font, x, y, width, 13, Component.empty()) {
            @Override
            public void setFocused(boolean focused) {
                boolean was = isFocused();
                super.setFocused(focused);
                if (was && !focused) {
                    commit();
                }
            }
        };
        box.setMaxLength(20);
        box.setFilter(text -> text.chars().allMatch(c -> Character.isDigit(c) || c == ','));
        box.setTooltip(Tooltip.create(Component.translatable("gui.powercables.limit_hint", unit)));
        return box;
    }

    /** Keeps the fields showing the real value while they are not being edited, and refreshes the buttons. */
    void tick() {
        if (inBox == null) {
            return;
        }
        if (!inBox.isFocused()) {
            inBox.setValue(withCommas(currentIn.getAsLong()));
        }
        if (!outBox.isFocused()) {
            outBox.setValue(withCommas(currentOut.getAsLong()));
        }
        inButton.setTooltip(Tooltip.create(Component.translatable("gui.powercables.input_control",
                Component.translatable(inControl.get().translationKey()))));
        outButton.setTooltip(Tooltip.create(Component.translatable("gui.powercables.output_control",
                Component.translatable(outControl.get().translationKey()))));
    }

    /** 1000000 -> "1,000,000" */
    static String withCommas(long value) {
        return String.format(java.util.Locale.ROOT, "%,d", value);
    }

    /** Commas are ignored, so "1,000,000" and "1000000" are the same. */
    private static long parse(String typed, long max) {
        String text = typed.replace(",", "");
        if (text.isEmpty()) {
            return Long.MAX_VALUE;
        }
        try {
            long value = Long.parseLong(text);
            return value >= max ? Long.MAX_VALUE : value;
        } catch (NumberFormatException e) {
            return Long.MAX_VALUE;
        }
    }

    /** Sends both fields to the server (only when something changed). */
    void commit() {
        if (inBox == null) {
            return;
        }
        long max = tierMax.getAsLong();
        long in = parse(inBox.getValue(), max);
        long out = parse(outBox.getValue(), max);
        boolean changedIn = in != (currentIn.getAsLong() >= max ? Long.MAX_VALUE : currentIn.getAsLong());
        boolean changedOut = out != (currentOut.getAsLong() >= max ? Long.MAX_VALUE : currentOut.getAsLong());
        if ((changedIn || changedOut) && (in != sentIn || out != sentOut)) {
            sentIn = in;
            sentOut = out;
            PacketDistributor.sendToServer(new MachineLimitPayload(pos, in, out));
        }
    }

    /** @return true when a field took the key (so "E" does not close the screen while typing). */
    boolean keyPressed(int key, int scan, int modifiers) {
        for (EditBox box : new EditBox[] {inBox, outBox}) {
            if (box != null && box.isFocused()) {
                if (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER) {
                    box.setFocused(false);
                    return true;
                }
                if (key == GLFW.GLFW_KEY_ESCAPE) {
                    return false;
                }
                box.keyPressed(key, scan, modifiers);
                return true;
            }
        }
        return false;
    }

    /** Labels (screen-relative coordinates, called from renderLabels). */
    void renderLabels(GuiGraphics g) {
        if (!layout.labels()) {
            return;
        }
        g.drawString(font, Component.translatable("gui.powercables.max_in"), 8, FIELDS_Y + 2, 0x404040, false);
        g.drawString(font, Component.translatable("gui.powercables.max_out"), 92, FIELDS_Y + 2, 0x404040, false);
        g.drawString(font, Component.translatable("gui.powercables.in_control_label"), 32, BUTTONS_Y + 6, 0x404040, false);
        g.drawString(font, Component.translatable("gui.powercables.out_control_label"), 116, BUTTONS_Y + 6, 0x404040, false);
    }

    /** Icons on top of the buttons (absolute coordinates, called after the widgets are drawn). */
    void renderIcons(GuiGraphics g) {
        if (inButton != null) {
            RedstoneIcons.draw(g, inButton, inControl.get());
            RedstoneIcons.draw(g, outButton, outControl.get());
        }
    }
}
