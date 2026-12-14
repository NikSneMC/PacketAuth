package ru.niksne.packetauth.protocol;

import org.jetbrains.annotations.NotNull;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

public final class AuthPacketCodec {
    private static final int MAX_TOKEN_BYTES = 16384;
    public static final int MAX_PACKET_BYTES = 8 + MAX_TOKEN_BYTES;


    public static byte[] encode(
            @NotNull
            AuthPacket packet
    ) {
        byte[] token = packet.token().getBytes(StandardCharsets.UTF_8);

        if (token.length > MAX_TOKEN_BYTES) {
            throw new IllegalArgumentException("Token too long");
        }

        return ByteBuffer.allocate(8 + token.length)
                .putInt(packet.protocolVersion())
                .putInt(token.length)
                .put(token)
                .array();
    }

    @NotNull
    public static AuthPacket decode(byte[] data) {
        if (data.length < 8 || data.length > 8 + MAX_TOKEN_BYTES) {
            throw new IllegalArgumentException("Invalid packet size");
        }

        ByteBuffer buffer = ByteBuffer.wrap(data);

        int version = buffer.getInt();
        int length = buffer.getInt();

        if (length < 0 || length != buffer.remaining()) {
            throw new IllegalArgumentException("Invalid token length");
        }

        byte[] token = new byte[length];
        buffer.get(token);

        return new AuthPacket(
                version,
                new String(token, StandardCharsets.UTF_8)
        );
    }
}