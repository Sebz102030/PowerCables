package com.power.powercables.conduit.network;

import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitInstance;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.conduit.SideMode;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;

/**
 * 15 colour channels (index 0..14 = the first 15 dye colours, white to red). Every INPUT side contributes the
 * neighbour's signal (0-15) to its channel; each channel carries the MAX of its inputs; every OUTPUT side
 * emits the value of its channel.
 */
public final class RedstoneNetwork extends ConduitNetwork {
    public static final int CHANNELS = 15;

    private record Side(ConduitBundleBlockEntity bundle, Direction side, int channel, boolean both) {}

    private final List<Side> inputs = new ArrayList<>();
    private final List<Side> outputs = new ArrayList<>();

    public RedstoneNetwork(ConduitKind kind) {
        super(kind);
    }

    @Override
    void rebuild(ServerLevel level) {
        inputs.clear();
        outputs.clear();
        for (ConduitBundleBlockEntity bundle : nodes.values()) {
            ConduitInstance conduit = bundle.getConduit(kind);
            if (conduit == null) {
                continue;
            }
            for (Direction dir : Direction.values()) {
                if (!conduit.hasEndpoint(dir)) {
                    continue;
                }
                SideMode mode = conduit.mode(dir);
                boolean both = mode == SideMode.BOTH;
                Side side = new Side(bundle, dir, conduit.channel(dir), both);
                if (mode.canExtract()) {
                    inputs.add(side);
                }
                if (mode.canInsert()) {
                    outputs.add(side);
                }
            }
        }
    }

    /**
     * In/Out (BOTH) sides: a side never gets back its own input, and its input only counts when it is stronger
     * than what the side itself emits (so a signal the conduit sent out does not come back in and latch).
     */
    @Override
    void tick(ServerLevel level) {
        if (inputs.isEmpty() && outputs.isEmpty()) {
            return;
        }
        int[] read = new int[inputs.size()];
        for (int i = 0; i < inputs.size(); i++) {
            Side input = inputs.get(i);
            BlockPos neighbour = input.bundle().getBlockPos().relative(input.side());
            if (!level.isLoaded(neighbour)) {
                continue;
            }
            int signal = level.getSignal(neighbour, input.side());
            if (input.both() && signal <= input.bundle().getRedstoneOutput(input.side())) {
                signal = 0;
            }
            read[i] = signal;
        }
        for (Side output : outputs) {
            int strength = 0;
            for (int i = 0; i < inputs.size(); i++) {
                Side input = inputs.get(i);
                if (input.channel() != output.channel()
                        || (input.bundle() == output.bundle() && input.side() == output.side())) {
                    continue;
                }
                strength = Math.max(strength, read[i]);
            }
            output.bundle().setRedstoneOutput(output.side(), strength);
        }
    }
}
