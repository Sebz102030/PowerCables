package com.power.powercables.conduit;

import com.power.powercables.registry.ModDataComponents;
import java.util.List;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;

/** Places a conduit into an existing bundle, or creates a new bundle block for it. */
public class ConduitItem extends Item {
    private final ConduitType type;

    public ConduitItem(ConduitType type, Properties properties) {
        super(properties);
        this.type = type;
    }

    public ConduitType type() {
        return type;
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        List<Integer> savedModes = context.getItemInHand().get(ModDataComponents.SIDE_MODES.get());
        return BundlePlacer.use(context, (bundle, side) -> bundle.canAdd(type), true,
                (bundle, side) -> bundle.addConduit(type, savedModes));
    }
}
