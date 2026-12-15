package ru.niksne.packetauth.fabric.adapters.mc1_20_2.server;

import net.minecraft.text.Text;
import ru.niksne.packetauth.login.KickMessage;

final class KickText {
    private KickText() {}

    static Text render(KickMessage message) {
        return message.translationKey() == null ? Text.of(message.text().replace("&", "§"))
            : Text.translatableWithFallback(message.translationKey(), message.fallback(), message.arguments().toArray());
    }
}
