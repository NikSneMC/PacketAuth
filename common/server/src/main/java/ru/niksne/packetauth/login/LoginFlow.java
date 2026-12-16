package ru.niksne.packetauth.login;

import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.keys.KeyFiles;
import ru.niksne.packetauth.protocol.codec.PacketCodec.ProtocolVersionMismatch;
import ru.niksne.packetauth.protocol.packet.ChallengePacket;
import ru.niksne.packetauth.protocol.packet.HelloPacket;
import ru.niksne.packetauth.protocol.KeyAuthentication;
import ru.niksne.packetauth.protocol.packet.ProofPacket;
import ru.niksne.packetauth.storage.ManagerWrapper;
import ru.niksne.packetauth.storage.file.sections.KickSettings;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LoginFlow {
    private static final Logger LOGGER = Logger.getLogger("Packet Auth");
    private static final int MAX_QUEUED_TASKS = 256;
    private static final ThreadPoolExecutor AUTH_WORKER = new ThreadPoolExecutor(
        1, 1, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(MAX_QUEUED_TASKS),
        task -> {
            Thread thread = new Thread(task, "PacketAuth login");
            thread.setDaemon(true);
            return thread;
        }
    );

    static {
        AUTH_WORKER.allowCoreThreadTimeOut(true);
    }

    private static final byte[] EMPTY = new byte[0];
    private final KeyPair host;
    private final KickSettings kick = ManagerWrapper.getKickSettings();
    private final int timeoutSeconds = ManagerWrapper.getLoginSettings().verificationTimeoutSeconds();

    public LoginFlow() {
        try {
            host = KeyFiles.loadOrCreateHost(ManagerWrapper.getDataFolder());
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("Could not load PacketAuth host identity", e);
        }
    }

    public CompletableFuture<LoginCheckerAction> authenticate(String profileName, Query query) {
        return authenticate(profileName, query, AUTH_WORKER);
    }

    public CompletableFuture<LoginCheckerAction> authenticate(String profileName, Query query, Executor challengeExecutor) {
        var verdict = new CompletableFuture<LoginCheckerAction>();
        verdict.completeOnTimeout(new LoginCheckerAction.Kick(kick.timedOut()),
            timeoutSeconds, TimeUnit.SECONDS);

        try {
            exchange(profileName, query, verdict, challengeExecutor).whenComplete((action, failure) -> {
                if (failure == null) {
                    verdict.complete(action);
                } else if (!verdict.isDone()) {
                    verdict.complete(failureVerdict(failure));
                }
            });
        } catch (RuntimeException e) {
            verdict.complete(failureVerdict(e));
        }
        return verdict;
    }

    private CompletableFuture<LoginCheckerAction> exchange(String profileName, Query query,
                                                            CompletableFuture<LoginCheckerAction> verdict,
                                                            Executor challengeExecutor) {
        return request(query, Channel.hello, EMPTY, verdict).thenComposeAsync(response -> {
            if (verdict.isDone()) {
                return verdict;
            }
            if (response == null) {
                return CompletableFuture.completedFuture(new LoginCheckerAction.Kick(kick.protocolRequired()));
            }
            HelloPacket hello = HelloPacket.CODEC.decode(response);
            ChallengePacket challenge = KeyAuthentication.challenge(host, hello);
            return request(query, Channel.challenge, ChallengePacket.CODEC.encode(challenge), verdict).thenApplyAsync(proof -> {
                if (verdict.isDone()) {
                    return verdict.join();
                }
                if (proof == null || !KeyAuthentication.verifyProof(hello, challenge, ProofPacket.CODEC.decode(proof))) {
                    return new LoginCheckerAction.Kick(kick.keyVerificationFailed());
                }
                try {
                    return verdict.isDone() ? verdict.join() : check(profileName, hello.publicKey());
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }, AUTH_WORKER);
        }, challengeExecutor);
    }

    private static CompletableFuture<byte[]> request(Query query, String channel, byte[] payload,
        CompletableFuture<LoginCheckerAction> verdict) {
        var response = query.send(channel, payload);
        verdict.whenComplete((action, failure) -> response.cancel(false));
        return response;
    }

    private LoginCheckerAction failureVerdict(Throwable failure) {
        Throwable cause = failure instanceof CompletionException ? failure.getCause() : failure;
        if (cause instanceof ProtocolVersionMismatch) {
            return new LoginCheckerAction.Kick(kick.protocolRequired());
        }
        if (!(cause instanceof IllegalArgumentException || cause instanceof RejectedExecutionException)) {
            LOGGER.log(Level.WARNING, "Could not complete PacketAuth login verification", cause);
        }
        return new LoginCheckerAction.Kick(kick.verificationFailed());
    }

    @FunctionalInterface
    public interface Query {
        CompletableFuture<byte[]> send(String channel, byte[] payload);
    }

    private LoginCheckerAction check(String name, String publicKey) throws IOException {
        var config = ManagerWrapper.getConfigStorage();
        var keys = ManagerWrapper.getKeyRegistry();
        if (config.profile_blocking.enabled) {
            String reason = keys.blockReason(name);
            if (reason != null) {
                return new LoginCheckerAction.Kick(kick.blockedProfile(name, reason));
            }
        }

        String enrolledName = keys.profileFor(publicKey);
        if (name.equals(enrolledName)) {
            return new LoginCheckerAction.Pass();
        }
        if (enrolledName == null && config.key_enrollment.first_login
            && name.matches("[A-Za-z0-9_]{1,16}") && keys.enrollFirst(name, publicKey)) {
            LOGGER.info(() -> "PacketAuth enrolled the first public key for " + name);
            return new LoginCheckerAction.Pass();
        }
        return new LoginCheckerAction.Kick(kick.authorizationFailed());
    }
}
