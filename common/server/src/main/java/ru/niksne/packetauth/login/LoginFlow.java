package ru.niksne.packetauth.login;

import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.keys.KeyFiles;
import ru.niksne.packetauth.keys.KeyRegistry;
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
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.logging.Level;
import java.util.logging.Logger;

public final class LoginFlow {
    private static final Logger LOGGER = Logger.getLogger("Packet Auth");
    private static final byte[] EMPTY = new byte[0];
    private final ThreadPoolExecutor authWorker;
    private final KeyPair host;
    private final KeyRegistry keys;
    private final KickSettings kick = ManagerWrapper.getKickSettings();
    private final int timeoutSeconds = ManagerWrapper.getLoginSettings().verificationTimeoutSeconds();

    public LoginFlow() {
        this(ManagerWrapper.getKeyRegistry());
    }

    LoginFlow(KeyRegistry keys) {
        this.keys = keys;
        var settings = ManagerWrapper.getAdvancedSettings();
        int threads = settings.loginWorkerThreads();
        authWorker = new ThreadPoolExecutor(threads, threads, settings.loginWorkerIdleSeconds(), TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(settings.loginQueueCapacity()), task -> {
                Thread thread = new Thread(task, "PacketAuth login");
                thread.setDaemon(true);
                return thread;
            });
        authWorker.allowCoreThreadTimeOut(true);
        try {
            host = KeyFiles.loadOrCreateHost(ManagerWrapper.getDataFolder());
        } catch (IOException | GeneralSecurityException e) {
            throw new IllegalStateException("Could not load PacketAuth host identity", e);
        }
    }

    public CompletableFuture<LoginCheckerAction> authenticate(String profileName, Query query) {
        return authenticate(profileName, query, authWorker);
    }

    public CompletableFuture<LoginCheckerAction> authenticate(String profileName, Query query, Executor challengeExecutor) {
        var attempt = new Attempt(timeoutSeconds, new LoginCheckerAction.Kick(kick.timedOut()));

        try {
            exchange(profileName, query, attempt, challengeExecutor).whenComplete((action, failure) -> {
                if (failure == null) {
                    attempt.finish(action);
                } else if (!attempt.verdict.isDone()) {
                    attempt.finish(failureVerdict(failure));
                }
            });
        } catch (RuntimeException e) {
            attempt.finish(failureVerdict(e));
        }
        return attempt.verdict;
    }

    private CompletableFuture<LoginCheckerAction> exchange(String profileName, Query query,
                                                            Attempt attempt,
                                                            Executor challengeExecutor) {
        var verdict = attempt.verdict;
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
                    return verdict.isDone() ? verdict.join() : check(profileName, hello.publicKey(), attempt);
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }, authWorker);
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

    private LoginCheckerAction check(String name, String publicKey, Attempt attempt) throws IOException {
        var config = ManagerWrapper.getConfigStorage();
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
            && name.matches("[A-Za-z0-9_]{1,16}") && keys.enrollFirst(name, publicKey, attempt::beginCommit)) {
            LOGGER.info(() -> "PacketAuth enrolled the first public key for " + name);
            return new LoginCheckerAction.Pass();
        }
        return new LoginCheckerAction.Kick(kick.authorizationFailed());
    }

    private static final class Attempt {
        private enum State { VERIFYING, COMMITTING, FINISHED }

        private final CompletableFuture<LoginCheckerAction> verdict = new CompletableFuture<>();
        private final AtomicReference<State> state = new AtomicReference<>(State.VERIFYING);
        private final long deadline;
        private final LoginCheckerAction timeout;

        private Attempt(int seconds, LoginCheckerAction timeout) {
            this.timeout = timeout;
            deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
            var timer = new CompletableFuture<Void>();
            timer.completeOnTimeout(null, seconds, TimeUnit.SECONDS).thenRun(this::expire);
            verdict.whenComplete((action, failure) -> timer.cancel(false));
        }

        private boolean beginCommit() {
            if (verdict.isDone() || !state.compareAndSet(State.VERIFYING, State.COMMITTING)) {
                return false;
            }
            if (pastDeadline()) {
                state.set(State.FINISHED);
                verdict.complete(timeout);
                return false;
            }
            return true;
        }

        private void expire() {
            if (state.compareAndSet(State.VERIFYING, State.FINISHED)) {
                verdict.complete(timeout);
            }
        }

        private void finish(LoginCheckerAction action) {
            State previous = state.getAndSet(State.FINISHED);
            if (previous != State.FINISHED) {
                verdict.complete(previous == State.VERIFYING && pastDeadline() ? timeout : action);
            }
        }

        private boolean pastDeadline() {
            return System.nanoTime() - deadline >= 0;
        }
    }
}
