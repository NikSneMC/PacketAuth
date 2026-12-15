package ru.niksne.packetauth.login;

import java.util.List;

public record KickMessage(String text, String translationKey, List<String> arguments) {
    public KickMessage(String text) {
        this(text, null, List.of());
    }

    public static KickMessage translated(String text, String key, String... arguments) {
        return new KickMessage(text, "packetauth.kick." + key, List.of(arguments));
    }

    public String fallback() {
        return text.replace('&', '§').replace("%", "%%");
    }
}
