package ru.niksne.packetauth.protocol;

import org.jetbrains.annotations.NotNull;

public record TokenPacket(
    @NotNull
    String token
) {}