package ru.niksne.packetauth.velocity;

import com.velocitypowered.api.event.EventTask;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PreLoginEvent;
import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.proxy.LoginPhaseConnection;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import ru.niksne.packetauth.login.KickMessage;
import ru.niksne.packetauth.login.LoginCheckerAction;
import ru.niksne.packetauth.login.LoginFlow;
import ru.niksne.packetauth.storage.ManagerWrapper;

import java.net.InetSocketAddress;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

public final class Handler {
    private static final long DEFAULT_PENDING_LOGIN_LIFETIME_SECONDS = 60;
    private final KickMessage failed = ManagerWrapper.getKickSettings().verificationFailed();
    private final KickMessage messagingRequired = ManagerWrapper.getKickSettings().velocityMessagingRequired();
    private final LoginFlow login = new LoginFlow();
    private final long pendingLoginLifetimeSeconds = Math.max(DEFAULT_PENDING_LOGIN_LIFETIME_SECONDS,
        ManagerWrapper.getLoginSettings().verificationTimeoutSeconds() + 1L);
    private final Map<InetSocketAddress, Attempt> pending = new ConcurrentHashMap<>();

    @Subscribe
    public void onPreLogin(PreLoginEvent event) {
        if (!event.getResult().isAllowed()) {
            return;
        }
        if (!(event.getConnection() instanceof LoginPhaseConnection connection)) {
            event.setResult(PreLoginEvent.PreLoginComponentResult.denied(
                render(messagingRequired, event.getConnection().getProtocolVersion())));
            return;
        }

        InetSocketAddress address = connection.getRemoteAddress();
        String username = event.getUsername();
        var attempt = new Attempt(username, new CompletableFuture<>());
        if (pending.putIfAbsent(address, attempt) != null) {
            event.setResult(PreLoginEvent.PreLoginComponentResult.denied(render(failed, connection.getProtocolVersion())));
            return;
        }
        CompletableFuture.delayedExecutor(pendingLoginLifetimeSeconds, TimeUnit.SECONDS)
            .execute(() -> pending.remove(address, attempt));

        login.authenticate(username, (channel, payload) -> {
            var response = new CompletableFuture<byte[]>();
            connection.sendLoginPluginMessage(MinecraftChannelIdentifier.from(channel), payload, response::complete);
            return response;
        }, Runnable::run).whenComplete((action, failure) -> {
            if (failure == null) {
                attempt.verdict().complete(action);
            } else {
                attempt.verdict().completeExceptionally(failure);
            }
        });
    }

    @Subscribe
    public EventTask onLogin(LoginEvent event) {
        var player = event.getPlayer();
        var protocol = player.getProtocolVersion();
        InetSocketAddress address = player.getRemoteAddress();
        Attempt attempt = pending.get(address);
        if (attempt == null || !attempt.username().equals(player.getUsername())) {
            event.setResult(LoginEvent.ComponentResult.denied(render(failed, protocol)));
            return null;
        }
        return EventTask.withContinuation(continuation ->
            attempt.verdict().whenComplete((action, failure) -> {
                try {
                    if (action instanceof LoginCheckerAction.Kick kick) {
                        event.setResult(LoginEvent.ComponentResult.denied(
                            render(kick.message(), protocol)));
                    } else if (!(action instanceof LoginCheckerAction.Pass)) {
                        event.setResult(LoginEvent.ComponentResult.denied(render(failed, protocol)));
                    }
                } finally {
                    pending.remove(address, attempt);
                    continuation.resume();
                }
            }));
    }

    private static Component render(KickMessage message, ProtocolVersion protocol) {
        if (message.translationKey() == null || protocol.compareTo(ProtocolVersion.MINECRAFT_1_20_2) < 0) {
            return LegacyComponentSerializer.legacyAmpersand().deserialize(message.text());
        }
        return Component.translatable(message.translationKey())
            .fallback(message.fallback())
            .arguments(message.arguments().stream().map(Component::text).toList());
    }

    private record Attempt(String username, CompletableFuture<LoginCheckerAction> verdict) {}
}
