package com.power.powercables.compat.ae2;

import appeng.api.networking.IGridNodeListener;
import appeng.api.parts.IPart;
import appeng.api.parts.IPartHost;
import appeng.api.parts.IPartItem;
import appeng.api.parts.IPartModel;
import appeng.items.parts.PartModels;
import appeng.parts.p2p.P2PModels;
import appeng.parts.p2p.P2PTunnelPart;
import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.conduit.network.ConduitLinks;
import com.power.powercables.conduit.network.ConduitNetworkManager;
import java.util.List;
import java.util.function.Consumer;
import javax.annotation.Nullable;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;

/**
 * Quantum Conduit Tunnel: an AE2 P2P tunnel part placed on a fluix (ME) cable, facing a conduit bundle.
 * Link it like any AE2 P2P tunnel (memory card: shift-click the input, click the outputs).
 * While the input and an output are both active (powered and with a channel), the conduits that the two faced
 * bundles both have (power, fluid, item, redstone) become one network, as if the bundles were next to each other.
 */
public final class QuantumConduitTunnelPart extends P2PTunnelPart<QuantumConduitTunnelPart> {
    private static final P2PModels MODELS = new P2PModels(
            ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "part/quantum_tunnel"));

    private static boolean providerRegistered;

    public QuantumConduitTunnelPart(IPartItem<?> partItem) {
        super(partItem);
    }

    @PartModels
    public static List<IPartModel> getModels() {
        return MODELS.getModels();
    }

    @Override
    public IPartModel getStaticModels() {
        return MODELS.getModel(isPowered(), isActive());
    }

    @Override
    protected float getPowerDrainPerTick() {
        return 2.0f;
    }

    /** Lets the conduit network manager see the links made by these parts. Call once at setup. */
    static synchronized void registerLinkProvider() {
        if (!providerRegistered) {
            providerRegistered = true;
            ConduitLinks.register(QuantumConduitTunnelPart::collectLinks);
            ConduitLinks.registerFace(QuantumConduitTunnelPart::facesBundle);
        }
    }

    // ------------------------------------------------------------------ links

    /** Called for a conduit bundle at pos: finds tunnel parts on the cable buses around it that face it. */
    private static void collectLinks(ServerLevel level, BlockPos pos, ConduitKind kind, Consumer<BlockPos> out) {
        for (Direction dir : Direction.values()) {
            BlockPos next = pos.relative(dir);
            if (!level.isLoaded(next)) {
                continue;
            }
            BlockEntity be = level.getBlockEntity(next);
            if (!(be instanceof IPartHost host)) {
                continue;
            }
            IPart part = host.getPart(dir.getOpposite());
            if (!(part instanceof QuantumConduitTunnelPart tunnel) || !tunnel.linkReady(level)) {
                continue;
            }
            for (QuantumConduitTunnelPart partner : tunnel.partners()) {
                if (partner != tunnel && partner.linkReady(level)) {
                    out.accept(partner.facedPos());
                }
            }
        }
    }

    /** Whether a tunnel part (on the cable bus next to the bundle) faces the bundle side dir. */
    private static boolean facesBundle(net.minecraft.world.level.Level level, BlockPos bundlePos, Direction dir) {
        BlockPos next = bundlePos.relative(dir);
        if (!level.isLoaded(next) || !(level.getBlockEntity(next) instanceof IPartHost host)) {
            return false;
        }
        return host.getPart(dir.getOpposite()) instanceof QuantumConduitTunnelPart tunnel && !tunnel.leaving;
    }

    /** Set while the part is being removed, so the bundle drops its arm right away. */
    private boolean leaving;

    /** Lets the faced bundle re-check its sides (arm towards this part on / off). */
    private void updateFacedBundle() {
        if (getLevel() != null && !getLevel().isClientSide() && getSide() != null
                && getLevel().isLoaded(facedPos())
                && getLevel().getBlockEntity(facedPos()) instanceof ConduitBundleBlockEntity bundle) {
            bundle.updateConnections();
        }
    }

    private BlockPos facedPos() {
        return getBlockEntity().getBlockPos().relative(getSide());
    }

    /** The tunnel only carries conduits while it is powered and has a channel, like every other P2P tunnel. */
    private boolean linkReady(ServerLevel level) {
        return getLevel() == level && getSide() != null && !getBlockEntity().isRemoved() && isActive()
                && getFrequency() != 0;
    }

    private List<QuantumConduitTunnelPart> partners() {
        if (isOutput()) {
            QuantumConduitTunnelPart input = getInput();
            return input == null ? List.of() : List.of(input);
        }
        return getOutputs();
    }

    /** Rebuilds the conduit networks on both ends of the tunnel (next tick). */
    private void refreshLinks() {
        if (!(getLevel() instanceof ServerLevel level) || getSide() == null) {
            return;
        }
        markBundle(level, facedPos());
        for (QuantumConduitTunnelPart partner : partners()) {
            if (partner.getLevel() instanceof ServerLevel other && partner.getSide() != null) {
                markBundle(other, partner.facedPos());
            }
        }
    }

    private static void markBundle(ServerLevel level, BlockPos pos) {
        if (level.isLoaded(pos) && level.getBlockEntity(pos) instanceof ConduitBundleBlockEntity) {
            ConduitNetworkManager.markDirtyAt(level, pos);
        }
    }

    // ------------------------------------------------------------------ hooks

    @Override
    public void onTunnelNetworkChange() {
        super.onTunnelNetworkChange();
        refreshLinks();
    }

    @Override
    public void onTunnelConfigChange() {
        super.onTunnelConfigChange();
        refreshLinks();
    }

    @Override
    protected void onMainNodeStateChanged(IGridNodeListener.State reason) {
        super.onMainNodeStateChanged(reason);
        refreshLinks();
    }

    @Override
    public void onNeighborChanged(BlockGetter level, BlockPos pos, BlockPos neighbor) {
        super.onNeighborChanged(level, pos, neighbor);
        refreshLinks();
    }

    @Override
    public void addToWorld() {
        super.addToWorld();
        leaving = false;
        updateFacedBundle();
        refreshLinks();
    }

    @Override
    public void removeFromWorld() {
        leaving = true;
        updateFacedBundle();
        refreshLinks();
        super.removeFromWorld();
    }

    @Nullable
    @Override
    public QuantumConduitTunnelPart getInput() {
        return super.getInput();
    }
}
