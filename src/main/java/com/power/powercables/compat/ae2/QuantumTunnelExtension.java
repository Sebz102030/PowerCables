package com.power.powercables.compat.ae2;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.conduit.IBundleExtension;
import com.power.powercables.conduit.IBundleExtensionFactory;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Quantum Tunnel panel: a panel placed on one side of a conduit bundle that carries an AE2 ME network.
 * Two panels on the same frequency (15 dye colours) are linked like an ME P2P tunnel (up to 32 channels).
 * <ul>
 *   <li>If the bundle has an ME cable, the panel is joined to that cable inside the bundle.</li>
 *   <li>Otherwise the panel itself connects to the AE2 block / cable it faces.</li>
 *   <li>Conduits that both linked bundles have (power, fluid, item, redstone) are tunnelled too.</li>
 * </ul>
 * Empty hand right-click on the panel = next frequency (sneak: previous).
 */
public final class QuantumTunnelExtension implements IBundleExtension {
    private static final IGridNodeListener<QuantumTunnelExtension> LISTENER = new IGridNodeListener<>() {
        @Override
        public void onSaveChanges(QuantumTunnelExtension owner, IGridNode node) {
            if (owner.host != null) {
                owner.host.setChanged();
            }
        }
    };

    static final class Factory implements IBundleExtensionFactory {
        @Override
        public ResourceLocation id() {
            return Ae2Ids.QUANTUM_TUNNEL;
        }

        @Override
        public IBundleExtension create() {
            return new QuantumTunnelExtension(Direction.UP);
        }

        @Override
        public IBundleExtension createFor(@Nullable Direction side) {
            return new QuantumTunnelExtension(side == null ? Direction.UP : side);
        }

        @Override
        public boolean canAttach(ConduitBundleBlockEntity host, @Nullable Direction side) {
            return side != null && !(host.getExtension(Ae2Ids.STORAGE_INTERFACE) instanceof StorageInterfaceExtension i
                    && i.side() == side);
        }

        @Override
        public boolean canCreateNewBundle() {
            return true;
        }
    }

    private static final int FREQUENCIES = 15;
    private static final Map<ResourceKey<Level>, List<QuantumTunnelExtension>> REGISTRY = new HashMap<>();

    private Direction side;
    private int frequency;
    @Nullable
    private ConduitBundleBlockEntity host;
    private final IManagedGridNode node;
    private boolean created;
    @Nullable
    private IGridConnection cableConnection;
    @Nullable
    private IGridConnection partnerConnection;

    private QuantumTunnelExtension(Direction side) {
        this.side = side;
        this.node = GridHelper.createManagedNode(this, LISTENER)
                .setFlags(GridFlags.DENSE_CAPACITY)
                .setIdlePowerUsage(1.0)
                .setInWorldNode(true)
                .setExposedOnSides(EnumSet.of(side))
                .setVisualRepresentation(Ae2Items.QUANTUM_TUNNEL.get());
    }

    static void clearRegistry() {
        REGISTRY.clear();
    }

    Direction side() {
        return side;
    }

    /** The node AE2 sees on our side when the bundle has no ME cable. */
    @Nullable
    IGridNode gridNode() {
        return node.getNode();
    }

    @Override
    public ResourceLocation id() {
        return Ae2Ids.QUANTUM_TUNNEL;
    }

    @Override
    public ResourceLocation texture() {
        return Ae2Ids.texture(id());
    }

    // ---------------------------------------------------------------- pairing

    private List<QuantumTunnelExtension> sameFrequency() {
        if (host == null || host.getLevel() == null) {
            return List.of();
        }
        List<QuantumTunnelExtension> result = new ArrayList<>();
        for (QuantumTunnelExtension tunnel : REGISTRY.getOrDefault(host.getLevel().dimension(), List.of())) {
            if (tunnel.frequency == frequency) {
                result.add(tunnel);
            }
        }
        return result;
    }

    @Nullable
    private QuantumTunnelExtension partner() {
        List<QuantumTunnelExtension> group = sameFrequency();
        int index = group.indexOf(this);
        if (index < 0) {
            return null;
        }
        int partnerIndex = index % 2 == 0 ? index + 1 : index - 1;
        return partnerIndex < group.size() ? group.get(partnerIndex) : null;
    }

    /** The even member of a pair owns the grid connection, so it is created only once. */
    private boolean ownsPartnerLink() {
        return sameFrequency().indexOf(this) % 2 == 0;
    }

    @Nullable
    @Override
    public ConduitBundleBlockEntity linkedBundle(ConduitKind kind) {
        QuantumTunnelExtension partner = partner();
        if (partner == null || partner.host == null || host == null
                || partner.host.getConduit(kind) == null || host.getConduit(kind) == null) {
            return null;
        }
        return partner.host;
    }

    /** Re-links every tunnel of a frequency (conduit networks and AE2 grid links). */
    private void refreshGroup(int frequencyToRefresh) {
        if (host == null || host.getLevel() == null) {
            return;
        }
        for (QuantumTunnelExtension tunnel : new ArrayList<>(REGISTRY.getOrDefault(host.getLevel().dimension(), List.of()))) {
            if (tunnel.frequency == frequencyToRefresh && tunnel.host != null) {
                tunnel.host.markAllKindsDirty();
                tunnel.relink();
            }
        }
        host.markAllKindsDirty();
        relink();
    }

    @Nullable
    private IGridNode cableNode() {
        if (host == null) {
            return null;
        }
        IBundleExtension cable = host.getExtension(Ae2Ids.CABLE);
        if (cable == null) {
            cable = host.getExtension(Ae2Ids.DENSE_CABLE);
        }
        return cable instanceof MeCableExtension me ? me.managedNode().getNode() : null;
    }

