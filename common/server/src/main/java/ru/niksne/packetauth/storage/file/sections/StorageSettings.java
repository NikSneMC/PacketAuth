package ru.niksne.packetauth.storage.file.sections;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import ru.niksne.packetauth.storage.StorageType;

import java.util.Map;

public class StorageSettings {
    @NotNull
    public StorageType mode = StorageType.File;
    @Nullable
    public String host = "localhost";
    @Nullable
    public Integer port;
    @Nullable
    public String database_name = "PacketAuth";
    @Nullable
    public String keys_table = "packetauth_keys";
    @Nullable
    public String user = "PacketAuth";
    @Nullable
    public String password = "";
    public Map<String, String> connection_properties = Map.of();

}
