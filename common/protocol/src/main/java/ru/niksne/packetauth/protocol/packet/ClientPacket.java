package ru.niksne.packetauth.protocol.packet;

import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.codec.PacketCodec;

public sealed interface ClientPacket permits HelloPacket, ProofPacket {
    PacketCodec<ClientPacket> CODEC = new PacketCodec<>(ClientPacket::encode, ClientPacket::decode);

    private static byte[] encode(ClientPacket packet) {
        if (packet instanceof HelloPacket hello) {
            return HelloPacket.CODEC.encode(hello);
        }
        return ProofPacket.CODEC.encode((ProofPacket) packet);
    }

    private static ClientPacket decode(byte[] data) {
        if (data.length < Protocol.HEADER_BYTES || data.length > Protocol.MAX_PACKET_BYTES) {
            throw new IllegalArgumentException("Invalid PacketAuth packet size");
        }
        return switch (PacketType.fromWireId(data[Integer.BYTES])) {
            case HELLO -> HelloPacket.CODEC.decode(data);
            case PROOF -> ProofPacket.CODEC.decode(data);
            case CHALLENGE -> throw new IllegalArgumentException("Unknown PacketAuth client packet");
        };
    }
}
