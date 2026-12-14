package ru.niksne.packetauth.fabric.adapters.mc1_20_3.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.util.Identifier;
import ru.niksne.packetauth.protocol.AuthPacket;
import ru.niksne.packetauth.protocol.AuthPacketCodec;
import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.TokenPacket;
import ru.niksne.packetauth.protocol.TokenPacketCodec;
import java.net.InetSocketAddress;
import java.net.SocketAddress;
import java.nio.charset.StandardCharsets;

final class Handler {
    private static final Identifier AUTH = new Identifier("packetauth", "auth");
    private static final Identifier TOKEN = new Identifier("packetauth", "token");

    Handler() {
        ClientPlayNetworking.registerGlobalReceiver(TOKEN, (client, handler, buffer, sender) -> {
            String address = addressKey(handler.getConnection().getAddress());

            if (buffer.readableBytes() > AuthPacketCodec.MAX_PACKET_BYTES) {
                return;
            }
            byte[] data = new byte[buffer.readableBytes()];
            buffer.readBytes(data);

            TokenPacket packet;
            try {
                packet = TokenPacketCodec.decode(data);
            } catch (IllegalArgumentException e) {
                return;
            }
            String token = packet.token();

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
            buffer.writeBytes(AuthPacketCodec.encode(new AuthPacket(Protocol.VERSION, token)));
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
