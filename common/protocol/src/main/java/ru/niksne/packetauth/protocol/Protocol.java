package ru.niksne.packetauth.protocol;

import ru.niksne.packetauth.protocol.codec.FieldCodec;

import java.util.HexFormat;

public final class Protocol {
    public static final int VERSION = ProtocolCompatibility.KEY_AUTHENTICATION;
    public static final int HEADER_BYTES = Integer.BYTES + Byte.BYTES;
    static final int RANDOM_BYTES = 32;
    static final int PUBLIC_KEY_BYTES = 44;
    static final int SIGNATURE_BYTES = 64;
    public static final int MAX_PACKET_BYTES = HEADER_BYTES + 2 * RANDOM_BYTES + PUBLIC_KEY_BYTES + SIGNATURE_BYTES;
    public static final FieldCodec<String> NONCE = FieldCodec.hex(RANDOM_BYTES);
    public static final FieldCodec<String> PUBLIC_KEY = FieldCodec.hex(PUBLIC_KEY_BYTES);
    public static final FieldCodec<String> SIGNATURE = FieldCodec.hex(SIGNATURE_BYTES);
    static final HexFormat HEX = HexFormat.of();

    private Protocol() {}
}
