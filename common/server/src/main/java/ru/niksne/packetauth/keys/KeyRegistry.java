package ru.niksne.packetauth.keys;

import java.io.IOException;
import java.util.function.BooleanSupplier;

public interface KeyRegistry {
    String profileFor(String publicKey) throws IOException;
    default boolean enrollFirst(String profile, String publicKey) throws IOException {
        return enrollFirst(profile, publicKey, () -> true);
    }

    boolean enrollFirst(String profile, String publicKey, BooleanSupplier beginCommit) throws IOException;
    String blockReason(String profile) throws IOException;
}
