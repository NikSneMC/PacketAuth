package ru.niksne.packetauth.fabric.adapters.mc1_18.server;

import net.fabricmc.api.DedicatedServerModInitializer;
import net.fabricmc.loader.api.FabricLoader;
import ru.niksne.packetauth.storage.ManagerWrapper;

import java.nio.file.Path;
import java.util.logging.Logger;

public final class PacketAuth implements DedicatedServerModInitializer {
    @Override
    public void onInitializeServer() {
        Path dataDir = FabricLoader.getInstance().getConfigDir().resolve("PacketAuth");

        ManagerWrapper.init(dataDir);

        new Handler();
    }
}