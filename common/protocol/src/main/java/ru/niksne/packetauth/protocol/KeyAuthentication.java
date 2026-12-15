package ru.niksne.packetauth.protocol;

import ru.niksne.packetauth.protocol.codec.FieldCodec;
import ru.niksne.packetauth.protocol.packet.ChallengePacket;
import ru.niksne.packetauth.protocol.packet.HelloPacket;
import ru.niksne.packetauth.protocol.packet.ProofPacket;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.security.PrivateKey;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;

public final class KeyAuthentication {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String EMPTY_SIGNATURE = "00".repeat(Protocol.SIGNATURE_BYTES);

    private KeyAuthentication() {}

    public static String nonce() {
        byte[] bytes = new byte[Protocol.RANDOM_BYTES];
        RANDOM.nextBytes(bytes);
        return Protocol.HEX.formatHex(bytes);
    }

    public static String publicKey(KeyPair keys) {
        return Protocol.HEX.formatHex(keys.getPublic().getEncoded());
    }

    public static String fingerprint(String publicKey) {
        try {
            return Protocol.HEX.formatHex(MessageDigest.getInstance("SHA-256")
                .digest(FieldCodec.hexBytes(publicKey, Protocol.PUBLIC_KEY_BYTES)));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static ChallengePacket challenge(KeyPair host, HelloPacket hello) {
        var challenge = new ChallengePacket(nonce(), nonce(), publicKey(host), EMPTY_SIGNATURE);
        return new ChallengePacket(challenge.sessionId(), challenge.nonce(), challenge.hostKey(),
            sign(host.getPrivate(), "host", hello, challenge));
    }

    public static ProofPacket prove(KeyPair client, String pinnedHost, HelloPacket hello, ChallengePacket challenge) {
        if (!fingerprint(challenge.hostKey()).equals(pinnedHost)
            || !verify(challenge.hostKey(), challenge.signature(), "host", hello, challenge)) {
            throw new IllegalArgumentException("Untrusted PacketAuth server key or invalid challenge");
        }
        return new ProofPacket(challenge.sessionId(), sign(client.getPrivate(), "client", hello, challenge));
    }

    public static boolean verifyProof(HelloPacket hello, ChallengePacket challenge, ProofPacket proof) {
        return challenge.sessionId().equals(proof.sessionId())
            && verify(hello.publicKey(), proof.signature(), "client", hello, challenge);
    }

    private static String sign(PrivateKey key, String role, HelloPacket hello, ChallengePacket challenge) {
        try {
            Signature signer = Signature.getInstance("Ed25519");
            signer.initSign(key);
            transcript(signer, role, hello, challenge);
            return Protocol.HEX.formatHex(signer.sign());
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Could not sign PacketAuth handshake", e);
        }
    }

    private static boolean verify(String key, String signature, String role, HelloPacket hello, ChallengePacket challenge) {
        try {
            Signature verifier = Signature.getInstance("Ed25519");
            verifier.initVerify(KeyFactory.getInstance("Ed25519").generatePublic(
                new X509EncodedKeySpec(FieldCodec.hexBytes(key, Protocol.PUBLIC_KEY_BYTES))));
            transcript(verifier, role, hello, challenge);
            return verifier.verify(FieldCodec.hexBytes(signature, Protocol.SIGNATURE_BYTES));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            return false;
        }
    }

    private static void transcript(Signature signature, String role, HelloPacket hello, ChallengePacket challenge)
        throws GeneralSecurityException {
        signature.update(("PacketAuth key authentication " + role + "\0").getBytes(StandardCharsets.US_ASCII));
        signature.update(HelloPacket.CODEC.encode(hello));
        byte[] encoded = ChallengePacket.CODEC.encode(challenge);
        signature.update(Arrays.copyOf(encoded, encoded.length - Protocol.SIGNATURE_BYTES));
    }
}
