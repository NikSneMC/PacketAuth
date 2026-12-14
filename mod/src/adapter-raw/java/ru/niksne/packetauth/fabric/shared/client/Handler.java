package ru.niksne.packetauth.fabric.shared.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;

import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;

final class Handler {
    private static final Identifier AUTH = new Identifier("packetauth", "auth");
    private static final Identifier TOKEN = new Identifier("packetauth", "token");

    Handler() {
        ClientPlayNetworking.registerGlobalReceiver(TOKEN, (client, handler, buffer, sender) -> {
            String address = addressKey(handler.getConnection().getAddress());
            String token = buffer.toString(StandardCharsets.UTF_8);
            client.execute(() -> {
                var storage = PacketAuth.getTokenStorageManager();
                storage.getStorage().saveTokenFor(address, token);
                storage.saveStorage();
            });
        });

        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            String address = addressKey(handler.getConnection().getAddress());
            String token = PacketAuth.getTokenStorage().getTokenFor(address).replace(";", "");
            PacketByteBuf buffer = PacketByteBufs.create();
            buffer.writeBytes(("1.6;" + token).getBytes(StandardCharsets.UTF_8));
            ClientPlayNetworking.send(AUTH, buffer);
        });
    }

    private static String addressKey(SocketAddress socketAddress) {
        if (socketAddress instanceof InetSocketAddress address) {
            return address.getHostString() + ":" + address.getPort();
        }
        return socketAddress.toString();
    }
}
