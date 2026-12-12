package com.power.powercables.menu;

import com.power.powercables.PowerCables;
import com.power.powercables.conduit.ConduitBundleBlockEntity;
import com.power.powercables.conduit.ConduitKind;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: one change in the conduit config GUI. Validated against the player's open menu. */
public record ConduitConfigPayload(BlockPos pos, int kind, int side, int action, int value) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ConduitConfigPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "conduit_config"));

    public static final StreamCodec<RegistryFriendlyByteBuf, ConduitConfigPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, ConduitConfigPayload::pos,
            ByteBufCodecs.VAR_INT, ConduitConfigPayload::kind,
            ByteBufCodecs.VAR_INT, ConduitConfigPayload::side,
            ByteBufCodecs.VAR_INT, ConduitConfigPayload::action,
            ByteBufCodecs.VAR_INT, ConduitConfigPayload::value,
            ConduitConfigPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, ConduitConfigPayload::handle);
    }

    private static void handle(ConduitConfigPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (!(player.containerMenu instanceof ConduitConfigMenu menu)
                    || !menu.matches(payload.pos(), payload.kind(), payload.side())
                    || !menu.stillValid(player)) {
                return;
            }
            ConduitBundleBlockEntity bundle = menu.bundle();
            if (bundle == null || payload.kind() < 0 || payload.kind() >= ConduitKind.values().length
                    || payload.side() < 0 || payload.side() >= Direction.values().length) {
                return;
            }
            bundle.applyConfig(ConduitKind.values()[payload.kind()], Direction.values()[payload.side()],
                    payload.action(), payload.value());
        });
    }
}
