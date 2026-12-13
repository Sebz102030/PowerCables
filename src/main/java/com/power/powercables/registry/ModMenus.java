package com.power.powercables.registry;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.menu.BankMenu;
import com.power.powercables.menu.ConduitConfigMenu;
import com.power.powercables.menu.FilterMenu;
import com.power.powercables.menu.TankMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.inventory.MenuType;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, PowerCables.MOD_ID);

    public static final DeferredHolder<MenuType<?>, MenuType<FilterMenu>> FILTER = MENUS.register("filter",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> new FilterMenu(id, inventory, buf.readEnum(InteractionHand.class))));

    public static final DeferredHolder<MenuType<?>, MenuType<ConduitConfigMenu>> CONDUIT_CONFIG = MENUS.register("conduit_config",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> {
                BlockPos pos = buf.readBlockPos();
                ConduitKind kind = ConduitKind.values()[buf.readByte()];
                Direction side = Direction.values()[buf.readByte()];
                return new ConduitConfigMenu(id, inventory, pos, kind, side);
            }));

    public static final DeferredHolder<MenuType<?>, MenuType<BankMenu>> BANK = MENUS.register("storage_bank",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> new BankMenu(id, inventory, buf.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<TankMenu>> FLUID_TANK = MENUS.register("fluid_tank",
            () -> IMenuTypeExtension.create((id, inventory, buf) -> new TankMenu(id, inventory, buf.readBlockPos())));

    public static final DeferredHolder<MenuType<?>, MenuType<com.power.powercables.menu.StorageLineMenu>> STORAGE_LINE =
            MENUS.register("storage_line", () -> IMenuTypeExtension.create(com.power.powercables.menu.StorageLineMenu::new));

    public static final DeferredHolder<MenuType<?>, MenuType<com.power.powercables.menu.PriorityMenu>> PRIORITY =
            MENUS.register("priority", () -> IMenuTypeExtension.create(com.power.powercables.menu.PriorityMenu::new));

    private ModMenus() {}
}
