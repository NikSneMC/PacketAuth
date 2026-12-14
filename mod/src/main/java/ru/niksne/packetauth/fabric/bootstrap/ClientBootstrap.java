package ru.niksne.packetauth.fabric.bootstrap;

import net.fabricmc.api.ClientModInitializer;

public final class ClientBootstrap implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Adapter.current().initializer("client", ClientModInitializer.class).onInitializeClient();
    }
}
