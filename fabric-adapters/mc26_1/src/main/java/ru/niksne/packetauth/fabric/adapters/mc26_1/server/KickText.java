package ru.niksne.packetauth.fabric.adapters.mc26_1.server;

import net.minecraft.network.chat.Component;
import ru.niksne.packetauth.login.KickMessage;

final class KickText {
    private KickText() {}

    static Component render(KickMessage message) {
        return message.translationKey() == null ? Component.literal(message.text().replace("&", "§"))
            : Component.translatableWithFallback(message.translationKey(), message.fallback(), message.arguments().toArray());
    }
}
