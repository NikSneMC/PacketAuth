package ru.niksne.packetauth.fabric.adapters.mc26_1.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientLoginConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientLoginNetworking;
import io.netty.buffer.Unpooled;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.fabric.adapters.mc26_1.client.mixin.LoginServerAccessor;
import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.protocol.packet.ChallengePacket;
import ru.niksne.packetauth.protocol.packet.HelloPacket;
import ru.niksne.packetauth.protocol.packet.ProofPacket;

import java.util.Objects;
import java.util.concurrent.CompletableFuture;

final class Handler {
    Handler() {
        ClientLoginNetworking.registerGlobalReceiver(Objects.requireNonNull(Identifier.tryParse(Channel.hello)), (client, handler, buffer, _) -> {
            if (buffer.isReadable()) {
                return CompletableFuture.completedFuture(null);
            }
            return client.submit(() -> {
                var login = (LoginServerAccessor) handler;
                var server = login.packetauth$getServer();
                var hello = PacketAuth.begin(handler, server == null ? null : server.ip,
                    reason -> login.packetauth$getConnection().disconnect(Component.translatable(reason)));
                return hello == null ? null : encode(HelloPacket.CODEC.encode(hello));
            });
        });
        ClientLoginNetworking.registerGlobalReceiver(Objects.requireNonNull(Identifier.tryParse(Channel.challenge)), (client, handler, buffer, _) -> {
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
        ClientLoginConnectionEvents.DISCONNECT.register((handler, _) -> PacketAuth.disconnect(handler));
    }

    private static FriendlyByteBuf encode(byte[] bytes) {
        var buffer = new FriendlyByteBuf(Unpooled.buffer());
        buffer.writeBytes(bytes);
        return buffer;
    }
}
