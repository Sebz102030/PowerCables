package com.power.powercables.compat.ae2;

import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnit;
import appeng.api.networking.IGrid;
import appeng.api.networking.energy.IEnergyService;
import appeng.api.parts.IPartCollisionHelper;
import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.api.util.AECableType;
import appeng.items.parts.PartModels;
import appeng.parts.AEBasePart;
import appeng.parts.PartModel;
import appeng.parts.p2p.P2PModels;
import com.power.powercables.Config;
import com.power.powercables.PowerCables;
import java.util.List;
import javax.annotation.Nullable;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/**
 * ME Energy Output Panel: a part on a fluix cable that takes AE power from the ME network (controller, energy cells)
 * and pushes it as FE into the block it faces, up to Config.energyPanelMaxFe() FE per tick (default 1,000).
 * 2 FE = 1 AE (AE2's own conversion rate).
 */
public final class EnergyOutputPart extends AEBasePart {
    private static final ResourceLocation BASE = ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "part/energy_panel");
    private static final IPartModel MODEL_OFF = new PartModel(BASE, P2PModels.MODEL_STATUS_OFF);
    private static final IPartModel MODEL_ON = new PartModel(BASE, P2PModels.MODEL_STATUS_ON);
    private static final IPartModel MODEL_HAS_CHANNEL = new PartModel(BASE, P2PModels.MODEL_STATUS_HAS_CHANNEL);

    public EnergyOutputPart(IPartItem<?> partItem) {
        super(partItem);
        getMainNode().setIdlePowerUsage(0.5);
    }

    @PartModels
    public static List<IPartModel> getModels() {
        return List.of(MODEL_OFF, MODEL_ON, MODEL_HAS_CHANNEL);
    }

    @Override
    public IPartModel getStaticModels() {
        if (isActive() && isPowered()) {
            return MODEL_HAS_CHANNEL;
        }
        return isPowered() ? MODEL_ON : MODEL_OFF;
    }

    @Override
    public void getBoxes(IPartCollisionHelper bch) {
        bch.addBox(5, 5, 12, 11, 11, 13);
        bch.addBox(3, 3, 13, 13, 13, 14);
        bch.addBox(2, 2, 14, 14, 14, 16);
    }

    @Override
    public float getCableConnectionLength(AECableType cable) {
        return 1;
    }

    // ------------------------------------------------------------------ ticking
    // The panel ticks itself from a server tick listener (Ae2Compat), every tick, instead of relying on AE2's
    // tick scheduler (which can put idle parts to sleep).

    private static final java.util.Set<EnergyOutputPart> LIVE =
            java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    /** FE moved during the last 20 ticks (for the right-click info). */
    private long movedThisSecond;
    private long movedLastSecond;

    static void tickAll(long gameTime) {
        if (LIVE.isEmpty()) {
            return;
        }
        for (EnergyOutputPart part : LIVE.toArray(new EnergyOutputPart[0])) {
            part.transfer();
            if (gameTime % 20 == 0) {
                part.movedLastSecond = part.movedThisSecond;
                part.movedThisSecond = 0;
            }
        }
    }

    static void clearLive() {
        LIVE.clear();
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        if (getLevel() != null && !getLevel().isClientSide()) {
            LIVE.add(this);
        }
    }

    @Override
    public void removeFromWorld() {
        LIVE.remove(this);
        super.removeFromWorld();
    }

    @Nullable
    private IEnergyStorage target() {
        Level level = getLevel();
        Direction side = getSide();
        if (level == null || side == null || getBlockEntity().isRemoved()) {
            return null;
        }
        BlockPos target = getBlockEntity().getBlockPos().relative(side);
        if (!level.isLoaded(target)) {
            return null;
        }
        IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, target, side.getOpposite());
        if (storage == null) {
            storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, target, null);
        }
        return storage;
    }

    /** Moves up to the per-tick limit of FE from the ME network's stored power into the faced block. */
    private void transfer() {
        IGrid grid = getMainNode().getGrid();
        IEnergyStorage storage = target();
        if (grid == null || storage == null || !storage.canReceive()) {
            return;
        }
        int wanted = storage.receiveEnergy(Config.energyPanelMaxFe(), true);
        if (wanted <= 0) {
            return;
        }
        IEnergyService energy = grid.getEnergyService();
        // AE stored in the network: controller buffer + energy cells
        double available = energy.extractAEPower(PowerUnit.FE.convertTo(PowerUnit.AE, wanted),
                Actionable.SIMULATE, PowerMultiplier.ONE);
        int fe = (int) Math.min(wanted, Math.floor(PowerUnit.AE.convertTo(PowerUnit.FE, available) + 1e-6));
        if (fe <= 0) {
            return;
        }
        int given = storage.receiveEnergy(fe, false);
        if (given > 0) {
            energy.extractAEPower(PowerUnit.FE.convertTo(PowerUnit.AE, given), Actionable.MODULATE, PowerMultiplier.ONE);
            movedThisSecond += given;
        }
    }

    /** Right-click with an empty hand: shows what the panel is doing. */
    @Override
    public boolean onUseWithoutItem(Player player, Vec3 pos) {
        if (isClientSide()) {
            return true;
        }
        IGrid grid = getMainNode().getGrid();
        IEnergyStorage storage = target();
        Component status;
        if (grid == null) {
            status = Component.translatable("message.powercables.energy_panel_no_network");
        } else if (storage == null) {
            status = Component.translatable("message.powercables.energy_panel_no_target");
        } else {
            IEnergyService energy = grid.getEnergyService();
            status = Component.translatable("message.powercables.energy_panel_info",
                    String.format(java.util.Locale.ROOT, "%,d", movedLastSecond / 20),
                    String.format(java.util.Locale.ROOT, "%,.0f", PowerUnit.AE.convertTo(PowerUnit.FE, energy.getStoredPower())),
                    Config.energyPanelMaxFe());
        }
        player.displayClientMessage(status, true);
        return true;
    }
}
