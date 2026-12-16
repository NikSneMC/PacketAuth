package ru.niksne.packetauth.storage.database;

import ru.niksne.packetauth.keys.KeyRegistry;
import ru.niksne.packetauth.storage.StorageType;
import ru.niksne.packetauth.storage.file.sections.StorageSettings;

import java.io.IOException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.util.Locale;
import java.util.Properties;
import java.util.function.BooleanSupplier;

public final class DatabaseManager implements KeyRegistry {
    private static final int MAX_ENROLLMENT_ATTEMPTS = 3;
    private final Properties connectionOptions = new Properties();
    private final String jdbcUrl;
    private final String keysTable;
    private final String blocksTable;
    private boolean initialized;

    public DatabaseManager(StorageSettings settings, String blocksTable) {
        this.keysTable = identifier(settings.keys_table);
        this.blocksTable = identifier(blocksTable);
        boolean postgres = settings.mode == StorageType.PostgreSQL;
        jdbcUrl = String.format("jdbc:%s://%s:%d/%s", postgres ? "postgresql" : "mariadb",
            settings.host, settings.port == null ? (postgres ? 5432 : 3306) : settings.port, settings.database_name);
        connectionOptions.setProperty("connectTimeout", postgres ? "3" : "3000");
        connectionOptions.setProperty("socketTimeout", postgres ? "5" : "5000");
        connectionOptions.putAll(settings.connection_properties);
        connectionOptions.setProperty("user", settings.user);
        connectionOptions.setProperty("password", settings.password);
        try {
            Class.forName(postgres ? "org.postgresql.Driver" : "org.mariadb.jdbc.Driver");
        } catch (ClassNotFoundException e) {
            throw new IllegalStateException("PacketAuth JDBC driver is unavailable", e);
        }
    }

    private synchronized Connection connect() throws SQLException {
        Connection connection = DriverManager.getConnection(jdbcUrl, connectionOptions);
        if (!initialized) {
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE IF NOT EXISTS " + keysTable
                    + " (public_key VARCHAR(88) PRIMARY KEY, profile VARCHAR(16) NOT NULL,"
                    + " first_profile VARCHAR(16) UNIQUE)");
                statement.execute("CREATE TABLE IF NOT EXISTS " + blocksTable
                    + " (name VARCHAR(16) PRIMARY KEY, reason VARCHAR(4096) NOT NULL)");
                initialized = true;
            } catch (SQLException e) {
                try {
                    connection.close();
                } catch (SQLException closeError) {
                    e.addSuppressed(closeError);
                }
                throw e;
            }
        }
        return connection;
    }

    @Override
    public String profileFor(String publicKey) throws IOException {
        return find("SELECT profile FROM " + keysTable + " WHERE public_key = ?", publicKey);
    }

    @Override
    public boolean enrollFirst(String profile, String publicKey, BooleanSupplier beginCommit) throws IOException {
        String normalized = profile.toLowerCase(Locale.ROOT);
        String sql = "INSERT INTO " + keysTable + " (public_key, profile, first_profile)"
            + " SELECT ?, ?, ? WHERE NOT EXISTS (SELECT 1 FROM " + keysTable + " WHERE LOWER(profile) = ?)";
        for (int attempt = 1; ; attempt++) {
            boolean committing = false;
            try (var connection = connect(); var statement = connection.prepareStatement(sql)) {
                connection.setAutoCommit(false);
                statement.setString(1, publicKey);
                statement.setString(2, profile);
                statement.setString(3, normalized);
                statement.setString(4, normalized);
                if (statement.executeUpdate() == 0) {
                    connection.rollback();
                    return profile.equals(profileFor(publicKey));
                }
                committing = beginCommit.getAsBoolean();
                if (!committing) {
                    connection.rollback();
                    return false;
                }
                connection.commit();
                return true;
            } catch (SQLException e) {
                if ("23505".equals(e.getSQLState()) || e.getErrorCode() == 1062) {
                    return profile.equals(profileFor(publicKey));
                }
                if (committing || !"40001".equals(e.getSQLState()) || attempt == MAX_ENROLLMENT_ATTEMPTS) {
                    throw new IOException("Could not enroll PacketAuth public key", e);
                }
            }
        }
    }

    @Override
    public String blockReason(String profile) throws IOException {
        return find("SELECT reason FROM " + blocksTable + " WHERE LOWER(name) = ?", profile.toLowerCase(Locale.ROOT));
    }

    private String find(String sql, String value) throws IOException {
        try (var connection = connect(); var statement = connection.prepareStatement(sql)) {
            statement.setString(1, value);
            try (var rows = statement.executeQuery()) {
                return rows.next() ? rows.getString(1) : null;
            }
        } catch (SQLException e) {
            throw new IOException("Could not read PacketAuth database", e);
        }
    }

    private static String identifier(String name) {
        if (name == null || !name.matches("[a-z][a-z0-9_]{0,62}")) {
            throw new IllegalArgumentException("Invalid PacketAuth database table name");
        }
        return name;
    }
}
