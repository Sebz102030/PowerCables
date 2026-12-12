package com.power.powercables.registry;

import com.power.powercables.Config;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.ItemLike;

/** Items contributed by optional modules. Empty unless the module registered itself. */
public final class CompatContent {
    private static final List<Supplier<? extends ItemLike>> TAB_ITEMS = new ArrayList<>();

    private CompatContent() {}

    public static void addTabItem(Supplier<? extends ItemLike> item) {
        TAB_ITEMS.add(item);
    }

    public static void fillTab(CreativeModeTab.Output output) {
        if (TAB_ITEMS.isEmpty() || !Config.ae2ModuleEnabled()) {
            return;
        }
        for (Supplier<? extends ItemLike> item : TAB_ITEMS) {
            output.accept(item.get());
        }
    }
}
