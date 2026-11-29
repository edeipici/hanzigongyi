package com.example.hanzigongyi.network;

import com.example.hanzigongyi.HanziGongyiMod;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.NotNull;

import java.util.LinkedHashMap;
import java.util.Map;

public record HanziResponsePayload(Map<String, String> translationKeyToName)
        implements CustomPacketPayload {

    public static final CustomPacketPayload.Type<HanziResponsePayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(
                            HanziGongyiMod.MOD_ID, "hanzi_response"
                    )
            );

    public static final StreamCodec<RegistryFriendlyByteBuf, HanziResponsePayload> CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.map(
                            size -> new LinkedHashMap<String, String>(),
                            ByteBufCodecs.STRING_UTF8,
                            ByteBufCodecs.STRING_UTF8
                    ),
                    HanziResponsePayload::translationKeyToName,
                    HanziResponsePayload::new
            );

    @Override
    public @NotNull Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}