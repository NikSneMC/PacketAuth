package ru.niksne.packetauth.keys;

import ru.niksne.packetauth.protocol.KeyAuthentication;
import ru.niksne.packetauth.storage.file.IniFile;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.nio.file.attribute.AclEntry;
import java.nio.file.attribute.AclEntryPermission;
import java.nio.file.attribute.AclEntryType;
import java.nio.file.attribute.AclFileAttributeView;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.EnumSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.LinkedHashMap;
import java.util.Set;

public final class KeyFiles {
    private static final Set<PosixFilePermission> PRIVATE_PERMISSIONS = PosixFilePermissions.fromString("rw-------");
    private static final HexFormat HEX = HexFormat.of();
    private static final byte[] KEY_PAIR_CHECK = "PacketAuth key pair check".getBytes(StandardCharsets.US_ASCII);

    private KeyFiles() {}

    public static synchronized KeyPair loadOrCreateHost(Path directory) throws IOException, GeneralSecurityException {
        Files.createDirectories(directory);
        try (var lock = FileChannel.open(directory.resolve("host.lock"),
            StandardOpenOption.CREATE, StandardOpenOption.WRITE); var ignored = lock.lock()) {
            Path path = directory.resolve("host.ini");
            var stored = readPrivate(path);
            if (stored != null) {
                return decode(IniFile.requireSection(stored, "host"));
            }

            KeyPair keys = generate();
            writePrivate(path, Map.of("host", encode(keys)), false);
            return keys;
        }
    }

    static KeyPair generate() throws GeneralSecurityException {
        return KeyPairGenerator.getInstance("Ed25519").generateKeyPair();
    }

    static Map<String, String> encode(KeyPair keys) {
        return new LinkedHashMap<>(Map.of("public_key", KeyAuthentication.publicKey(keys),
            "private_key", HEX.formatHex(keys.getPrivate().getEncoded())));
    }

    static KeyPair decode(Map<String, String> values) throws IOException, GeneralSecurityException {
        String publicKey = values.get("public_key");
        String privateKey = values.get("private_key");
        if (publicKey == null || privateKey == null) {
            throw new IOException("Incomplete PacketAuth private key file");
        }
        KeyFactory factory = KeyFactory.getInstance("Ed25519");
        var keys = new KeyPair(
            factory.generatePublic(new X509EncodedKeySpec(HEX.parseHex(publicKey))),
            factory.generatePrivate(new PKCS8EncodedKeySpec(HEX.parseHex(privateKey)))
        );
        var check = Signature.getInstance("Ed25519");
        check.initSign(keys.getPrivate());
        check.update(KEY_PAIR_CHECK);
        byte[] signature = check.sign();
        check.initVerify(keys.getPublic());
        check.update(KEY_PAIR_CHECK);
        if (!check.verify(signature)) {
            throw new GeneralSecurityException("PacketAuth private key does not match the stored public key");
        }
        return keys;
    }

    static Map<String, Map<String, String>> readPrivate(Path path) throws IOException {
        if (Files.notExists(path, LinkOption.NOFOLLOW_LINKS)) {
            return null;
        }
        if (!Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
            throw new IOException("Invalid PacketAuth private key file");
        }
        restrict(path);
        return IniFile.read(path);
    }

    static void writePrivate(Path path, Map<String, Map<String, String>> values, boolean replace) throws IOException {
        Files.createDirectories(path.getParent());
        boolean posix = path.getFileSystem().supportedFileAttributeViews().contains("posix");
        Path temporary = posix
            ? Files.createTempFile(path.getParent(), ".identity-", ".tmp",
                PosixFilePermissions.asFileAttribute(PRIVATE_PERMISSIONS))
            : Files.createTempFile(path.getParent(), ".identity-", ".tmp");
        try {
            if (!posix) {
                restrict(temporary);
            }
            IniFile.write(temporary, values);
            if (replace) {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } else {
                Files.move(temporary, path);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static void restrict(Path path) throws IOException {
        if (path.getFileSystem().supportedFileAttributeViews().contains("posix")) {
            Files.setPosixFilePermissions(path, PRIVATE_PERMISSIONS);
            return;
        }
        var view = Files.getFileAttributeView(path, AclFileAttributeView.class, LinkOption.NOFOLLOW_LINKS);
        if (view == null) {
            throw new IOException("Cannot protect the PacketAuth private key on this filesystem");
        }
        view.setAcl(List.of(AclEntry.newBuilder().setType(AclEntryType.ALLOW).setPrincipal(view.getOwner())
            .setPermissions(EnumSet.allOf(AclEntryPermission.class)).build()));
    }
}
