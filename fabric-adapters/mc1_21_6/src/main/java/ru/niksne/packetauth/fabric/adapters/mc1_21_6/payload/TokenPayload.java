package ru.niksne.packetauth.fabric.adapters.mc1_21_6.payload;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.packet.CustomPayload;
import net.minecraft.util.Identifier;
import org.jetbrains.annotations.NotNull;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.protocol.AuthPacketCodec;
import ru.niksne.packetauth.protocol.TokenPacket;
import ru.niksne.packetauth.protocol.TokenPacketCodec;

public record TokenPayload(
        @NotNull
        TokenPacket packet
) implements CustomPayload {
    public static final Id<TokenPayload> ID = new Id<>(
        Identifier.of(Channel.namespace, Channel.suffix_s2c)
    );

    public static final PacketCodec<RegistryByteBuf, TokenPayload> CODEC =
        new PacketCodec<>() {
            @Override
            public TokenPayload decode(RegistryByteBuf buffer) {
                if (buffer.readableBytes() > AuthPacketCodec.MAX_PACKET_BYTES) {
                    throw new IllegalArgumentException("Packet too large");
                }

                byte[] data = new byte[buffer.readableBytes()];
                buffer.readBytes(data);

                return new TokenPayload(TokenPacketCodec.decode(data));
            }

            @Override
            public void encode(
                RegistryByteBuf buffer,
                TokenPayload payload
            ) {
                buffer.writeBytes(TokenPacketCodec.encode(payload.packet()));
            }
        };

    @Override
    public Id<? extends CustomPayload> getId() {
        return ID;
    }
}