    /** Joins the panel to the bundle's ME cable (if any) and to its partner panel. */
    private void relink() {
        if (!created) {
            return;
        }
        IGridNode self = node.getNode();
        IGridNode cable = cableNode();
        // with a cable in the bundle, AE2 reaches the network through the cable; without one, through this panel
        node.setExposedOnSides(cable == null ? EnumSet.of(side) : EnumSet.noneOf(Direction.class));
        cableConnection = GridLinks.ensure(cableConnection, self, cable);

        QuantumTunnelExtension partner = partner();
        IGridNode partnerNode = partner == null || !partner.created ? null : partner.node.getNode();
        partnerConnection = GridLinks.ensure(partnerConnection, self, ownsPartnerLink() ? partnerNode : null);
    }

    // -------------------------------------------------------------- lifecycle

    @Override
    public void onAttached(ConduitBundleBlockEntity host) {
        this.host = host;
    }

    @Override
    public void onServerLoad() {
        ConduitBundleBlockEntity bundle = host;
        if (bundle == null || bundle.getLevel() == null) {
            return;
        }
        List<QuantumTunnelExtension> list = REGISTRY.computeIfAbsent(bundle.getLevel().dimension(), key -> new ArrayList<>());
        if (!list.contains(this)) {
            list.add(this);
        }
        GridHelper.onFirstTick(bundle, b -> {
            if (!b.isRemoved() && !created && b.getExtension(id()) == this && b.getLevel() != null) {
                created = true;
                node.create(b.getLevel(), b.getBlockPos());
                refreshGroup(frequency);
            }
        });
        refreshGroup(frequency);
    }

    @Override
    public void onServerUnload() {
        GridLinks.destroy(cableConnection);
        GridLinks.destroy(partnerConnection);
        cableConnection = null;
        partnerConnection = null;
        if (created) {
            created = false;
            node.destroy();
        }
        if (host == null || host.getLevel() == null) {
            return;
        }
        List<QuantumTunnelExtension> list = REGISTRY.get(host.getLevel().dimension());
        if (list != null && list.remove(this)) {
            refreshGroup(frequency);
        }
    }

    @Override
    public void onRemoved() {
        onServerUnload();
    }

    @Override
    public void onExtensionsChanged() {
        relink();
    }

    // ------------------------------------------------------------ interaction

    @Override
    public ItemInteractionResult use(Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
        if (host == null || !stack.isEmpty()) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        var part = host.findPart(hit);
        if (part == null || !Ae2Ids.QUANTUM_TUNNEL.equals(part.extensionId())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (host.getLevel() == null || host.getLevel().isClientSide) {
            return ItemInteractionResult.sidedSuccess(true);
        }
        int old = frequency;
        frequency = Math.floorMod(frequency + (player.isShiftKeyDown() ? -1 : 1), FREQUENCIES);
        refreshGroup(old);
        refreshGroup(frequency);
        host.setChanged();

        QuantumTunnelExtension partner = partner();
        Component link;
        if (partner == null || partner.host == null) {
            link = Component.translatable("message.powercables.tunnel_unlinked");
        } else {
            StringBuilder shared = new StringBuilder("ME");
            for (ConduitKind kind : ConduitKind.values()) {
                if (partner.host.getConduit(kind) != null && host.getConduit(kind) != null) {
                    shared.append(", ").append(kind.id());
                }
            }
            link = Component.translatable("message.powercables.tunnel_linked", shared.toString());
        }
        player.displayClientMessage(Component.translatable("message.powercables.tunnel_frequency",
                Component.translatable("color.minecraft." + DyeColor.byId(frequency).getName()), link), true);
        return ItemInteractionResult.sidedSuccess(false);
    }

    // ------------------------------------------------------------ shape / data

    /** A 10x10 panel, 2 pixels thick, on the bundle face, plus a 4x4 stem towards the centre. */
    @Override
    public List<VoxelShape> shapes() {
        return List.of(switch (side) {
            case DOWN -> Block.box(3, 0, 3, 13, 2, 13);
            case UP -> Block.box(3, 14, 3, 13, 16, 13);
            case NORTH -> Block.box(3, 3, 0, 13, 13, 2);
            case SOUTH -> Block.box(3, 3, 14, 13, 13, 16);
            case WEST -> Block.box(0, 3, 3, 2, 13, 13);
            case EAST -> Block.box(14, 3, 3, 16, 13, 13);
        }, switch (side) {
            case DOWN -> Block.box(6, 2, 6, 10, 4, 10);
            case UP -> Block.box(6, 12, 6, 10, 14, 10);
            case NORTH -> Block.box(6, 6, 2, 10, 10, 4);
            case SOUTH -> Block.box(6, 6, 12, 10, 10, 14);
            case WEST -> Block.box(2, 6, 6, 4, 10, 10);
            case EAST -> Block.box(12, 6, 6, 14, 10, 10);
        });
    }

    @Override
    public void collectDrops(List<ItemStack> drops) {
        drops.add(new ItemStack(Ae2Items.QUANTUM_TUNNEL.get()));
    }

    @Override
    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag nodeTag = new CompoundTag();
        node.saveToNBT(nodeTag);
        tag.put("Node", nodeTag);
        tag.putInt("Frequency", frequency);
        tag.putByte("Side", (byte) side.ordinal());
    }

    @Override
    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains("Node")) {
            node.loadFromNBT(tag.getCompound("Node"));
        }
        frequency = Math.floorMod(tag.getInt("Frequency"), FREQUENCIES);
        if (tag.contains("Side")) {
            side = Direction.values()[Math.max(0, Math.min(5, tag.getByte("Side")))];
            node.setExposedOnSides(EnumSet.of(side));
        }
    }
}
