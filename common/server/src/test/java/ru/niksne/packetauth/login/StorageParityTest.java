package ru.niksne.packetauth.login;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.keys.ClientAuthentication;
import ru.niksne.packetauth.keys.IniKeyRegistry;
import ru.niksne.packetauth.keys.KeyRegistry;
import ru.niksne.packetauth.protocol.packet.ChallengePacket;
import ru.niksne.packetauth.protocol.packet.HelloPacket;
import ru.niksne.packetauth.protocol.packet.ProofPacket;
import ru.niksne.packetauth.storage.ManagerWrapper;
import ru.niksne.packetauth.storage.database.DatabaseManager;

import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.time.Duration;
import java.util.Properties;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;

class StorageParityTest {
    @TempDir
    Path directory;

    @Test
    void fileAuthorization() throws Exception {
        verifyAuthorization("file", null, 0, null);
    }

    @Tag("database")
    @ParameterizedTest
    @ValueSource(strings = {"mariadb", "postgresql", "mysql"})
    void databaseAuthorization(String mode) throws Exception {
        String image = switch (mode) {
            case "mariadb" -> "mariadb:latest";
            case "postgresql" -> "postgres:latest";
            case "mysql" -> "mysql:8.4";
            default -> throw new IllegalArgumentException(mode);
        };
        String prefix = switch (mode) {
            case "mariadb" -> "MARIADB";
            case "postgresql" -> "POSTGRES";
            case "mysql" -> "MYSQL";
            default -> throw new IllegalArgumentException(mode);
        };
        int port = mode.equals("postgresql") ? 5432 : 3306;
        String readiness = switch (mode) {
            case "mariadb" -> "mariadb --host=127.0.0.1 --user=packetauth --password=packetauth --execute='SELECT 1'";
            case "postgresql" -> "pg_isready --host=127.0.0.1 --username=packetauth --dbname=packetauth";
            case "mysql" -> "mysql --host=127.0.0.1 --user=packetauth --password=packetauth --execute='SELECT 1'";
            default -> throw new IllegalArgumentException(mode);
        };

        try (var database = new GenericContainer<>(image)
            .withEnv(prefix + (mode.equals("postgresql") ? "_DB" : "_DATABASE"), "packetauth")
            .withEnv(prefix + "_USER", "packetauth")
            .withEnv(prefix + "_PASSWORD", "packetauth")
            .withExposedPorts(port)
            .waitingFor(Wait.forSuccessfulCommand(readiness).withStartupTimeout(Duration.ofMinutes(2)))) {
            if (!mode.equals("postgresql")) {
                database.withEnv(prefix + "_RANDOM_ROOT_PASSWORD", "yes");
            }
            database.start();
            Path ca = null;
            if (mode.equals("mysql")) {
                ca = directory.resolve("mysql-ca.pem");
                database.copyFileFromContainer("/var/lib/mysql/ca.pem", ca.toString());
            }
            verifyAuthorization(mode, database.getHost(), database.getMappedPort(port), ca);
        }
    }

