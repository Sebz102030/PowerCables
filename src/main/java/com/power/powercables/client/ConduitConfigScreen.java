package com.power.powercables.client;

import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitInstance;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.menu.ConduitConfigMenu;
import com.power.powercables.menu.ConduitConfigPayload;
import java.util.ArrayList;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;

/** Per-side config screen. Drawn with plain rectangles, so it needs no GUI texture. */
public class ConduitConfigScreen extends AbstractContainerScreen<ConduitConfigMenu> {
    private Button modeButton;
    private Button priorityMinus;
    private Button priorityPlus;
    private Button roundRobinButton;
    private Button controlButton;
    private final List<Button> channelButtons = new ArrayList<>();

    public ConduitConfigScreen(ConduitConfigMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title);
        this.imageWidth = 176;
        this.imageHeight = 200;
        this.inventoryLabelY = 106;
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

    @Override
    protected void init() {
        super.init();
        ConduitKind kind = menu.kind();

        modeButton = addRenderableWidget(Button.builder(Component.empty(),
                b -> send(ConduitBundleBlockEntity.ACTION_CYCLE_MODE, 0))
                .bounds(leftPos + 8, topPos + 18, 128, 20).build());

        if (kind == ConduitKind.REDSTONE) {
            for (int i = 0; i < 15; i++) {
                final int channel = i;
                Button button = addRenderableWidget(Button.builder(Component.empty(),
                        b -> send(ConduitBundleBlockEntity.ACTION_SET_CHANNEL, channel))
                        .bounds(leftPos + 8 + (i % 5) * 24, topPos + 44 + (i / 5) * 20, 22, 18)
                        .tooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable(
                                "color.minecraft." + DyeColor.byId(i).getName())))
                        .build());
                channelButtons.add(button);
            }
        }

        if (kind == ConduitKind.ITEM) {
            priorityMinus = addRenderableWidget(Button.builder(Component.literal("-"), b -> {
                ConduitInstance c = conduit();
                if (c != null) {
                    send(ConduitBundleBlockEntity.ACTION_SET_PRIORITY, c.priority(menu.side()) - 1);
                }
            }).bounds(leftPos + 8, topPos + 44, 20, 20).build());
            priorityPlus = addRenderableWidget(Button.builder(Component.literal("+"), b -> {
                ConduitInstance c = conduit();
                if (c != null) {
                    send(ConduitBundleBlockEntity.ACTION_SET_PRIORITY, c.priority(menu.side()) + 1);
                }
            }).bounds(leftPos + 116, topPos + 44, 20, 20).build());
            roundRobinButton = addRenderableWidget(Button.builder(Component.empty(),
                    b -> send(ConduitBundleBlockEntity.ACTION_TOGGLE_ROUND_ROBIN, 0))
                    .bounds(leftPos + 8, topPos + 68, 128, 20).build());
            controlButton = addRenderableWidget(Button.builder(Component.empty(),
                    b -> send(ConduitBundleBlockEntity.ACTION_CYCLE_REDSTONE_CONTROL, 0))
                    .bounds(leftPos + 8, topPos + 92, 128, 20).build());
        }
        refreshLabels();
    }

    @Override
    protected void containerTick() {
        super.containerTick();
        refreshLabels();
    }

    private void refreshLabels() {
        ConduitInstance c = conduit();
        if (c == null || modeButton == null) {
            return;
        }
        modeButton.setMessage(Component.translatable("gui.powercables.mode",
                Component.translatable(c.mode(menu.side()).translationKey())));
        if (roundRobinButton != null) {
            roundRobinButton.setMessage(Component.translatable("gui.powercables.round_robin",
                    Component.translatable(c.roundRobin(menu.side()) ? "gui.powercables.on" : "gui.powercables.off")));
            controlButton.setMessage(Component.translatable("gui.powercables.redstone_control",
                    Component.translatable(c.control(menu.side()).translationKey())));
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
        super.renderLabels(graphics, mouseX, mouseY);
        ConduitInstance c = conduit();
        if (menu.kind() == ConduitKind.ITEM) {
            graphics.drawString(font, Component.translatable("gui.powercables.filter"), 140 - font.width(Component.translatable("gui.powercables.filter")) + 36, 8, 0x404040, false);
            graphics.drawString(font, Component.translatable("gui.powercables.upgrades"), 140, 62, 0x404040, false);
            if (c != null) {
                graphics.drawCenteredString(font, Component.translatable("gui.powercables.priority", c.priority(menu.side())), 72, 50, 0x202020);
            }
        }
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
        super.render(graphics, mouseX, mouseY, partialTick);
        ConduitInstance c = conduit();
        if (menu.kind() == ConduitKind.REDSTONE && c != null) {
            int selected = c.channel(menu.side());
            for (int i = 0; i < channelButtons.size(); i++) {
                Button button = channelButtons.get(i);
                int x = button.getX();
                int y = button.getY();
                int color = 0xFF000000 | DyeColor.byId(i).getTextureDiffuseColor();
                graphics.fill(x + 3, y + 3, x + button.getWidth() - 3, y + button.getHeight() - 3, color);
                if (i == selected) {
                    graphics.renderOutline(x - 1, y - 1, button.getWidth() + 2, button.getHeight() + 2, 0xFFFFFFFF);
                }
            }
        }
        renderTooltip(graphics, mouseX, mouseY);
    }
}
