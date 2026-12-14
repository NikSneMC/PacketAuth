package ru.niksne.packetauth.protocol;

public final class TokenPacketCodec {
    private TokenPacketCodec() {}

    public static byte[] encode(TokenPacket packet) {
        return AuthPacketCodec.encode(
            new AuthPacket(Protocol.VERSION, packet.token())
        );
    }

    public static TokenPacket decode(byte[] data) {
        AuthPacket packet = AuthPacketCodec.decode(data);

        if (packet.protocolVersion() != Protocol.VERSION) {
            throw new IllegalArgumentException(
                "Unsupported protocol version"
            );
        }

        return new TokenPacket(packet.token());
    }
}