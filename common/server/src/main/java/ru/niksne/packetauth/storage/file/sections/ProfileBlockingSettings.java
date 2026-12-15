package ru.niksne.packetauth.storage.file.sections;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

public class ProfileBlockingSettings {
    public boolean enabled = false;
    @Nullable
    public String table_name = "packetauth_blocks";
}
