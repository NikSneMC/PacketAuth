package ru.niksne.packetauth.fabric.adapters.mc1_20_5.payload;

import io.netty.buffer.ByteBuf;
import ru.niksne.packetauth.protocol.codec.PacketCodec;
import ru.niksne.packetauth.protocol.Protocol;

record PayloadBytes<T>(PacketCodec<T> codec) {
    T read(ByteBuf buffer) {
        int length = buffer.readableBytes();
        if (length > Protocol.MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Packet too large");
        }

        byte[] bytes = new byte[length];
        buffer.readBytes(bytes);
        return codec.decode(bytes);
    }

    void write(ByteBuf buffer, T packet) {
        buffer.writeBytes(codec.encode(packet));
    }
}
