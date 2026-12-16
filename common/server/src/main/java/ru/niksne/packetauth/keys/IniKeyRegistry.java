package ru.niksne.packetauth.keys;

import ru.niksne.packetauth.storage.file.IniFile;

import java.io.IOException;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.BooleanSupplier;

public final class IniKeyRegistry implements KeyRegistry {
    private final Path directory;

    public IniKeyRegistry(Path directory) {
        this.directory = directory;
    }

    @Override
    public String profileFor(String publicKey) throws IOException {
        return read("authorized-keys.ini", "keys").get(publicKey);
    }

    @Override
    public boolean enrollFirst(String profile, String publicKey, BooleanSupplier beginCommit) throws IOException {
        synchronized (IniKeyRegistry.class) {
            try (var lock = FileChannel.open(directory.resolve("authorized-keys.lock"),
                StandardOpenOption.CREATE, StandardOpenOption.WRITE); var ignored = lock.lock()) {
                var keys = read("authorized-keys.ini", "keys");
                if (keys.containsKey(publicKey) || keys.values().stream().anyMatch(profile::equalsIgnoreCase)) {
                    return profile.equals(keys.get(publicKey));
                }

                keys.put(publicKey, profile);
                Path temporary = Files.createTempFile(directory, ".enrollment-", ".tmp");
                try {
                    IniFile.write(temporary, Map.of("keys", keys));
                    if (!beginCommit.getAsBoolean()) {
                        return false;
                    }
                    Files.move(temporary, directory.resolve("authorized-keys.ini"),
                        StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } finally {
                    Files.deleteIfExists(temporary);
                }
                return true;
            }
        }
    }

    @Override
    public String blockReason(String profile) throws IOException {
        return read("blocked-profiles.ini", "profiles").entrySet().stream()
            .filter(entry -> profile.equalsIgnoreCase(entry.getKey()))
            .map(Map.Entry::getValue)
            .findFirst().orElse(null);
    }

    private Map<String, String> read(String file, String table) throws IOException {
        Path path = directory.resolve(file);
        return Files.notExists(path) ? new LinkedHashMap<>() : IniFile.requireSection(IniFile.read(path), table);
    }
}
