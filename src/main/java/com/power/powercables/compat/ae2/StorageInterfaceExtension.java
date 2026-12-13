package com.power.powercables.compat.ae2;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridConnection;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IGridNodeListener;
import appeng.api.networking.IManagedGridNode;
import appeng.api.storage.IStorageProvider;
import appeng.api.storage.MEStorage;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitKind;
import com.power.powercables.conduit.IBundleExtension;
import com.power.powercables.conduit.IBundleExtensionFactory;
import com.power.powercables.conduit.network.ConduitNetwork;
import com.power.powercables.conduit.network.ConduitNetworkManager;
import com.power.powercables.conduit.network.ItemNetwork;
import com.power.powercables.filter.FilterData;
import com.power.powercables.filter.FilterItem;
import java.util.Collections;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.neoforged.neoforge.capabilities.Capabilities;
import javax.annotation.Nullable;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.items.IItemHandler;

/**
 * Storage Connect Interface (the "inventory connector"): a panel on one side of a bundle, at the end of a storage
 * conduit line. It mounts the inventory it faces (chest, barrel, drawer...) into the AE2 network like a storage bus.
 * The AE2 network is reached through an ME cable in this bundle or in any bundle of the same storage conduit line.
 * If it faces no inventory, it falls back to the inventories of the bundle's item conduit network (old behaviour,
 * needs a storage conduit on that item network).
 * It owns its own AE2 grid node (REQUIRE_CHANNEL: it uses one channel like a storage bus).
 * Config: empty hand right-click = priority screen, holding an item filter = set/swap the filter.
 */
public final class StorageInterfaceExtension implements IBundleExtension {
    private static final IGridNodeListener<StorageInterfaceExtension> LISTENER = new IGridNodeListener<>() {
        @Override
        public void onSaveChanges(StorageInterfaceExtension owner, IGridNode node) {
            if (owner.host != null) {
                owner.host.setChanged();
            }
        }
    };

    static final class Factory implements IBundleExtensionFactory {
        @Override
        public ResourceLocation id() {
            return Ae2Ids.STORAGE_INTERFACE;
        }

        @Override
        public IBundleExtension create() {
            return new StorageInterfaceExtension(Direction.NORTH);
        }

        @Override
        public IBundleExtension createFor(@Nullable Direction side) {
            return new StorageInterfaceExtension(side == null ? Direction.NORTH : side);
        }

        /** Goes on the end of a storage conduit (or, as before, on a bundle with an ME cable). */
        @Override
        public boolean canAttach(ConduitBundleBlockEntity host, @Nullable Direction side) {
            if (side == null) {
                return false;
            }
            if (host.getExtension(Ae2Ids.QUANTUM_TUNNEL) instanceof QuantumTunnelExtension tunnel && tunnel.side() == side) {
                return false;
            }
            return host.getExtension(Ae2Ids.STORAGE_CONDUIT) != null
                    || host.getExtension(Ae2Ids.CABLE) != null || host.getExtension(Ae2Ids.DENSE_CABLE) != null;
        }
    }

    private Direction side;
    private int priority;
    private ItemStack filter = ItemStack.EMPTY;
    @Nullable
    private ConduitBundleBlockEntity host;
    @Nullable
    private IGridConnection connection;
    private boolean created;
    private final MEStorage storage = new ConduitItemStorage(this);
    private final IManagedGridNode node;

    private StorageInterfaceExtension(Direction side) {
        this.side = side;
        this.node = GridHelper.createManagedNode(this, LISTENER)
                .setFlags(GridFlags.REQUIRE_CHANNEL)
                .setIdlePowerUsage(1.0)
                .setInWorldNode(true)
                .setExposedOnSides(EnumSet.noneOf(Direction.class))
                .setVisualRepresentation(Ae2Items.STORAGE_CONNECT_INTERFACE.get())
                .addService(IStorageProvider.class, mounts -> mounts.mount(storage, priority));
    }

    /** Live interfaces, re-linked to the AE2 network of their storage line once per second (see Ae2Compat). */
    private static final Set<StorageInterfaceExtension> LIVE = Collections.newSetFromMap(new IdentityHashMap<>());

    static void relinkAll() {
        for (StorageInterfaceExtension iface : LIVE.toArray(new StorageInterfaceExtension[0])) {
            iface.ensureConnected();
        }
    }

    static void clearLive() {
        LIVE.clear();
    }

