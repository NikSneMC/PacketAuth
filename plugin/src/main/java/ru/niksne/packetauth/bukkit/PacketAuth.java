package ru.niksne.packetauth.bukkit;

import org.bukkit.plugin.java.JavaPlugin;
import ru.niksne.packetauth.storage.ManagerWrapper;

public final class PacketAuth extends JavaPlugin {
    @Override
    public void onEnable() {
        ManagerWrapper.init(getDataFolder().toPath());

        new LoginGate(this);
    }
}
