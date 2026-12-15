package ru.niksne.packetauth.protocol.codec;

import java.nio.ByteBuffer;
import java.util.HexFormat;
import java.util.function.BiConsumer;
import java.util.function.Function;

public record FieldCodec<T>(int size, BiConsumer<ByteBuffer, T> encoder, Function<ByteBuffer, T> decoder) {
    private static final HexFormat HEX = HexFormat.of();

    public static FieldCodec<String> hex(int bytes) {
        return new FieldCodec<>(
            bytes,
            (buffer, value) -> buffer.put(hexBytes(value, bytes)),
            buffer -> {
                byte[] field = new byte[bytes];
                buffer.get(field);
                return HEX.formatHex(field);
            }
        );
    }

    public static byte[] hexBytes(String value, int size) {
        if (value.length() != 2 * size) {
            throw new IllegalArgumentException("Invalid PacketAuth field size");
        }
        return HEX.parseHex(value);
    }

    void write(ByteBuffer buffer, T value) {
        encoder.accept(buffer, value);
    }

    T read(ByteBuffer buffer) {
        return decoder.apply(buffer);
    }
}
