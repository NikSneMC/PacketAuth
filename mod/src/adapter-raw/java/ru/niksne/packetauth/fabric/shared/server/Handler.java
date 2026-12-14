package ru.niksne.packetauth.fabric.shared.server;

import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import ru.niksne.packetauth.login.LoginCheckerAction;
import ru.niksne.packetauth.login.LoginFlow;
import ru.niksne.packetauth.login.LoginPreparation;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.TimeUnit;

final class Handler {
    private static final Identifier AUTH = new Identifier("packetauth", "auth");
    private static final Identifier TOKEN = new Identifier("packetauth", "token");

    private final Set<String> outdated = new HashSet<>();
    private final Set<String> verified = new HashSet<>();

    Handler() {
        ServerPlayNetworking.registerGlobalReceiver(AUTH, (server, player, handler, buffer, sender) -> {
            byte[] message = new byte[buffer.readableBytes()];
            buffer.readBytes(message);
            server.execute(() -> LoginFlow.verify(message, outdated, player.getName().getString(), verified));
        });

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            ServerPlayerEntity player = handler.getPlayer();
            String name = player.getName().getString();
            LoginPreparation preparation = LoginFlow.prepare(outdated, name, PlayerLatency.get(handler));
            var executor = preparation.service();
            try {
                executor.schedule(() -> server.execute(() -> check(player, name)),
                    preparation.delay(), TimeUnit.MILLISECONDS);
            } finally {
                executor.shutdown();
            }
        });
    }

    private void check(ServerPlayerEntity player, String name) {
        try {
            if (player.isDisconnected()) {
                return;
            }
            LoginCheckerAction action = LoginFlow.check(outdated, name, verified);
            if (action instanceof LoginCheckerAction.Kick verdict) {
                player.networkHandler.disconnect(Text.of(verdict.reason().replace("&", "§")));
            } else if (action instanceof LoginCheckerAction.SendToken verdict) {
                PacketByteBuf buffer = PacketByteBufs.create();
                buffer.writeBytes(verdict.token().getBytes(StandardCharsets.UTF_8));
                ServerPlayNetworking.send(player, TOKEN, buffer);
            } else {
                verified.remove(name);
            }
        } finally {
            outdated.remove(name);
        }
    }
}
