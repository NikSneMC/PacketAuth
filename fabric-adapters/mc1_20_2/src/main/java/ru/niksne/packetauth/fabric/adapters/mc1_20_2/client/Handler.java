package ru.niksne.packetauth.fabric.adapters.mc1_20_2.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.fabric.adapters.mc1_20_2.client.mixin.LoginServerAccessor;
import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.packet.ChallengePacket;
import ru.niksne.packetauth.protocol.packet.HelloPacket;
import ru.niksne.packetauth.protocol.packet.ProofPacket;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

final class Handler {
    Handler() {
        ClientLoginNetworking.registerGlobalReceiver(Objects.requireNonNull(Identifier.tryParse(Channel.hello)), (client, handler, buffer, callbacks) -> {
            if (buffer.isReadable()) {
                return CompletableFuture.completedFuture(null);
            }
            return client.submit(() -> {
                var login = (LoginServerAccessor) handler;
                var server = login.packetauth$getServer();
                var hello = PacketAuth.begin(handler, server == null ? null : server.address,
                    reason -> login.packetauth$getConnection().disconnect(Text.translatable(reason)));
                return hello == null ? null : encode(HelloPacket.CODEC.encode(hello));
            });
        });
        ClientLoginNetworking.registerGlobalReceiver(Objects.requireNonNull(Identifier.tryParse(Channel.challenge)), (client, handler, buffer, callbacks) -> {
            if (buffer.readableBytes() > Protocol.MAX_PACKET_BYTES) {
                return CompletableFuture.completedFuture(null);
            }
            byte[] data = new byte[buffer.readableBytes()];
            buffer.readBytes(data);
            return client.submit(() -> {
                try {
                    var proof = PacketAuth.answer(handler, ChallengePacket.CODEC.decode(data));
                    return proof == null ? null : encode(ProofPacket.CODEC.encode(proof));
                } catch (IllegalArgumentException e) {
                    return null;
                } finally {
                    PacketAuth.disconnect(handler);
                }
            });
        });
        ClientLoginConnectionEvents.DISCONNECT.register((handler, client) -> PacketAuth.disconnect(handler));
    }

    private static PacketByteBuf encode(byte[] bytes) {
        var buffer = PacketByteBufs.create();
        buffer.writeBytes(bytes);
        return buffer;
    }
}
