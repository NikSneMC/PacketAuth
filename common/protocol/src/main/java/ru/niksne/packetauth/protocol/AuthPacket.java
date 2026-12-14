package ru.niksne.packetauth.protocol;

import org.jetbrains.annotations.NotNull;

public record AuthPacket(
    int protocolVersion,
    @NotNull
    String token
) {}