package com.power.powercables.client;

import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitInstance;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.menu.ConduitConfigMenu;
import com.power.powercables.menu.ConduitConfigPayload;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Per-side config screen. Side modes (in / out / in-out) are set with the wrench only, not here.
 * Left: channel colour buttons (click = next colour, shift-click = previous), priority, round robin, redstone
 * control icon. Right (item conduits): filter and upgrade slots with their labels above them.
 */
public class ConduitConfigScreen extends AbstractContainerScreen<ConduitConfigMenu> {
    private static final int CHANNELS = 15;

    @Nullable private Button inChannelButton;
    @Nullable private Button outChannelButton;
    @Nullable private Button priorityMinus;
    @Nullable private Button priorityPlus;
    @Nullable private Button roundRobinButton;
    @Nullable private Button controlButton;

    public ConduitConfigScreen(ConduitConfigMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 210;
        this.inventoryLabelY = ConduitConfigMenu.INVENTORY_Y - 11;
    }

    private void send(int action, int value) {
        PacketDistributor.sendToServer(new ConduitConfigPayload(menu.pos(), menu.kind().ordinal(),
                menu.side().ordinal(), action, value));
    }

    @Nullable
    private ConduitInstance conduit() {
        ConduitBundleBlockEntity bundle = menu.bundle();
        return bundle == null ? null : bundle.getConduit(menu.kind());
    }

    private static int step(int channel, boolean backwards) {
        return Math.floorMod(channel + (backwards ? -1 : 1), CHANNELS);
    }

    @Override
    protected void init() {
        super.init();
        ConduitKind kind = menu.kind();
        int x = leftPos + 8;
        if (kind == ConduitKind.REDSTONE) {
            inChannelButton = addRenderableWidget(new CycleButton(leftPos + 60, topPos + 20, 20, 20, back -> {
                ConduitInstance c = conduit();
                if (c != null) {
                    send(ConduitBundleBlockEntity.ACTION_SET_CHANNEL, step(c.channel(menu.side()), back));
                }
            }));
        }
        if (kind == ConduitKind.ITEM) {
            inChannelButton = addRenderableWidget(new CycleButton(leftPos + 30, topPos + 20, 20, 20, back -> {
                ConduitInstance c = conduit();
                if (c != null) {
                    send(ConduitBundleBlockEntity.ACTION_SET_CHANNEL, step(c.channel(menu.side()), back));
                }
            }));
            outChannelButton = addRenderableWidget(new CycleButton(leftPos + 84, topPos + 20, 20, 20, back -> {
                ConduitInstance c = conduit();
                if (c != null) {
                    send(ConduitBundleBlockEntity.ACTION_SET_OUT_CHANNEL, step(c.outChannel(menu.side()), back));
                }
            }));
            priorityMinus = addRenderableWidget(Button.builder(Component.literal("-"), b -> {
                ConduitInstance c = conduit();
                if (c != null) {
                    send(ConduitBundleBlockEntity.ACTION_SET_PRIORITY, c.priority(menu.side()) - (Screen.hasShiftDown() ? 10 : 1));
                }
            }).bounds(x, topPos + 44, 20, 20).build());
            priorityPlus = addRenderableWidget(Button.builder(Component.literal("+"), b -> {
                ConduitInstance c = conduit();
                if (c != null) {
                    send(ConduitBundleBlockEntity.ACTION_SET_PRIORITY, c.priority(menu.side()) + (Screen.hasShiftDown() ? 10 : 1));
                }
            }).bounds(x + 92, topPos + 44, 20, 20).build());
            roundRobinButton = addRenderableWidget(Button.builder(Component.empty(),
                    b -> send(ConduitBundleBlockEntity.ACTION_TOGGLE_ROUND_ROBIN, 0))
                    .bounds(x, topPos + 68, 112, 20).build());
            controlButton = addRenderableWidget(Button.builder(Component.empty(),
                    b -> send(ConduitBundleBlockEntity.ACTION_CYCLE_REDSTONE_CONTROL, 0))
                    .bounds(x, topPos + 92, 20, 20).build());
        }
        refreshLabels();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refreshLabels();
    }

    private static Component colorName(int channel) {
        return Component.translatable("color.minecraft." + DyeColor.byId(channel).getName());
    }

