package ru.niksne.packetauth.fabric.adapters.mc26_4.payload;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import ru.niksne.packetauth.Channel;

public record TokenPayload(
        @NonNull
        String token
) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<TokenPayload> ID = new CustomPacketPayload.Type<>(
            Identifier.fromNamespaceAndPath(Channel.namespace, Channel.suffix_s2c)
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, TokenPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            TokenPayload::token,
            TokenPayload::new
    );

    @Override
    public CustomPacketPayload.@NonNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}