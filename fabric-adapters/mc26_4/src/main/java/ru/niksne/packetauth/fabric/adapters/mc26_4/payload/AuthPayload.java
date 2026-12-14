package ru.niksne.packetauth.fabric.adapters.mc26_4.payload;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jspecify.annotations.NonNull;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.protocol.AuthPacket;
import ru.niksne.packetauth.protocol.AuthPacketCodec;

public record AuthPayload(
        AuthPacket packet
) implements CustomPacketPayload {
    public static final Type<AuthPayload> ID = new Type<>(
        Identifier.fromNamespaceAndPath(Channel.namespace, Channel.suffix_c2s)
    );

    public static final StreamCodec<RegistryFriendlyByteBuf, AuthPayload> CODEC =
        new StreamCodec<>() {
            @Override
            public @NonNull AuthPayload decode(RegistryFriendlyByteBuf buffer) {
                if (buffer.readableBytes() > AuthPacketCodec.MAX_PACKET_BYTES) {
                    throw new IllegalArgumentException("Packet too large");
                }

                byte[] data = new byte[buffer.readableBytes()];
                buffer.readBytes(data);

                return new AuthPayload(AuthPacketCodec.decode(data));
            }

            @Override
            public void encode(
                RegistryFriendlyByteBuf buffer,
                AuthPayload payload
            ) {
                buffer.writeBytes(AuthPacketCodec.encode(payload.packet()));
            }
        };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}