package ru.niksne.packetauth.fabric.adapters.mc1_21_6.server;

import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayNetworkHandler;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.jetbrains.annotations.NotNull;
import ru.niksne.packetauth.fabric.adapters.mc1_21_6.payload.AuthPayload;
import ru.niksne.packetauth.fabric.adapters.mc1_21_6.payload.TokenPayload;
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
        PayloadTypeRegistry.playC2S().register(AuthPayload.ID, AuthPayload.CODEC);
        PayloadTypeRegistry.playS2C().register(TokenPayload.ID, TokenPayload.CODEC);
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
        ServerPlayNetworkHandler handler,
        @NotNull
        PacketSender sender,
        @NotNull
        MinecraftServer server
    ) {
        ServerPlayerEntity player = handler.getPlayer();
        LoginPreparation preparation = LoginFlow.prepare(
            outdated,
            player.getName().getString(),
            handler.getLatency()
        );

        try (ScheduledExecutorService service = preparation.service()) {
            service.schedule(
                () -> {
                    service.shutdown();
                    if (!player.isDisconnected()) {
                        LoginCheckerAction action = LoginFlow.check(
                            outdated,
                            player.getName().getString(),
                            verified
                        );

                        switch (action) {
                            case LoginCheckerAction.Kick verdict ->
                                player.networkHandler.disconnect(Text.of(verdict.reason().replace("&", "§")));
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
