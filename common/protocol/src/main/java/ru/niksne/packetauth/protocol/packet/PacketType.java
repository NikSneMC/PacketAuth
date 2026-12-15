package ru.niksne.packetauth.protocol.packet;

public enum PacketType {
    HELLO(1),
    CHALLENGE(2),
    PROOF(3);

    private final byte wireId;

    PacketType(int wireId) {
        this.wireId = (byte) wireId;
    }

    public byte wireId() {
        return wireId;
    }

    public static PacketType fromWireId(byte id) {
        for (PacketType type : values()) {
            if (type.wireId == id) {
                return type;
            }
        }
        throw new IllegalArgumentException("Unknown PacketAuth packet type");
    }
}
