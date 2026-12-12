package com.power.powercables.event;

import com.power.powercables.ModTags;
import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitBundleBlock;
import com.power.powercables.storage.StorageBankBlock;
import net.minecraft.world.level.block.Block;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Vanilla skips the block's use method when the player sneaks while holding an item, so sneak + wrench
 * never reached our blocks (the wrench "did nothing"). This forces the block interaction for wrenches
 * used on Power Cables blocks, on both the client and the server.
 */
@EventBusSubscriber(modid = PowerCables.MOD_ID)
public final class WrenchEvents {
    private WrenchEvents() {}

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (!event.getItemStack().is(ModTags.WRENCHES)) {
            return;
        }
        Block block = event.getLevel().getBlockState(event.getPos()).getBlock();
        if (block instanceof ConduitBundleBlock || block instanceof StorageBankBlock
                || block instanceof com.power.powercables.tank.FluidTankBlock) {
            event.setUseBlock(TriState.TRUE);
        }
    }
}
