package ru.niksne.packetauth.protocol.codec;

import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.packet.PacketType;

import java.nio.ByteBuffer;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;

public record PacketCodec<T>(Function<T, byte[]> encoder, Function<byte[], T> decoder) {
    public byte[] encode(T value) {
        return encoder.apply(value);
    }

    public T decode(byte[] data) {
        return decoder.apply(data);
    }

    public static <T, A, B> PacketCodec<T> tuple(
        PacketType type,
        FieldCodec<A> first, Function<T, A> getFirst,
        FieldCodec<B> second, Function<T, B> getSecond,
        BiFunction<A, B, T> constructor
    ) {
        return framed(type, first.size() + second.size(), (buffer, packet) -> {
            first.write(buffer, getFirst.apply(packet));
            second.write(buffer, getSecond.apply(packet));
        }, buffer -> constructor.apply(first.read(buffer), second.read(buffer)));
    }

    public static <T, A, B, C, D> PacketCodec<T> tuple(
        PacketType type,
        FieldCodec<A> first, Function<T, A> getFirst,
        FieldCodec<B> second, Function<T, B> getSecond,
        FieldCodec<C> third, Function<T, C> getThird,
        FieldCodec<D> fourth, Function<T, D> getFourth,
        Constructor4<A, B, C, D, T> constructor
    ) {
        return framed(type, first.size() + second.size() + third.size() + fourth.size(), (buffer, packet) -> {
            first.write(buffer, getFirst.apply(packet));
            second.write(buffer, getSecond.apply(packet));
            third.write(buffer, getThird.apply(packet));
            fourth.write(buffer, getFourth.apply(packet));
        }, buffer -> constructor.create(first.read(buffer), second.read(buffer), third.read(buffer), fourth.read(buffer)));
    }

    private static <T> PacketCodec<T> framed(
        PacketType type, int payloadBytes, BiConsumer<ByteBuffer, T> writer, Function<ByteBuffer, T> reader
    ) {
        int size = Protocol.HEADER_BYTES + payloadBytes;
        return new PacketCodec<>(packet -> {
            ByteBuffer buffer = ByteBuffer.allocate(size).putInt(Protocol.VERSION).put(type.wireId());
            writer.accept(buffer, packet);
            return buffer.array();
        }, data -> {
            if (data.length != size) {
                throw new IllegalArgumentException("Invalid PacketAuth packet size");
            }
            ByteBuffer buffer = ByteBuffer.wrap(data);
            int version = buffer.getInt();
            if (buffer.get() != type.wireId()) {
                throw new IllegalArgumentException("Unexpected PacketAuth packet type");
            }
            if (version != Protocol.VERSION) {
                throw new ProtocolVersionMismatch();
            }
            return reader.apply(buffer);
        });
    }

    public static final class ProtocolVersionMismatch extends IllegalArgumentException {
        private ProtocolVersionMismatch() {
            super("Unexpected PacketAuth protocol version");
        }
    }

    @FunctionalInterface
    public interface Constructor4<A, B, C, D, T> {
        T create(A first, B second, C third, D fourth);
    }
}
