package ru.niksne.packetauth.fabric.bootstrap;

import net.fabricmc.api.DedicatedServerModInitializer;

public final class ServerBootstrap implements DedicatedServerModInitializer {
    @Override
    public void onInitializeServer() {
        Adapter.current().initializer("server", DedicatedServerModInitializer.class).onInitializeServer();
    }
}
