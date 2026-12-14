package ru.niksne.packetauth.protocol;

import org.jetbrains.annotations.NotNull;

public final class AuthPacketCodec {
    public static final int MIN_PACKET_BYTES = TokenFrame.MIN_PACKET_BYTES;
    public static final int MAX_PACKET_BYTES = TokenFrame.MAX_PACKET_BYTES;

    public static byte[] encode(@NotNull AuthPacket packet) {
        return TokenFrame.encode(packet.protocolVersion(), packet.token());
    }

    @NotNull
    public static AuthPacket decode(byte[] data) {
        TokenFrame frame = TokenFrame.decode(data);
        return new AuthPacket(frame.protocolVersion(), frame.token());
    }
}
