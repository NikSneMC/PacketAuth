package ru.niksne.packetauth.storage.file;

import ru.niksne.packetauth.storage.StorageType;
import ru.niksne.packetauth.storage.file.sections.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;
import java.util.Locale;
import java.util.Properties;
import java.util.stream.Collectors;

public final class ConfigStorage {
    private static final String SCHEMA_VERSION = "1";
    private static final String DEFAULT_RESOURCE = "/config/config.ini";
    private static final Map<String, String> DEFAULT_KICK = readDefaultKick();
    private static final String DEFAULT_LANGUAGE = "en_us";
    private static final Properties KICK_TRANSLATIONS = readKickTranslations();
    public final KickSettings kick;
    public final LoginSettings login;
    public final AdvancedSettings advanced;
    public final StorageSettings storage = new StorageSettings();
    public final ProfileBlockingSettings profile_blocking = new ProfileBlockingSettings();
    public final KeyEnrollmentSettings key_enrollment = new KeyEnrollmentSettings();

    private ConfigStorage(Map<String, String> kick, String language, LoginSettings login, AdvancedSettings advanced) {
        this.login = login;
        this.advanced = advanced;
        String locale = language.toLowerCase(Locale.ROOT).replace('-', '_');
        var translations = DEFAULT_KICK.entrySet().stream().collect(Collectors.toMap(Map.Entry::getKey, entry -> {
            String key = "." + entry.getKey();
            return KICK_TRANSLATIONS.getProperty(locale + key,
                KICK_TRANSLATIONS.getProperty(DEFAULT_LANGUAGE + key, entry.getValue()));
        }));
        this.kick = new KickSettings(kick, DEFAULT_KICK, translations,
            (key, text) -> KICK_TRANSLATIONS.stringPropertyNames().stream()
                .filter(name -> name.endsWith("." + key))
                .anyMatch(name -> text.equals(KICK_TRANSLATIONS.getProperty(name))));
    }

    private static InputStream openDefault() {
        var defaults = ConfigStorage.class.getResourceAsStream(DEFAULT_RESOURCE);
        if (defaults == null) {
            throw new IllegalStateException("Missing default PacketAuth config.ini");
        }
        return defaults;
    }

    private static Map<String, String> readDefaultKick() {
        try (var defaults = openDefault()) {
            var content = new String(defaults.readAllBytes(), StandardCharsets.UTF_8);
            return Map.copyOf(IniFile.requireSection(IniFile.readConfig(content, DEFAULT_RESOURCE), "kick"));
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read the default PacketAuth config.ini", e);
        }
    }

    private static Properties readKickTranslations() {
        String resource = "/packetauth-kick-translations.properties";
        var stream = ConfigStorage.class.getResourceAsStream(resource);
        if (stream == null) {
            throw new IllegalStateException("Missing PacketAuth kick translations " + resource);
        }
        try (var reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            var translations = new Properties();
            translations.load(reader);
            return translations;
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read PacketAuth kick translations", e);
        }
    }

    public static void createDefault(Path path) {
        if (Files.exists(path)) {
            return;
        }
        try (var defaults = openDefault()) {
            Files.createDirectories(path.getParent());
            Files.copy(defaults, path);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not create " + path, e);
        }
    }

    public static ConfigStorage load(Path path) {
        Map<String, Map<String, String>> sections;
        try {
            sections = IniFile.readConfig(path);
        } catch (IOException e) {
            throw new UncheckedIOException("Could not read " + path, e);
        }
        var settings = sections.getOrDefault("config", Map.of());
        String version = settings.getOrDefault("version", SCHEMA_VERSION);
        if (!SCHEMA_VERSION.equals(version)) {
            throw new IllegalArgumentException("Unsupported config.ini version. Expected version " + SCHEMA_VERSION);
        }
        var config = new ConfigStorage(sections.getOrDefault("kick", Map.of()),
            settings.getOrDefault("language", DEFAULT_LANGUAGE), loginSettings(sections),
            new AdvancedSettings(sections.getOrDefault("advanced", Map.of())));
        var enrollment = sections.getOrDefault("key_enrollment", Map.of());
        var blocking = sections.getOrDefault("profile_blocking", Map.of());
        var storage = sections.getOrDefault("storage", Map.of());

        config.key_enrollment.first_login = readBoolean(enrollment, "first_login");
        config.profile_blocking.enabled = readBoolean(blocking, "enabled");
        config.profile_blocking.table_name = blocking.getOrDefault("table_name", config.profile_blocking.table_name);
        config.storage.mode = StorageType.parse(storage.getOrDefault("mode", config.storage.mode.toString()));
        config.storage.host = storage.getOrDefault("host", config.storage.host);
        config.storage.port = readPort(storage.get("port"));
        config.storage.database_name = storage.getOrDefault("database_name", config.storage.database_name);
        config.storage.keys_table = storage.getOrDefault("keys_table", config.storage.keys_table);
        config.storage.user = storage.getOrDefault("user", config.storage.user);
        config.storage.password = storage.getOrDefault("password", config.storage.password);
        config.storage.connection_properties = Map.copyOf(sections.getOrDefault("storage.connection_properties", Map.of()));
        return config;
    }

    private static LoginSettings loginSettings(Map<String, Map<String, String>> sections) {
        String previous = sections.getOrDefault("handshake", Map.of()).getOrDefault("timeout_seconds", "10");
        String timeout = sections.getOrDefault("login", Map.of())
            .getOrDefault("verification_timeout_seconds", previous);
        return LoginSettings.parse(timeout);
    }

    private static boolean readBoolean(Map<String, String> section, String key) {
        String value = section.getOrDefault(key, "false");
        if ("true".equalsIgnoreCase(value)) {
            return true;
        }
        if ("false".equalsIgnoreCase(value)) {
            return false;
        }
        throw new IllegalArgumentException("Expected true or false for " + key + " in config.ini");
    }

    private static Integer readPort(String value) {
        if (value == null) {
            return null;
        }
        try {
            int port = Integer.parseInt(value);
            if (port >= 1 && port <= 65535) {
                return port;
            }
        } catch (NumberFormatException ignored) {
        }
        throw new IllegalArgumentException("Expected a port from 1 to 65535 for storage.port in config.ini");
    }
}