    /** Whether storage buses facing the storage line see this interface's inventory (storage line screen). */
    private boolean busEnabled = true;

    boolean busEnabled() {
        return busEnabled;
    }

    /** One row of the storage line screen. */
    com.power.powercables.menu.StorageLineMenu.Entry lineEntry() {
        BlockPos target = host == null ? BlockPos.ZERO : host.getBlockPos().relative(side);
        ItemStack icon;
        Component name;
        if (host != null && host.getLevel() != null && !(host.getLevel().getBlockEntity(target) instanceof ConduitBundleBlockEntity)
                && !host.getLevel().getBlockState(target).isAir()) {
            var state = host.getLevel().getBlockState(target);
            icon = new ItemStack(state.getBlock().asItem());
            name = state.getBlock().getName();
        } else {
            icon = new ItemStack(Ae2Items.STORAGE_CONNECT_INTERFACE.get());
            name = Component.translatable("gui.powercables.storage_line_network");
        }
        StorageInterfaceExtension self = this;
        return new com.power.powercables.menu.StorageLineMenu.Entry() {
            @Override public ItemStack icon() { return icon; }
            @Override public Component name() { return name; }
            @Override public BlockPos pos() { return target; }
            @Override public boolean enabled() { return self.busEnabled; }
            @Override public void toggle() {
                self.busEnabled = !self.busEnabled;
                if (self.host != null) {
                    self.host.setChanged();
                }
            }
        };
    }

    Direction side() {
        return side;
    }

    @Override
    public ResourceLocation id() {
        return Ae2Ids.STORAGE_INTERFACE;
    }

    @Override
    public ResourceLocation texture() {
        return Ae2Ids.texture(id());
    }

    // ---------------------------------------------------------- storage view

    boolean allows(ItemStack stack) {
        return FilterData.allows(filter, stack);
    }

    /**
     * The inventory this interface faces; if it faces none, the inventories of this bundle's item conduit network
     * (only when that network contains a Storage Conduit).
     */
    List<IItemHandler> inventories() {
        if (host == null || !(host.getLevel() instanceof ServerLevel level)) {
            return List.of();
        }
        BlockPos target = host.getBlockPos().relative(side);
        if (level.isLoaded(target) && !(level.getBlockEntity(target) instanceof ConduitBundleBlockEntity)) {
            IItemHandler faced = level.getCapability(Capabilities.ItemHandler.BLOCK, target, side.getOpposite());
            if (faced != null) {
                return List.of(faced);
            }
        }
        ConduitNetwork network = ConduitNetworkManager.networkAt(level, host.getBlockPos(), ConduitKind.ITEM);
        if (!(network instanceof ItemNetwork items)) {
            return List.of();
        }
        boolean exported = false;
        for (ConduitBundleBlockEntity bundle : items.bundles()) {
            if (bundle.getExtension(Ae2Ids.STORAGE_CONDUIT) != null) {
                exported = true;
                break;
            }
        }
        return exported ? items.inventories() : List.of();
    }

    // ------------------------------------------------------------- lifecycle

    @Override
    public void onAttached(ConduitBundleBlockEntity host) {
        this.host = host;
    }

    @Override
    public void onServerLoad() {
        ConduitBundleBlockEntity bundle = host;
        if (bundle == null) {
            return;
        }
        GridHelper.onFirstTick(bundle, b -> {
            if (!b.isRemoved() && !created && b.getExtension(id()) == this && b.getLevel() != null) {
                created = true;
                node.create(b.getLevel(), b.getBlockPos());
                LIVE.add(this);
                ensureConnected();
            }
        });
    }

    @Override
    public void onServerUnload() {
        LIVE.remove(this);
        destroyConnection();
        if (created) {
            created = false;
            node.destroy();
        }
    }

    @Override
    public void onRemoved() {
        onServerUnload();
    }

    @Override
    public void onExtensionsChanged() {
        ensureConnected();
    }

    @Nullable
    private static IGridNode cableNodeOf(ConduitBundleBlockEntity bundle) {
        IBundleExtension cable = bundle.getExtension(Ae2Ids.CABLE);
        if (cable == null) {
            cable = bundle.getExtension(Ae2Ids.DENSE_CABLE);
        }
        return cable instanceof MeCableExtension me ? me.managedNode().getNode() : null;
    }

