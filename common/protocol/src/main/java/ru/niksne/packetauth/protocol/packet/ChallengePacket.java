package ru.niksne.packetauth.protocol.packet;

import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.codec.PacketCodec;

public record ChallengePacket(String sessionId, String nonce, String hostKey, String signature) {
    public static final PacketCodec<ChallengePacket> CODEC = PacketCodec.tuple(
        PacketType.CHALLENGE,
        Protocol.NONCE, ChallengePacket::sessionId,
        Protocol.NONCE, ChallengePacket::nonce,
        Protocol.PUBLIC_KEY, ChallengePacket::hostKey,
        Protocol.SIGNATURE, ChallengePacket::signature,
        ChallengePacket::new
    );
}
