package ru.niksne.packetauth.protocol.packet;

import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.codec.PacketCodec;

public record ProofPacket(String sessionId, String signature) implements ClientPacket {
    public static final PacketCodec<ProofPacket> CODEC = PacketCodec.tuple(
        PacketType.PROOF,
        Protocol.NONCE, ProofPacket::sessionId,
        Protocol.SIGNATURE, ProofPacket::signature,
        ProofPacket::new
    );
}
