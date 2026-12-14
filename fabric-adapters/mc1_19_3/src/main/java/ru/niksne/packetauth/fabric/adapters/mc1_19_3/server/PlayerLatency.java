package ru.niksne.packetauth.fabric.adapters.mc1_19_3.server;

import net.minecraft.server.network.ServerPlayNetworkHandler;

final class PlayerLatency {
    private PlayerLatency() {
    }

    static int get(ServerPlayNetworkHandler handler) {
        return handler.getPlayer().pingMilliseconds;
    }
}
