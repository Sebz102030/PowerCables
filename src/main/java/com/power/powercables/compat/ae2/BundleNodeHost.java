package com.power.powercables.compat.ae2;

import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.util.AECableType;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.IBundleExtension;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;

/**
 * What AE2 sees when it looks at a conduit bundle: the ME cable on every side when the bundle has one,
 * otherwise a Quantum Tunnel panel on the side it is mounted on.
 */
final class BundleNodeHost implements IInWorldGridNodeHost {
    @Nullable
    private final MeCableExtension cable;
    @Nullable
    private final QuantumTunnelExtension tunnel;

    private BundleNodeHost(@Nullable MeCableExtension cable, @Nullable QuantumTunnelExtension tunnel) {
        this.cable = cable;
        this.tunnel = tunnel;
    }

    @Nullable
    static IInWorldGridNodeHost of(ConduitBundleBlockEntity bundle) {
        MeCableExtension cable = null;
        QuantumTunnelExtension tunnel = null;
        for (IBundleExtension extension : bundle.getExtensions()) {
            if (extension instanceof MeCableExtension me) {
                cable = me;
            } else if (extension instanceof QuantumTunnelExtension qt) {
                tunnel = qt;
            }
        }
        if (cable != null) {
            return cable;
        }
        return tunnel == null ? null : new BundleNodeHost(null, tunnel);
    }

    @Nullable
    @Override
    public IGridNode getGridNode(Direction dir) {
        if (cable != null) {
            return cable.getGridNode(dir);
        }
        return tunnel != null && tunnel.side() == dir ? tunnel.gridNode() : null;
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return cable != null ? cable.getCableConnectionType(dir) : AECableType.SMART;
    }
}
