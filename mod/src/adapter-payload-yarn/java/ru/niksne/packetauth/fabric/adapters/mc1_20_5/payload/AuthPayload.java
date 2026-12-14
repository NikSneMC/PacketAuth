package ru.niksne.packetauth.fabric.adapters.mc1_20_5.payload;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.NotNull;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.protocol.AuthPacket;
import ru.niksne.packetauth.protocol.AuthPacketCodec;

public record AuthPayload(
    @NotNull
    AuthPacket packet
) implements CustomPayload {
    public static final Id<AuthPayload> ID = new Id<>(
        Identifier.of(Channel.namespace, Channel.suffix_c2s)
    );

    public static final PacketCodec<RegistryByteBuf, AuthPayload> CODEC =
        new PacketCodec<>() {
            @Override
            public AuthPayload decode(RegistryByteBuf buffer) {
                if (buffer.readableBytes() > AuthPacketCodec.MAX_PACKET_BYTES) {
                    throw new IllegalArgumentException("Packet too large");
                }

                byte[] data = new byte[buffer.readableBytes()];
                buffer.readBytes(data);

                return new AuthPayload(AuthPacketCodec.decode(data));
            }

            @Override
            public void encode(
                RegistryByteBuf buffer,
                AuthPayload payload
            ) {
                buffer.writeBytes(AuthPacketCodec.encode(payload.packet()));
            }
        };

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}