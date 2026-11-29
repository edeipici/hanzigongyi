package com.example.hanzigongyi.network;

import com.example.hanzigongyi.HanziGongyiMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HanziRequestPayload() implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<HanziRequestPayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(
                            HanziGongyiMod.MOD_ID, "hanzi_request"
                    )
            );

    public static final StreamCodec<RegistryFriendlyByteBuf, HanziRequestPayload> CODEC =
            StreamCodec.unit(new HanziRequestPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}