    private void verifyAuthorization(String mode, String host, int port, Path ca) throws Exception {
        boolean fileStorage = mode.equals("file");
        boolean mysql = mode.equals("mysql");
        String url = String.format("jdbc:%s://%s:%d/packetauth", mysql ? "mariadb" : mode, host, port);
        var connectionOptions = new Properties();
        connectionOptions.setProperty("user", "packetauth");
        connectionOptions.setProperty("password", "packetauth");
        Path config = directory.resolve("config.ini");
        Files.writeString(config, """
            [key_enrollment]
            first_login = true
            [profile_blocking]
            enabled = true
            """);
        if (!fileStorage) {
            Files.writeString(config, """
                [storage]
                mode = %s
                host = %s
                port = %s
                database_name = packetauth
                user = packetauth
                password = packetauth
                """.formatted(mode, host, port), java.nio.file.StandardOpenOption.APPEND);
        }
        if (mysql) {
            connectionOptions.setProperty("sslMode", "verify-ca");
            connectionOptions.setProperty("serverSslCert", ca.toString());
            Files.writeString(config, """
                [storage.connection_properties]
                sslMode = verify-ca
                serverSslCert = %s
                """.formatted(ca), java.nio.file.StandardOpenOption.APPEND);
        }
        ManagerWrapper.init(directory);
        KeyRegistry firstRegistry = ManagerWrapper.getKeyRegistry();
        var storage = ManagerWrapper.getConfigStorage().storage;
        KeyRegistry secondRegistry = fileStorage ? new IniKeyRegistry(directory) : new DatabaseManager(storage, "packetauth_blocks");

        var first = new ClientAuthentication(directory.resolve("client-one"));
        var second = new ClientAuthentication(directory.resolve("client-two"));
        String firstKey = first.begin("localhost").hello().publicKey();
        String secondKey = second.begin("localhost").hello().publicKey();
        firstRegistry.profileFor(firstKey);
        secondRegistry.profileFor(secondKey);
        assertFalse(firstRegistry.enrollFirst("Alice", firstKey, () -> false));
        assertNull(secondRegistry.profileFor(firstKey));
        raceEnrollment(firstRegistry, secondRegistry, firstKey, secondKey);

        ManagerWrapper.init(directory);
        var flow = new LoginFlow();
        boolean firstWon = "Alice".equals(ManagerWrapper.getKeyRegistry().profileFor(firstKey));
        var authorized = firstWon ? first : second;
        var unauthorized = firstWon ? second : first;
        assertInstanceOf(LoginCheckerAction.Pass.class, login(flow, authorized, "Alice"));
        var rejected = assertInstanceOf(LoginCheckerAction.Kick.class, login(flow, unauthorized, "Alice"));
        assertEquals(ManagerWrapper.getKickSettings().authorizationFailed(), rejected.message());

        if (fileStorage) {
            Files.writeString(directory.resolve("blocked-profiles.ini"), "[profiles]\nALICE = Test block\n");
        } else {
            try (var connection = DriverManager.getConnection(url, connectionOptions);
                 var insert = connection.prepareStatement("INSERT INTO packetauth_blocks (name, reason) VALUES (?, ?)")) {
                if (mysql) {
                    assertEquals("MySQL", connection.getMetaData().getDatabaseProductName());
                    try (var statement = connection.createStatement();
                         var tls = statement.executeQuery("SHOW STATUS LIKE 'Ssl_cipher'")) {
                        assertTrue(tls.next());
                        assertFalse(tls.getString(2).isBlank(), "Expected an encrypted MySQL connection");
                    }
                }
                insert.setString(1, "ALICE");
                insert.setString(2, "Test block");
                assertEquals(1, insert.executeUpdate());
            }
        }
        var blocked = assertInstanceOf(LoginCheckerAction.Kick.class, login(flow, authorized, "Alice"));
        assertEquals(ManagerWrapper.getKickSettings().blockedProfile("Alice", "Test block"), blocked.message());
    }

    private static void raceEnrollment(KeyRegistry first, KeyRegistry second, String firstKey, String secondKey)
        throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var left = executor.submit(enroll(first, firstKey, ready, start));
            var right = executor.submit(enroll(second, secondKey, ready, start));
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            boolean leftWon = left.get(5, TimeUnit.SECONDS);
            boolean rightWon = right.get(5, TimeUnit.SECONDS);
            assertNotEquals(leftWon, rightWon);
            assertEquals(leftWon ? "Alice" : null, first.profileFor(firstKey));
            assertEquals(rightWon ? "Alice" : null, second.profileFor(secondKey));
        } finally {
            executor.shutdownNow();
        }
    }

    private static Callable<Boolean> enroll(KeyRegistry registry, String key, CountDownLatch ready, CountDownLatch start) {
        return () -> {
            ready.countDown();
            if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Enrollment did not start");
            return registry.enrollFirst("Alice", key);
        };
    }

    private static LoginCheckerAction login(LoginFlow flow, ClientAuthentication client, String username) throws Exception {
        var session = client.begin("localhost");
        return LoginFlowTest.await(flow.authenticate(username, (channel, payload) -> {
            try {
                return CompletableFuture.completedFuture(switch (channel) {
                    case Channel.hello -> HelloPacket.CODEC.encode(session.hello());
                    case Channel.challenge -> ProofPacket.CODEC.encode(session.answer(ChallengePacket.CODEC.decode(payload)));
                    default -> throw new AssertionError(channel);
                });
            } catch (Exception e) {
                return CompletableFuture.failedFuture(e);
            }
        }));
    }
}
