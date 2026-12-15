package ru.niksne.packetauth.protocol.packet;

import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.codec.PacketCodec;

public record HelloPacket(String publicKey, String nonce) implements ClientPacket {
    public static final PacketCodec<HelloPacket> CODEC = PacketCodec.tuple(
        PacketType.HELLO,
        Protocol.PUBLIC_KEY, HelloPacket::publicKey,
        Protocol.NONCE, HelloPacket::nonce,
        HelloPacket::new
    );
}
