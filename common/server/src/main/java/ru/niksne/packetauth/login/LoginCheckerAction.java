package ru.niksne.packetauth.login;

import org.jetbrains.annotations.NotNull;

public sealed interface LoginCheckerAction {
    record Kick(
        @NotNull
        KickMessage message
    ) implements LoginCheckerAction {
        public String reason() {
            return message.text();
        }
    }

    record Pass() implements LoginCheckerAction {}
}