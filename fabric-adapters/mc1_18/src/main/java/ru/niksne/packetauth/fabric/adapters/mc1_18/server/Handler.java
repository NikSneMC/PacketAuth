package ru.niksne.packetauth.fabric.adapters.mc1_18.server;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerLoginConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerLoginNetworking;
import net.minecraft.server.network.ServerLoginNetworkHandler;
import net.minecraft.util.Identifier;
import ru.niksne.packetauth.Channel;
import ru.niksne.packetauth.login.LoginCheckerAction;
import ru.niksne.packetauth.login.LoginFlow;
import ru.niksne.packetauth.login.QueryResponses;
import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.storage.ManagerWrapper;
import ru.niksne.packetauth.fabric.adapters.mc1_18.server.mixin.LoginProfileAccessor;

import java.util.Objects;

final class Handler {
    private final LoginFlow login = new LoginFlow();
    private final QueryResponses<ServerLoginNetworkHandler> replies = new QueryResponses<>();

    Handler() {
        registerResponse(Channel.hello);
        registerResponse(Channel.challenge);

        ServerLoginConnectionEvents.QUERY_START.register((handler, server, sender, synchronizer) -> {
            GameProfile profile = ((LoginProfileAccessor) handler).packetauth$getProfile();
            if (profile == null) {
                handler.disconnect(KickText.render(ManagerWrapper.getKickSettings().profileUnavailable()));
                return;
            }

            var verdict = login.authenticate(profile.getName(), (channel, payload) ->
                server.submit(() -> {
                    var response = replies.expect(handler, channel);
                    try {
                        var buffer = PacketByteBufs.create();
                        buffer.writeBytes(payload);
                        sender.sendPacket(Identifier.tryParse(channel), buffer);
                    } catch (RuntimeException e) {
                        replies.close(handler);
                        throw e;
                    }
                    return response;
                }).thenCompose(response -> response));

            synchronizer.waitFor(verdict.handleAsync((action, failure) -> {
                replies.close(handler);
                if (action instanceof LoginCheckerAction.Kick kick) {
                    handler.disconnect(KickText.render(kick.message()));
                } else if (!(action instanceof LoginCheckerAction.Pass)) {
                    handler.disconnect(KickText.render(ManagerWrapper.getKickSettings().verificationFailed()));
                }
                return null;
            }, server));
        });
        ServerLoginConnectionEvents.DISCONNECT.register((handler, server) -> replies.close(handler));
    }

    private void registerResponse(String channel) {
        ServerLoginNetworking.registerGlobalReceiver(Objects.requireNonNull(Identifier.tryParse(channel)),
            (server, handler, understood, buffer, synchronizer, sender) -> {
                byte[] payload = null;
                if (understood && buffer.readableBytes() <= Protocol.MAX_PACKET_BYTES) {
                    payload = new byte[buffer.readableBytes()];
                    buffer.readBytes(payload);
                }
                replies.receive(handler, channel, payload);
            });
    }
}
