package ru.niksne.packetauth.fabric.adapters.mc1_18.server;

import net.minecraft.text.Text;
import ru.niksne.packetauth.login.KickMessage;

final class KickText {
    private KickText() {}

    static Text render(KickMessage message) {
        return Text.of(message.text().replace("&", "§"));
    }
}
