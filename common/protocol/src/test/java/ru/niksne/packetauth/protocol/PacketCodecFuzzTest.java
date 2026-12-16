package ru.niksne.packetauth.protocol;

import org.junit.jupiter.api.Test;
import ru.niksne.packetauth.protocol.codec.PacketCodec;
import ru.niksne.packetauth.protocol.packet.ChallengePacket;
import ru.niksne.packetauth.protocol.packet.ClientPacket;
import ru.niksne.packetauth.protocol.packet.HelloPacket;
import ru.niksne.packetauth.protocol.packet.PacketType;
import ru.niksne.packetauth.protocol.packet.ProofPacket;

import java.nio.ByteBuffer;
import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PacketCodecFuzzTest {
    @Test
    void fuzzFixedSizeFrames() {
        exercise(HelloPacket.CODEC, PacketType.HELLO, Protocol.PUBLIC_KEY_BYTES + Protocol.RANDOM_BYTES);
        exercise(ProofPacket.CODEC, PacketType.PROOF, Protocol.RANDOM_BYTES + Protocol.SIGNATURE_BYTES);
        exercise(ChallengePacket.CODEC, PacketType.CHALLENGE,
            2 * Protocol.RANDOM_BYTES + Protocol.PUBLIC_KEY_BYTES + Protocol.SIGNATURE_BYTES);
    }

    private static <T> void exercise(PacketCodec<T> codec, PacketType type, int payloadBytes) {
        var random = new Random(0x5041434bL + type.wireId());
        int frameSize = Protocol.HEADER_BYTES + payloadBytes;
        for (int iteration = 0; iteration < 1_000; iteration++) {
            byte[] frame = new byte[frameSize];
            random.nextBytes(frame);
            byte[] noise = new byte[random.nextInt(2 * Protocol.MAX_PACKET_BYTES + 1)];
            random.nextBytes(noise);
            if (noise.length == frameSize && ByteBuffer.wrap(noise).getInt() == Protocol.VERSION
                && noise[Integer.BYTES] == type.wireId()) {
                assertArrayEquals(noise, codec.encode(codec.decode(noise)));
            } else {
                assertThrows(IllegalArgumentException.class, () -> codec.decode(noise));
            }
            ByteBuffer.wrap(frame).putInt(Protocol.VERSION).put(type.wireId());
            assertArrayEquals(frame, codec.encode(codec.decode(frame)));
            if (type != PacketType.CHALLENGE) {
                assertArrayEquals(frame, ClientPacket.CODEC.encode(ClientPacket.CODEC.decode(frame)));
            }

            byte[] invalidHeader = frame.clone();
            int offset = random.nextInt(Protocol.HEADER_BYTES);
            invalidHeader[offset] ^= (byte) (1 + random.nextInt(255));
            assertThrows(IllegalArgumentException.class, () -> codec.decode(invalidHeader));

            // Keep the header valid when possible so these cases exercise length validation.
            int size = random.nextInt(2 * Protocol.MAX_PACKET_BYTES + 1);
            if (size >= frameSize) {
                size++;
            }
            byte[] wrongSize = Arrays.copyOf(frame, size);
            assertThrows(IllegalArgumentException.class, () -> codec.decode(wrongSize));
        }
    }
}