    /** The ME cable of this bundle, or else the first ME cable found along the storage conduit line. */
    @Nullable
    private IGridNode findCableNode() {
        if (host == null || host.getLevel() == null) {
            return null;
        }
        IGridNode own = cableNodeOf(host);
        if (own != null) {
            return own;
        }
        for (ConduitBundleBlockEntity bundle : StorageConduitExtension.line(host.getLevel(), host.getBlockPos())) {
            IGridNode node = cableNodeOf(bundle);
            if (node != null) {
                return node;
            }
        }
        return null;
    }

    /** Links this device node to the ME cable of its storage line, or removes the link when there is none. */
    private void ensureConnected() {
        if (!created || host == null || host.isRemoved()) {
            return;
        }
        connection = GridLinks.ensure(connection, node.getNode(), findCableNode());
    }

    private void destroyConnection() {
        GridLinks.destroy(connection);
        connection = null;
    }

    // ------------------------------------------------------------ interaction

    @Override
    public ItemInteractionResult use(Player player, InteractionHand hand, ItemStack stack, BlockHitResult hit) {
        if (host == null || host.findPart(hit) == null || !Ae2Ids.STORAGE_INTERFACE.equals(host.findPart(hit).extensionId())) {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        if (host.getLevel() == null || host.getLevel().isClientSide) {
            return ItemInteractionResult.sidedSuccess(true);
        }
        if (stack.getItem() instanceof FilterItem) {
            ItemStack old = filter;
            filter = stack.split(1);
            if (!old.isEmpty() && !player.addItem(old)) {
                player.drop(old, false);
            }
            changed();
            player.displayClientMessage(Component.translatable("message.powercables.filter_set"), true);
        } else if (stack.isEmpty()) {
            // priority screen
            if (player instanceof net.minecraft.server.level.ServerPlayer serverPlayer) {
                BlockPos pos = host.getBlockPos();
                serverPlayer.openMenu(new net.minecraft.world.SimpleMenuProvider(
                        (id, inventory, p) -> new com.power.powercables.menu.PriorityMenu(id, pos, () -> priority, value -> {
                            priority = value;
                            changed();
                        }), Ae2Items.STORAGE_CONNECT_INTERFACE.get().getDescription()),
                        buf -> {
                            buf.writeBlockPos(pos);
                            buf.writeVarInt(priority);
                        });
            }
        } else {
            return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        }
        return ItemInteractionResult.sidedSuccess(false);
    }

    private void changed() {
        if (host != null) {
            host.setChanged();
        }
        if (created) {
            IStorageProvider.requestUpdate(node);
        }
    }

    // ------------------------------------------------------------ shape / data

    /** A 14x14 plate on the face (2 pixels thick): the storage conduit arm on that side ends in it. */
    @Override
    public List<VoxelShape> shapes() {
        return List.of(switch (side) {
            case DOWN -> Block.box(1, 0, 1, 15, 2, 15);
            case UP -> Block.box(1, 14, 1, 15, 16, 15);
            case NORTH -> Block.box(1, 1, 0, 15, 15, 2);
            case SOUTH -> Block.box(1, 1, 14, 15, 15, 16);
            case WEST -> Block.box(0, 1, 1, 2, 15, 15);
            case EAST -> Block.box(14, 1, 1, 16, 15, 15);
        });
    }

    @Override
    public void collectDrops(List<ItemStack> drops) {
        drops.add(new ItemStack(Ae2Items.STORAGE_CONNECT_INTERFACE.get()));
        if (!filter.isEmpty()) {
            drops.add(filter.copy());
        }
    }

    @Override
    public void save(CompoundTag tag, HolderLookup.Provider registries) {
        CompoundTag nodeTag = new CompoundTag();
        node.saveToNBT(nodeTag);
        tag.put("Node", nodeTag);
        tag.putByte("Side", (byte) side.ordinal());
        tag.putInt("Priority", priority);
        tag.putBoolean("BusOff", !busEnabled);
        tag.put("Filter", filter.saveOptional(registries));
    }

    @Override
    public void load(CompoundTag tag, HolderLookup.Provider registries) {
        if (tag.contains("Node")) {
            node.loadFromNBT(tag.getCompound("Node"));
        }
        side = Direction.values()[Math.max(0, Math.min(5, tag.getByte("Side")))];
        priority = tag.getInt("Priority");
        busEnabled = !tag.getBoolean("BusOff");
        filter = ItemStack.parseOptional(registries, tag.getCompound("Filter"));
    }
}
