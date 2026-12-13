package com.power.powercables.client;

import com.power.powercables.PowerCables;
import com.power.powercables.registry.ModBlockEntities;
import com.power.powercables.registry.ModMenus;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterClientTooltipComponentFactoriesEvent;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.minecraft.client.gui.screens.Screen;
import com.power.powercables.filter.FilterTooltip;
import com.power.powercables.util.ClientKeys;

@EventBusSubscriber(modid = PowerCables.MOD_ID, bus = EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class ClientModEvents {
    private ClientModEvents() {}

    @SubscribeEvent
    public static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerBlockEntityRenderer(ModBlockEntities.CONDUIT_BUNDLE.get(), ConduitBundleRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.STORAGE_BANK.get(), StorageBankRenderer::new);
        event.registerBlockEntityRenderer(ModBlockEntities.FLUID_TANK.get(), FluidTankRenderer::new);
    }

    @SubscribeEvent
    public static void clientSetup(FMLClientSetupEvent event) {
        ClientKeys.shiftDown = Screen::hasShiftDown;
    }

    @SubscribeEvent
    public static void registerModels(ModelEvent.RegisterAdditional event) {
        ConduitModels.registerAdditional(event);
        BankModels.registerAdditional(event);
    }

    @SubscribeEvent
    public static void registerTooltips(RegisterClientTooltipComponentFactoriesEvent event) {
        event.register(FilterTooltip.class, FilterTooltipRenderer::new);
    }

    @SubscribeEvent
    public static void registerScreens(RegisterMenuScreensEvent event) {
        event.register(ModMenus.CONDUIT_CONFIG.get(), ConduitConfigScreen::new);
        event.register(ModMenus.FILTER.get(), FilterScreen::new);
        event.register(ModMenus.BANK.get(), BankScreen::new);
        event.register(ModMenus.FLUID_TANK.get(), TankScreen::new);
        event.register(ModMenus.STORAGE_LINE.get(), StorageLineScreen::new);
        event.register(ModMenus.PRIORITY.get(), PriorityScreen::new);
    }
}
