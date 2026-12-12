package com.power.powercables.compat.ae2;

import appeng.api.parts.PartModels;
import appeng.items.parts.PartItem;
import appeng.items.parts.PartModelsHelper;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;

/** Creates the AE2 part items. Only loaded when the item registry event runs with AE2 installed. */
final class Ae2Parts {
    private Ae2Parts() {}

    static Item energyPanel() {
        PartModels.registerModels(PartModelsHelper.createModels(EnergyOutputPart.class));
        return new PartItem<>(new Item.Properties(), EnergyOutputPart.class, EnergyOutputPart::new) {
            @Override
            public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                        TooltipFlag flag) {
                super.appendHoverText(stack, context, tooltip, flag);
                tooltip.add(Component.translatable("tooltip.powercables.energy_panel",
                        com.power.powercables.Config.energyPanelMaxFe()).withStyle(ChatFormatting.GRAY));
            }
        };
    }

    static Item quantumTunnel() {
        PartModels.registerModels(PartModelsHelper.createModels(QuantumConduitTunnelPart.class));
        return new PartItem<>(new Item.Properties(), QuantumConduitTunnelPart.class, QuantumConduitTunnelPart::new) {
            @Override
            public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
                                        TooltipFlag flag) {
                super.appendHoverText(stack, context, tooltip, flag);
                tooltip.add(Component.translatable("tooltip.powercables.quantum_tunnel").withStyle(ChatFormatting.GRAY));
                tooltip.add(Component.translatable("tooltip.powercables.quantum_tunnel_2").withStyle(ChatFormatting.GRAY));
            }
        };
    }
}
