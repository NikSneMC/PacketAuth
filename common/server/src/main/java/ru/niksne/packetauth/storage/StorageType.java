package ru.niksne.packetauth.storage;

import org.jetbrains.annotations.NotNull;

public enum StorageType {
    File("file"), MySQL("mysql"), MariaDB("mariadb"), PostgreSQL("postgresql");

    @NotNull
    private final String storageType;
    StorageType(
        @NotNull
        String storageType
    ) {
        this.storageType = storageType;
    }

    @NotNull
    public String toString(){
        return this.storageType;
    }

    public static StorageType parse(String name) {
        for (StorageType type : values()) {
            if (type.storageType.equalsIgnoreCase(name)) {
                return type;
            }
        }
        throw new IllegalArgumentException("Expected file, mysql, mariadb, or postgresql for storage.mode in config.ini");
    }
}
