package com.power.powercables.conduit;

import com.power.powercables.conduit.network.ConduitNetwork;
import com.power.powercables.conduit.network.FluidNetwork;
import com.power.powercables.conduit.network.ItemNetwork;
import com.power.powercables.conduit.network.PowerNetwork;
import com.power.powercables.conduit.network.RedstoneNetwork;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.energy.IEnergyStorage;

/** Category of conduit. A bundle holds at most ONE conduit per kind (any tier). */
public enum ConduitKind {
    POWER("power", SideMode.BOTH),
    /** Redstone sides use EXTRACT = input (read neighbour signal) and INSERT = output (emit signal). */
    REDSTONE("redstone", SideMode.EXTRACT),
    FLUID("fluid", SideMode.BOTH),
    ITEM("item", SideMode.BOTH);

    private final String id;
    private final SideMode defaultMode;

    ConduitKind(String id, SideMode defaultMode) {
        this.id = id;
        this.defaultMode = defaultMode;
    }

    public String id() {
        return id;
    }

    public SideMode defaultMode() {
        return defaultMode;
    }

    /** Position of this kind's core inside the bundle block (see ConduitBundleBlockEntity). */
    public int slot() {
        return ordinal();
    }

    /** Next mode when the wrench is used on a side that faces a non-conduit block. */
    public SideMode nextEndpointMode(SideMode current) {
        if (this == REDSTONE) {
            return switch (current) {
                case EXTRACT -> SideMode.INSERT;
                case INSERT -> SideMode.BOTH;
                case BOTH -> SideMode.DISCONNECTED;
                default -> SideMode.EXTRACT;
            };
        }
        return switch (current) {
            case BOTH -> SideMode.EXTRACT;
            case EXTRACT -> SideMode.INSERT;
            case INSERT -> SideMode.DISCONNECTED;
            case DISCONNECTED -> SideMode.BOTH;
        };
    }

    /** Whether the block at pos exposes something this kind can connect to on the given face. */
    public boolean canConnect(Level level, BlockPos pos, Direction face, SideMode mode) {
        switch (this) {
            case REDSTONE: {
                BlockState state = level.getBlockState(pos);
                if (state.isAir() || state.is(com.power.powercables.ModTags.REDSTONE_CONDUIT_IGNORE)) {
                    return false;
                }
                // INSERT / BOTH (output) may power any block; INPUT needs a signal source
                return mode.canInsert() || state.isSignalSource() || state.hasAnalogOutputSignal();
            }
            case FLUID:
                return level.getCapability(Capabilities.FluidHandler.BLOCK, pos, face) != null;
            case ITEM:
                return level.getCapability(Capabilities.ItemHandler.BLOCK, pos, face) != null;
            case POWER:
            default: {
                IEnergyStorage storage = level.getCapability(Capabilities.EnergyStorage.BLOCK, pos, face);
                return storage != null && (storage.canExtract() || storage.canReceive());
            }
        }
    }

    public ConduitNetwork createNetwork() {
        switch (this) {
            case REDSTONE:
                return new RedstoneNetwork(this);
            case FLUID:
                return new FluidNetwork(this);
            case ITEM:
                return new ItemNetwork(this);
            case POWER:
            default:
                return new PowerNetwork(this);
        }
    }
}
