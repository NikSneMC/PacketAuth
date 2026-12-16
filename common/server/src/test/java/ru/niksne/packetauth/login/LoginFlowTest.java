package ru.niksne.packetauth.login;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.keys.ClientAuthentication;
import ru.niksne.packetauth.keys.KeyRegistry;
import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.packet.ChallengePacket;
import ru.niksne.packetauth.protocol.packet.HelloPacket;
import ru.niksne.packetauth.protocol.packet.ProofPacket;
import ru.niksne.packetauth.storage.ManagerWrapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginFlowTest {
    @TempDir
    Path directory;
    private LoginFlow flow;

    @BeforeEach
    void configure() throws Exception {
        Path server = directory.resolve("server");
        Files.createDirectory(server);
        Files.writeString(server.resolve("config.ini"), "[key_enrollment]\nfirst_login = true\n");
        ManagerWrapper.init(server);
        flow = new LoginFlow();
    }

    @Test
    void proofIsBoundToOneExchange() throws Exception {
        var client = new ClientAuthentication(directory.resolve("client"));
        var proof = new AtomicReference<byte[]>();
        var first = client.begin("localhost");
        assertInstanceOf(LoginCheckerAction.Pass.class, login(flow, first, challenge -> {
            byte[] answer = ProofPacket.CODEC.encode(first.answer(challenge));
            proof.set(answer);
            return answer;
        }));

        var second = client.begin("localhost");
        assertEquals(first.hello().publicKey(), second.hello().publicKey());
        assertInstanceOf(LoginCheckerAction.Kick.class, login(flow, second, challenge -> proof.get()));
        assertInstanceOf(LoginCheckerAction.Pass.class, login(flow, second,
            challenge -> ProofPacket.CODEC.encode(second.answer(challenge))));
    }

    @Test
    void rejectsAnotherHostKeyAndRetainsOriginalPin() throws Exception {
        var client = new ClientAuthentication(directory.resolve("client"));
        var first = client.begin("localhost");
        assertInstanceOf(LoginCheckerAction.Pass.class, login(flow, first,
            challenge -> ProofPacket.CODEC.encode(first.answer(challenge))));

        Path other = directory.resolve("other-server");
        ManagerWrapper.init(other);
        var second = client.begin("localhost");
        var foreignChallenge = new AtomicReference<ChallengePacket>();
        var kick = assertInstanceOf(LoginCheckerAction.Kick.class, login(new LoginFlow(), second, challenge -> {
            foreignChallenge.set(challenge);
            return null;
        }));
        assertEquals(ManagerWrapper.getKickSettings().keyVerificationFailed(), kick.message());
        var failure = assertThrows(IllegalArgumentException.class, () -> second.answer(foreignChallenge.get()));
        assertTrue(failure.getMessage().contains("server key changed"));

        ManagerWrapper.init(directory.resolve("server"));
        assertInstanceOf(LoginCheckerAction.Pass.class, login(flow, second,
            challenge -> ProofPacket.CODEC.encode(second.answer(challenge))));
    }

    @Test
    void invalidPacketsFailClosedAtBothStages() throws Exception {
        var session = new ClientAuthentication(directory.resolve("client")).begin("localhost");
        byte[] hello = HelloPacket.CODEC.encode(session.hello());
        byte[] proof = ProofPacket.CODEC.encode(new ProofPacket("00".repeat(32), "00".repeat(64)));
        byte[] oversized = new byte[Protocol.MAX_PACKET_BYTES + 1];

        for (byte[] invalidHello : new byte[][]{new byte[1], oversized, proof}) {
            var verdict = flow.authenticate("Alice", (channel, payload) -> CompletableFuture.completedFuture(invalidHello));
            var kick = assertInstanceOf(LoginCheckerAction.Kick.class, await(verdict));
            assertEquals(ManagerWrapper.getKickSettings().verificationFailed(), kick.message());
        }
        for (byte[] invalidProof : new byte[][]{new byte[1], oversized, hello}) {
            assertInstanceOf(LoginCheckerAction.Kick.class, login(flow, session, challenge -> invalidProof));
        }
        assertNull(ManagerWrapper.getKeyRegistry().profileFor(session.hello().publicKey()));
    }

    @Test
    void disconnectKeepsOldRepliesOutOfNewLogin() throws Exception {
        var replies = new QueryResponses<Object>();
        var oldConnection = new Object();
        var newConnection = new Object();
        var oldSession = new ClientAuthentication(directory.resolve("old-client")).begin("localhost");
        byte[] oldHello = HelloPacket.CODEC.encode(oldSession.hello());
        var waitingForProof = new CompletableFuture<Void>();
        var oldVerdict = flow.authenticate("Alice", (channel, payload) -> {
            var response = replies.expect(oldConnection, channel);
            if (channel.equals(Channel.challenge)) {
                waitingForProof.complete(null);
            }
            return response;
        });
        replies.receive(oldConnection, Channel.hello, oldHello);
        await(waitingForProof);
        replies.close(oldConnection);
        assertInstanceOf(LoginCheckerAction.Kick.class, await(oldVerdict));
        assertNull(ManagerWrapper.getKeyRegistry().profileFor(oldSession.hello().publicKey()));
        var newVerdict = flow.authenticate("Alice", (channel, payload) -> replies.expect(newConnection, channel));
        replies.receive(oldConnection, Channel.hello, oldHello);
        assertFalse(newVerdict.isDone());
        replies.receive(newConnection, Channel.challenge, oldHello);
        assertFalse(newVerdict.isDone());
        replies.receive(newConnection, Channel.hello, null);
        assertInstanceOf(LoginCheckerAction.Kick.class, await(newVerdict));
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void timeoutCancelsPendingQueryAndFreesItsSlot(boolean answerHello) throws Exception {
        Path server = directory.resolve("server");
        Files.writeString(server.resolve("config.ini"), "[login]\nverification_timeout_seconds = 1\n");
        ManagerWrapper.init(server);
        var replies = new QueryResponses<Object>();
        var connection = new Object();
        var client = new ClientAuthentication(directory.resolve("client")).begin("localhost");
        var request = new CompletableFuture<CompletableFuture<byte[]>>();
        var verdict = new LoginFlow().authenticate("Alice", (channel, payload) -> {
            if (answerHello && channel.equals(Channel.hello)) {
                return CompletableFuture.completedFuture(HelloPacket.CODEC.encode(client.hello()));
            }
            var response = replies.expect(connection, channel);
            request.complete(response);
            return response;
        });
        var pending = await(request);
        var kick = assertInstanceOf(LoginCheckerAction.Kick.class, await(verdict));
        assertEquals(ManagerWrapper.getKickSettings().timedOut(), kick.message());
        assertThrows(java.util.concurrent.CancellationException.class, () -> await(pending));
        var next = replies.expect(connection, Channel.hello);
        replies.close(connection);
        assertNull(await(next));
    }

    private static LoginCheckerAction login(LoginFlow flow, ClientAuthentication.Session session, Answer answer)
        throws Exception {
        return await(authenticate(flow, session, answer));
    }

    @Test
    void advancedSettingsControlLoginParallelismAndQueueCapacity() throws Exception {
        Path server = directory.resolve("server");
        Files.writeString(server.resolve("config.ini"), """
            [advanced]
            login_worker_threads = 2
            login_queue_capacity = 1
            login_worker_idle_seconds = 5
            velocity_pending_login_seconds = 90
            """);
        ManagerWrapper.init(server);
        assertEquals(5, ManagerWrapper.getAdvancedSettings().loginWorkerIdleSeconds());
        assertEquals(90, ManagerWrapper.getAdvancedSettings().velocityPendingLoginSeconds());

        var configuredFlow = new LoginFlow();
        var client = new ClientAuthentication(directory.resolve("client")).begin("localhost");
        byte[] hello = HelloPacket.CODEC.encode(client.hello());
        var active = new CountDownLatch(2);
        var release = new CompletableFuture<Void>();
        LoginFlow.Query slowQuery = (channel, payload) -> {
            if (channel.equals(Channel.hello)) {
                return CompletableFuture.completedFuture(hello);
            }
            active.countDown();
            release.join();
            return CompletableFuture.completedFuture(null);
        };
        var first = configuredFlow.authenticate("Alice", slowQuery);
        var second = configuredFlow.authenticate("Bob", slowQuery);
        CompletableFuture<LoginCheckerAction> queued;
        try {
            assertTrue(active.await(5, TimeUnit.SECONDS));
            queued = configuredFlow.authenticate("Carol", (channel, payload) -> CompletableFuture.completedFuture(null));
            assertFalse(queued.isDone());
            var refused = configuredFlow.authenticate("Dave", (channel, payload) -> CompletableFuture.completedFuture(null));
            var kick = assertInstanceOf(LoginCheckerAction.Kick.class, await(refused));
            assertEquals(ManagerWrapper.getKickSettings().verificationFailed(), kick.message());
        } finally {
            release.complete(null);
        }
        assertInstanceOf(LoginCheckerAction.Kick.class, await(first));
        assertInstanceOf(LoginCheckerAction.Kick.class, await(second));
        var kick = assertInstanceOf(LoginCheckerAction.Kick.class, await(queued));
        assertEquals(ManagerWrapper.getKickSettings().protocolRequired(), kick.message());
    }

    @Test
    void timeoutWhileEnrollmentIsWaitingToCommitLeavesKeyUnauthorized() throws Exception {
        Path server = directory.resolve("server");
        Files.writeString(server.resolve("config.ini"),
            "[login]\nverification_timeout_seconds = 2\n[key_enrollment]\nfirst_login = true\n");
        ManagerWrapper.init(server);
        KeyRegistry registry = ManagerWrapper.getKeyRegistry();
        var atCommit = new CompletableFuture<Void>();
        var release = new CompletableFuture<Void>();
        var enrolled = new CompletableFuture<Boolean>();
        var slowRegistry = new KeyRegistry() {
            public String profileFor(String key) throws IOException {
                return registry.profileFor(key);
            }

            public String blockReason(String profile) throws IOException {
                return registry.blockReason(profile);
            }

            public boolean enrollFirst(String profile, String key, BooleanSupplier beginCommit) throws IOException {
                boolean written = registry.enrollFirst(profile, key, () -> {
                    atCommit.complete(null);
                    release.join();
                    return beginCommit.getAsBoolean();
                });
                enrolled.complete(written);
                return written;
            }
        };
        var client = new ClientAuthentication(directory.resolve("client")).begin("localhost");
        var verdict = authenticate(new LoginFlow(slowRegistry), client,
            challenge -> ProofPacket.CODEC.encode(client.answer(challenge)));
        try {
            await(atCommit);
            var kick = assertInstanceOf(LoginCheckerAction.Kick.class, await(verdict));
            assertEquals(ManagerWrapper.getKickSettings().timedOut(), kick.message());
        } finally {
            release.complete(null);
        }
        assertFalse(await(enrolled));
        assertNull(registry.profileFor(client.hello().publicKey()));
        try (var files = Files.list(server)) {
            assertTrue(files.noneMatch(file -> file.getFileName().toString().startsWith(".enrollment-")));
        }
    }

    private static CompletableFuture<LoginCheckerAction> authenticate(LoginFlow flow, ClientAuthentication.Session session,
        Answer answer) {
        return flow.authenticate("Alice", (channel, payload) -> {
            try {
                return CompletableFuture.completedFuture(switch (channel) {
                    case Channel.hello -> HelloPacket.CODEC.encode(session.hello());
                    case Channel.challenge -> answer.reply(ChallengePacket.CODEC.decode(payload));
                    default -> throw new AssertionError(channel);
                });
            } catch (Exception e) {
                return CompletableFuture.failedFuture(e);
            }
        });
    }

    static <T> T await(CompletableFuture<T> result) throws Exception {
        return result.get(5, TimeUnit.SECONDS);
    }

    @FunctionalInterface
    private interface Answer {
        byte[] reply(ChallengePacket challenge) throws Exception;
    }
}
