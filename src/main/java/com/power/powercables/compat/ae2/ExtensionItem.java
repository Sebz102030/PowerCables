package com.power.powercables.compat.ae2;

import com.power.powercables.conduit.BundleExtensions;
import com.power.powercables.conduit.BundlePlacer;
import com.power.powercables.conduit.IBundleExtensionFactory;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Places an AE2-module part (ME cable, interface, ...) into a conduit bundle. Contains no AE2 types. */
public class ExtensionItem extends Item {
    private final ResourceLocation extensionId;

    public ExtensionItem(ResourceLocation extensionId, Properties properties) {
        super(properties);
        this.extensionId = extensionId;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
        tooltip.add(Component.translatable("tooltip.powercables." + extensionId.getPath()).withStyle(ChatFormatting.GRAY));
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        IBundleExtensionFactory factory = BundleExtensions.get(extensionId);
        if (factory == null) {
            Player player = context.getPlayer();
            if (player != null && !context.getLevel().isClientSide) {
                player.displayClientMessage(Component.translatable("message.powercables.ae2_disabled"), true);
            }
            return InteractionResult.FAIL;
        }
        return BundlePlacer.use(context,
                (bundle, side) -> bundle.canAttach(factory, side),
                factory.canCreateNewBundle(),
                (bundle, side) -> {
                    if (!bundle.canAttach(factory, side)) {
                        return false;
                    }
                    bundle.attachExtension(factory.createFor(side));
                    return true;
                });
    }
}
