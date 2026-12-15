package ru.niksne.packetauth.keys;

import java.io.IOException;

public interface KeyRegistry {
    String profileFor(String publicKey) throws IOException;
    boolean enrollFirst(String profile, String publicKey) throws IOException;
    String blockReason(String profile) throws IOException;
}
