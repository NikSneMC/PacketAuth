package ru.niksne.packetauth.storage;

import ru.niksne.packetauth.keys.KeyRegistry;
import ru.niksne.packetauth.keys.IniKeyRegistry;
import ru.niksne.packetauth.storage.database.DatabaseManager;
import ru.niksne.packetauth.storage.file.ConfigStorage;
import ru.niksne.packetauth.storage.file.sections.AdvancedSettings;
import ru.niksne.packetauth.storage.file.sections.LoginSettings;
import ru.niksne.packetauth.storage.file.sections.KickSettings;

import java.nio.file.Path;

public final class ManagerWrapper {
    private static Path configPath;
    private static Path dataFolder;
    private static KeyRegistry keys;
    private static KickSettings kickSettings;
    private static LoginSettings loginSettings;
    private static AdvancedSettings advancedSettings;

    private ManagerWrapper() {}

    public static void init(Path directory) {
        dataFolder = directory;
        configPath = directory.resolve("config.ini");
        ConfigStorage.createDefault(configPath);
        ConfigStorage settings = getConfigStorage();
        kickSettings = settings.kick;
        loginSettings = settings.login;
        advancedSettings = settings.advanced;
        keys = settings.storage.mode == StorageType.File ? new IniKeyRegistry(directory)
            : new DatabaseManager(settings.storage, settings.profile_blocking.table_name);
    }

    public static ConfigStorage getConfigStorage() {
        return ConfigStorage.load(configPath);
    }

    public static KickSettings getKickSettings() {
        return kickSettings;
    }

    public static LoginSettings getLoginSettings() {
        return loginSettings;
    }

    public static AdvancedSettings getAdvancedSettings() {
        return advancedSettings;
    }

    public static Path getDataFolder() {
        return dataFolder;
    }

    public static KeyRegistry getKeyRegistry() {
        return keys;
    }
}
