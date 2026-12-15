package ru.niksne.packetauth.keys;

import ru.niksne.packetauth.protocol.packet.ChallengePacket;
import ru.niksne.packetauth.protocol.packet.HelloPacket;
import ru.niksne.packetauth.protocol.KeyAuthentication;
import ru.niksne.packetauth.protocol.packet.ProofPacket;
import ru.niksne.packetauth.storage.file.IniFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.Locale;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.logging.Logger;

public final class ClientAuthentication {
    private static final Logger LOGGER = Logger.getLogger("Packet Auth");
    private final Path directory;

    public ClientAuthentication(Path directory) {
        this.directory = directory;
    }

    public Session begin(String address) throws IOException, GeneralSecurityException {
        String endpoint = normalize(address);
        String id = profileId(endpoint);
        KeyPair keys;
        synchronized (ClientAuthentication.class) {
            Files.createDirectories(directory);
            try (var lock = FileChannel.open(directory.resolve("client-keys.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE); var ignored = lock.lock()) {
                var store = readStore();
                var entry = store.get(id);
                if (entry == null) {
                    keys = KeyFiles.generate();
                    var identity = KeyFiles.encode(keys);
                    identity.put("address", endpoint);
                    store.put(id, identity);
                    KeyFiles.writePrivate(keyFile(), store, true);
                } else {
                    keys = KeyFiles.decode(entry);
                }
            }
        }
        LOGGER.info(() -> "PacketAuth public key for " + address + ": " + KeyAuthentication.publicKey(keys));
        return new Session(this, id, keys, new HelloPacket(KeyAuthentication.publicKey(keys), KeyAuthentication.nonce()));
    }

    private ProofPacket verifyAndPin(String id, KeyPair keys, HelloPacket hello, ChallengePacket challenge) throws IOException {
        String received = KeyAuthentication.fingerprint(challenge.hostKey());
        synchronized (ClientAuthentication.class) {
            try (var lock = FileChannel.open(directory.resolve("client-keys.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE); var ignored = lock.lock()) {
                var store = readStore();
                var identity = IniFile.requireSection(store, id);
                if (!hello.publicKey().equals(identity.get("public_key"))) {
                    throw new IOException("PacketAuth client identity changed during authentication");
                }
                String saved = identity.get("host_fingerprint");
                if (saved != null && !saved.equals(received)) {
                    throw new IllegalArgumentException("PacketAuth server key changed. Expected " + saved
                        + " but received " + received + ". Refusing to authenticate.");
                }

                ProofPacket proof = KeyAuthentication.prove(keys, received, hello, challenge);
                if (saved == null) {
                    identity.put("host_fingerprint", received);
                    KeyFiles.writePrivate(keyFile(), store, true);
                    LOGGER.info(() -> "PacketAuth pinned server key " + received + " in " + keyFile());
                }
                return proof;
            }
        }
    }

    private Path keyFile() {
        return directory.resolve("client-keys.ini");
    }

    private Map<String, Map<String, String>> readStore() throws IOException {
        var store = KeyFiles.readPrivate(keyFile());
        return store == null ? new LinkedHashMap<>() : store;
    }

    private static String normalize(String address) {
        String endpoint = address.strip().toLowerCase(Locale.ROOT);
        if (!endpoint.contains(":") || endpoint.endsWith("]")) {
            endpoint += ":25565";
        }
        return endpoint;
    }

    private static String profileId(String endpoint) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(endpoint.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    public static final class Session {
        private final KeyPair keys;
        private final ClientAuthentication authentication;
        private final String id;
        private final HelloPacket hello;
        private boolean answered;

        private Session(ClientAuthentication authentication, String id, KeyPair keys, HelloPacket hello) {
            this.keys = keys;
            this.authentication = authentication;
            this.id = id;
            this.hello = hello;
        }

        public HelloPacket hello() {
            return hello;
        }

        public synchronized ProofPacket answer(ChallengePacket challenge) throws IOException {
            if (answered) {
                return null;
            }
            ProofPacket proof = authentication.verifyAndPin(id, keys, hello, challenge);
            answered = true;
            return proof;
        }
    }
}
