package com.power.powercables.client;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.RedstoneControl;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.resources.ResourceLocation;

/**
 * Redstone control icons (16x16, textures/gui/):
 * redstone_ignored.png (crossed torch), redstone_on_signal.png (lit torch),
 * redstone_on_no_signal.png (unlit torch), redstone_never.png (exclamation mark).
 */
public final class RedstoneIcons {
    private RedstoneIcons() {}

    public static ResourceLocation texture(RedstoneControl control) {
        return ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID,
                "textures/gui/redstone_" + control.name().toLowerCase(Locale.ROOT) + ".png");
    }

    /** Draws the icon centred on a (20x20 or bigger) button. */
    public static void draw(GuiGraphics g, Button button, RedstoneControl control) {
        int x = button.getX() + (button.getWidth() - 16) / 2;
        int y = button.getY() + (button.getHeight() - 16) / 2;
        g.blit(texture(control), x, y, 0, 0, 16, 16, 16, 16);
    }

    /** Colour swatch of a channel (DyeColor id 0..14) drawn inside a button. */
    public static void drawChannel(GuiGraphics g, Button button, int channel) {
        int color = 0xFF000000 | net.minecraft.world.item.DyeColor.byId(channel).getTextureDiffuseColor();
        g.fill(button.getX() + 4, button.getY() + 4, button.getX() + button.getWidth() - 4,
                button.getY() + button.getHeight() - 4, 0xFF000000);
        g.fill(button.getX() + 5, button.getY() + 5, button.getX() + button.getWidth() - 5,
                button.getY() + button.getHeight() - 5, color);
    }
}
