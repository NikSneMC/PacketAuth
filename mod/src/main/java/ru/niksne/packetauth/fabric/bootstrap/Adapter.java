package ru.niksne.packetauth.fabric.bootstrap;

import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Objects;
import java.util.Properties;

final class Adapter {
    private static final Properties PACKAGES = loadProperties("packetauth-adapters.properties");

    final String packageName;

    private Adapter(String packageName) {
        this.packageName = packageName;
    }

    static Adapter current() {
        String version = FabricLoader.getInstance().getModContainer("minecraft")
            .orElseThrow().getMetadata().getVersion().getFriendlyString();
        String packageName = PACKAGES.getProperty(version);
        if (packageName == null) {
            throw new IllegalStateException("Unsupported Minecraft version " + version);
        }
        return new Adapter(packageName);
    }

    static Properties loadProperties(String fileName) {
        var properties = new Properties();
        try (var resource = Objects.requireNonNull(Adapter.class.getResourceAsStream("/" + fileName), fileName)) {
            properties.load(resource);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + fileName, e);
        }
        return properties;
    }

    <T> T initializer(String side, Class<T> type) {
        String className = packageName + "." + side + ".PacketAuth";
        try {
            return Class.forName(className).asSubclass(type).getConstructor().newInstance();
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("Could not initialize " + className, e);
        }
    }
}
