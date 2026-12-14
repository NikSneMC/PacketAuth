package ru.niksne.packetauth.protocol;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;

record TokenFrame(int protocolVersion, String token) {
    private static final int MAX_TOKEN_BYTES = 16384;
    static final int MIN_PACKET_BYTES = 2 * Integer.BYTES;
    static final int MAX_PACKET_BYTES = MIN_PACKET_BYTES + MAX_TOKEN_BYTES;

    static byte[] encode(int protocolVersion, String value) {
        byte[] token = value.getBytes(StandardCharsets.UTF_8);

        if (token.length > MAX_TOKEN_BYTES) {
            throw new IllegalArgumentException("Token too long");
        }

        return ByteBuffer.allocate(MIN_PACKET_BYTES + token.length)
                .putInt(protocolVersion)
                .putInt(token.length)
                .put(token)
                .array();
    }

    static TokenFrame decode(byte[] data) {
        if (data.length < MIN_PACKET_BYTES || data.length > MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Invalid packet size");
        }

        ByteBuffer buffer = ByteBuffer.wrap(data);

        int version = buffer.getInt();
        int length = buffer.getInt();

        if (length < 0 || length != buffer.remaining()) {
            throw new IllegalArgumentException("Invalid token length");
        }

        return new TokenFrame(
            version,
            new String(
                data,
                MIN_PACKET_BYTES,
                length,
                StandardCharsets.UTF_8
            )
        );
    }
}
