package ru.niksne.packetauth.velocity;

import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.LoginEvent;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import net.kyori.adventure.text.serializer.legacy.LegacyComponentSerializer;
import org.jetbrains.annotations.NotNull;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.login.LoginCheckerAction;
import ru.niksne.packetauth.login.LoginFlow;
import ru.niksne.packetauth.login.LoginPreparation;
import ru.niksne.packetauth.protocol.TokenPacket;
import ru.niksne.packetauth.protocol.TokenPacketCodec;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class Handler {
    @NotNull
    private final Set<@NotNull String> verified = new HashSet<>();
    @NotNull
    private final Set<@NotNull String> outdated = new HashSet<>();

    Handler(
        @NotNull
        ProxyServer proxy
    ) {
        proxy.getChannelRegistrar().register(MinecraftChannelIdentifier.from(Channel.c2s));
        proxy.getChannelRegistrar().register(MinecraftChannelIdentifier.from(Channel.s2c));
    }

    @Subscribe
    public void onPluginMessage(
        @NotNull
        PluginMessageEvent event
    ) {
        if (!event.getIdentifier().getId().equals(Channel.c2s)) {
            return;
        }

        event.setResult(PluginMessageEvent.ForwardResult.handled());

        if (!(event.getSource() instanceof Player player)) {
            return;
        }

        LoginFlow.verify(
            event.getData(),
            outdated,
            player.getUsername(),
            verified
        );
    }

    @Subscribe
    public void onLogin(
        @NotNull
        LoginEvent event
    ) {
        Player player = event.getPlayer();
        String playerName = player.getUsername();
        LoginPreparation preparation = LoginFlow.prepare(
            outdated,
            playerName,
            player.getPing()
        );

        ScheduledExecutorService service = preparation.service();

        try {
            service.schedule(() -> {
                if (player.isActive()) {
                    LoginCheckerAction action = LoginFlow.check(
                        outdated,
                        playerName,
                        verified
                    );

                    if (action instanceof LoginCheckerAction.Kick verdict) {
                        player.disconnect(
                            LegacyComponentSerializer.legacyAmpersand().deserialize(verdict.reason())
                        );
                    } else if (action instanceof LoginCheckerAction.SendToken verdict) {
                        player.sendPluginMessage(
                            MinecraftChannelIdentifier.from(Channel.s2c),
                            TokenPacketCodec.encode(new TokenPacket(verdict.token()))
                        );
                    } else if (action instanceof LoginCheckerAction.Pass) {
                        verified.remove(playerName);
                    }
                }
                outdated.remove(playerName);
            }, preparation.delay(), TimeUnit.MILLISECONDS);
        } finally {
            service.shutdown();
        }
    }
}
