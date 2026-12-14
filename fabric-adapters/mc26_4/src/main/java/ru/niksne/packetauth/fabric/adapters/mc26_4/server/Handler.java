package ru.niksne.packetauth.fabric.adapters.mc26_4.server;

import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import org.jetbrains.annotations.NotNull;
import ru.niksne.packetauth.fabric.adapters.mc26_4.payload.AuthPayload;
import ru.niksne.packetauth.fabric.adapters.mc26_4.payload.TokenPayload;
import ru.niksne.packetauth.login.LoginCheckerAction;
import ru.niksne.packetauth.login.LoginFlow;
import ru.niksne.packetauth.login.LoginPreparation;
import ru.niksne.packetauth.protocol.TokenPacket;

import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class Handler implements ServerPlayNetworking.PlayPayloadHandler<AuthPayload>, ServerPlayConnectionEvents.Join {
    @NotNull
    private final Set<String> outdated = new HashSet<>();
    @NotNull
    private final Set<String> verified = new HashSet<>();

    Handler() {
        PayloadTypeRegistry.serverboundPlay()
                .register(AuthPayload.ID, AuthPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay()
                .register(TokenPayload.ID, TokenPayload.CODEC);

        ServerPlayNetworking.registerGlobalReceiver(AuthPayload.ID, this);
        ServerPlayConnectionEvents.JOIN.register(this);
    }

    @Override
    public void receive(
        @NotNull
        AuthPayload payload,
        @NotNull
        ServerPlayNetworking.Context context
    ) {
        LoginFlow.verify(
            payload.packet(),
            outdated,
            context.player().getName().getString(),
            verified
        );
    }

    @Override
    public void onPlayReady(
        @NotNull
        ServerGamePacketListenerImpl handler,
        @NotNull
        PacketSender sender,
        @NotNull
        MinecraftServer server
    ) {
        ServerPlayer player = handler.getPlayer();
        LoginPreparation preparation = LoginFlow.prepare(
            outdated,
            player.getName().getString(),
            handler.latency()
        );

        try (ScheduledExecutorService service = preparation.service()) {
            service.schedule(
                () -> {
                    service.shutdown();
                    if (!player.hasDisconnected()) {
                        LoginCheckerAction action = LoginFlow.check(
                            outdated,
                            player.getName().getString(),
                            verified
                        );

                        switch (action) {
                            case LoginCheckerAction.Kick verdict ->
                                player.connection.disconnect(Component.literal(verdict.reason().replace("&", "§")));
                            case LoginCheckerAction.SendToken verdict ->
                                    ServerPlayNetworking.send(player, new TokenPayload(new TokenPacket(verdict.token())));
                            case LoginCheckerAction.Pass ignored -> verified.remove(player.getName().getString());
                        }
                    }
                    outdated.remove(player.getName().getString());
                }, preparation.delay(), TimeUnit.MILLISECONDS
            );
        }
    }
}
