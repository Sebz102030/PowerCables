package com.power.powercables.menu;

import com.power.powercables.PowerCables;
import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client to server: the max input / output typed into the power bank or fluid tank GUI.
 * Long.MAX_VALUE = no limit (tier max). Validated against the player's open menu.
 */
public record MachineLimitPayload(BlockPos pos, long maxIn, long maxOut) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MachineLimitPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(PowerCables.MOD_ID, "machine_limit"));

    public static final StreamCodec<RegistryFriendlyByteBuf, MachineLimitPayload> STREAM_CODEC = StreamCodec.composite(
            BlockPos.STREAM_CODEC, MachineLimitPayload::pos,
            ByteBufCodecs.VAR_LONG, MachineLimitPayload::maxIn,
            ByteBufCodecs.VAR_LONG, MachineLimitPayload::maxOut,
            MachineLimitPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").playToServer(TYPE, STREAM_CODEC, MachineLimitPayload::handle);
    }

    private static void handle(MachineLimitPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            Player player = context.player();
            if (player.containerMenu instanceof BankMenu menu && menu.pos().equals(payload.pos()) && menu.stillValid(player)) {
                menu.applyLimits(payload.maxIn(), payload.maxOut());
            } else if (player.containerMenu instanceof TankMenu menu && menu.pos().equals(payload.pos())
                    && menu.stillValid(player)) {
                menu.applyLimits(payload.maxIn(), payload.maxOut());
            }
        });
    }
}
