package ru.niksne.packetauth.login;

import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class StorageParityTest {
    @TempDir
    Path directory;

    @ParameterizedTest
    @ValueSource(strings = {"file", "mariadb", "postgresql", "mysql"})
    void sameAuthorizationRulesAcrossBackends(String mode) throws Exception {
        boolean fileStorage = mode.equals("file");
        String port = System.getenv("PACKETAUTH_TEST_" + mode.toUpperCase(java.util.Locale.ROOT) + "_PORT");
        assumeTrue(fileStorage || port != null, "Set the database test port to run this backend");
        String password = System.getenv().getOrDefault("PACKETAUTH_TEST_DB_PASSWORD", "");
        String suffix = UUID.randomUUID().toString().replace("-", "");
        String keysTable = "keys_" + suffix;
        String blocksTable = "blocks_" + suffix;
        boolean mysql = mode.equals("mysql");
        String url = String.format("jdbc:%s://127.0.0.1:%s/packetauth", mysql ? "mariadb" : mode, port);
        var connectionOptions = new java.util.Properties();
        connectionOptions.setProperty("user", "packetauth");
        connectionOptions.setProperty("password", password);
        Path config = directory.resolve("config.ini");
        Files.writeString(config, """
            [key_enrollment]
            first_login = true
            [profile_blocking]
            enabled = true
            table_name = %s
            """.formatted(blocksTable));
        if (!fileStorage) {
            Files.writeString(config, """
                [storage]
                mode = %s
                host = 127.0.0.1
                port = %s
                database_name = packetauth
                user = packetauth
                password = %s
                keys_table = %s
                """.formatted(mode, port, password, keysTable), java.nio.file.StandardOpenOption.APPEND);
        }
        if (mysql) {
            String ca = System.getenv("PACKETAUTH_TEST_MYSQL_CA");
            assertNotNull(ca, "Set PACKETAUTH_TEST_MYSQL_CA when testing MySQL");
            assertTrue(Files.isRegularFile(Path.of(ca)), "MySQL CA certificate is missing");
            connectionOptions.setProperty("sslMode", "verify-ca");
            connectionOptions.setProperty("serverSslCert", ca);
            Files.writeString(config, """
                [storage.connection_properties]
                sslMode = verify-ca
                serverSslCert = %s
                """.formatted(ca), java.nio.file.StandardOpenOption.APPEND);
        }
        ManagerWrapper.init(directory);
        KeyRegistry firstRegistry = ManagerWrapper.getKeyRegistry();
        var storage = ManagerWrapper.getConfigStorage().storage;
        KeyRegistry secondRegistry = fileStorage ? new IniKeyRegistry(directory) : new DatabaseManager(storage, blocksTable);

        try {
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
                     var insert = connection.prepareStatement("INSERT INTO " + blocksTable + " (name, reason) VALUES (?, ?)")) {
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
        } finally {
            if (!fileStorage) {
                try (var connection = DriverManager.getConnection(url, connectionOptions);
                     var statement = connection.createStatement()) {
                    statement.execute("DROP TABLE IF EXISTS " + keysTable);
                    statement.execute("DROP TABLE IF EXISTS " + blocksTable);
                }
            }
        }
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
