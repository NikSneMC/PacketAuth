package ru.niksne.packetauth.protocol;

public final class TokenPacketCodec {
    public static byte[] encode(TokenPacket packet) {
        return TokenFrame.encode(Protocol.VERSION, packet.token());
    }

    public static TokenPacket decode(byte[] data) {
        TokenFrame frame = TokenFrame.decode(data);

        if (frame.protocolVersion() != Protocol.VERSION) {
            throw new IllegalArgumentException(
                "Unsupported protocol version"
            );
        }

        return new TokenPacket(frame.token());
    }
}