    private void refreshLabels() {
        ConduitInstance c = conduit();
        if (c == null) {
            return;
        }
        if (inChannelButton != null) {
            String key = menu.kind() == ConduitKind.ITEM ? "gui.powercables.channel_in_hint" : "gui.powercables.channel_hint";
            inChannelButton.setTooltip(Tooltip.create(Component.translatable(key, colorName(c.channel(menu.side())))));
        }
        if (outChannelButton != null) {
            outChannelButton.setTooltip(Tooltip.create(Component.translatable("gui.powercables.channel_out_hint",
                    colorName(c.outChannel(menu.side())))));
        }
        if (roundRobinButton != null) {
            roundRobinButton.setMessage(Component.translatable("gui.powercables.round_robin",
                    Component.translatable(c.roundRobin(menu.side()) ? "gui.powercables.on" : "gui.powercables.off")));
        }
        if (controlButton != null) {
            controlButton.setTooltip(Tooltip.create(Component.translatable("gui.powercables.redstone_control",
                    Component.translatable(c.control(menu.side()).translationKey()))));
        }
    }

    @Override
    protected void renderBg(GuiGraphics graphics, float partialTick, int mouseX, int mouseY) {
        graphics.fill(leftPos, topPos, leftPos + imageWidth, topPos + imageHeight, 0xFF2B2B2B);
        graphics.fill(leftPos + 1, topPos + 1, leftPos + imageWidth - 1, topPos + imageHeight - 1, 0xFFC6C6C6);
        for (Slot slot : menu.slots) {
            if (slot.isActive()) {
                graphics.fill(leftPos + slot.x - 1, topPos + slot.y - 1, leftPos + slot.x + 17, topPos + slot.y + 17, 0xFF373737);
                graphics.fill(leftPos + slot.x, topPos + slot.y, leftPos + slot.x + 16, topPos + slot.y + 16, 0xFF8B8B8B);
            }
        }
    }

    @Override
    protected void renderLabels(GuiGraphics graphics, int mouseX, int mouseY) {
        // title may be long ("Item Conduit Tier 2 - West side"): keep it left of the slot column
        graphics.drawString(font, font.plainSubstrByWidth(title.getString(), imageWidth - 16), titleLabelX, titleLabelY, 0x404040, false);
        graphics.drawString(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, 0x404040, false);
        ConduitInstance c = conduit();
        int text = 0x404040;
        if (menu.kind() == ConduitKind.REDSTONE) {
            graphics.drawString(font, Component.translatable("gui.powercables.channel"), 8, 26, text, false);
        }
        if (menu.kind() == ConduitKind.ITEM) {
            graphics.drawString(font, Component.translatable("gui.powercables.in"), 8, 26, text, false);
            graphics.drawString(font, Component.translatable("gui.powercables.out"), 58, 26, text, false);
            Component filter = Component.translatable("gui.powercables.filter");
            Component upgrades = Component.translatable("gui.powercables.upgrades");
            int slotCentre = ConduitConfigMenu.SLOT_X + 8;
            graphics.drawString(font, filter, Math.min(imageWidth - 4 - font.width(filter), slotCentre - font.width(filter) / 2),
                    ConduitConfigMenu.FILTER_Y - 10, text, false);
            graphics.drawString(font, upgrades, Math.min(imageWidth - 4 - font.width(upgrades), slotCentre - font.width(upgrades) / 2),
                    ConduitConfigMenu.UPGRADE_Y - 10, text, false);
            if (c != null) {
                Component priority = Component.translatable("gui.powercables.priority", c.priority(menu.side()));
                graphics.drawString(font, priority, 64 - font.width(priority) / 2, 50, text, false);
                graphics.drawString(font, Component.translatable(c.control(menu.side()).translationKey()), 32, 98, text, false);
            }
        }
        if (menu.kind() == ConduitKind.FLUID) {
            Component filter = Component.translatable("gui.powercables.fluid_filter");
            int slotCentre = ConduitConfigMenu.SLOT_X + 8;
            graphics.drawString(font, filter, Math.min(imageWidth - 4 - font.width(filter), slotCentre - font.width(filter) / 2),
                    ConduitConfigMenu.FILTER_Y - 10, text, false);
            graphics.drawWordWrap(font, Component.translatable("gui.powercables.fluid_filter_hint"), 8, 22,
                    ConduitConfigMenu.SLOT_X - 16, text);
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        ConduitInstance c = conduit();
        if (c != null) {
            if (inChannelButton != null) {
                RedstoneIcons.drawChannel(graphics, inChannelButton, c.channel(menu.side()));
            }
            if (outChannelButton != null) {
                RedstoneIcons.drawChannel(graphics, outChannelButton, c.outChannel(menu.side()));
            }
            if (controlButton != null) {
                RedstoneIcons.draw(graphics, controlButton, c.control(menu.side()));
            }
        }
        renderTooltip(graphics, mouseX, mouseY);
    }
}
