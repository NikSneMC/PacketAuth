package ru.niksne.packetauth.fabric.adapters.mc26_4.payload;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.protocol.AuthPacketCodec;
import ru.niksne.packetauth.protocol.TokenPacket;
import ru.niksne.packetauth.protocol.TokenPacketCodec;

public record TokenPayload(
        TokenPacket packet
) implements CustomPacketPayload {
    public static final Type<TokenPayload> ID = new Type<>(
        Identifier.fromNamespaceAndPath(Channel.namespace, Channel.suffix_s2c)
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, TokenPayload> CODEC =
        new StreamCodec<>() {
            @Override
            public @NonNull TokenPayload decode(RegistryFriendlyByteBuf buffer) {
                if (buffer.readableBytes() > AuthPacketCodec.MAX_PACKET_BYTES) {
                    throw new IllegalArgumentException("Packet too large");
                }

                byte[] data = new byte[buffer.readableBytes()];
                buffer.readBytes(data);

                return new TokenPayload(TokenPacketCodec.decode(data));
            }

            @Override
            public void encode(
                RegistryFriendlyByteBuf buffer,
                TokenPayload payload
            ) {
                buffer.writeBytes(TokenPacketCodec.encode(payload.packet()));
            }
        };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}