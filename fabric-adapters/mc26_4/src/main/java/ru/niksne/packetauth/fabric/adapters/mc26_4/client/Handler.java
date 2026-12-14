package ru.niksne.packetauth.fabric.adapters.mc26_4.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketSender;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;
import org.jetbrains.annotations.NotNull;
import ru.niksne.packetauth.fabric.adapters.mc26_4.payload.AuthPayload;
import ru.niksne.packetauth.fabric.adapters.mc26_4.payload.TokenPayload;
import ru.niksne.packetauth.protocol.AuthPacket;
import ru.niksne.packetauth.protocol.Protocol;
import ru.niksne.packetauth.storage.file.StorageManager;
import ru.niksne.packetauth.storage.file.TokenStorage;

import java.util.Objects;

public class Handler implements ClientPlayNetworking.PlayPayloadHandler<TokenPayload>, ClientPlayConnectionEvents.Join {
    Handler() {
        PayloadTypeRegistry.serverboundPlay()
                .register(AuthPayload.ID, AuthPayload.CODEC);
        PayloadTypeRegistry.clientboundPlay()
                .register(TokenPayload.ID, TokenPayload.CODEC);

        ClientPlayNetworking.registerGlobalReceiver(TokenPayload.ID, this);
        ClientPlayConnectionEvents.JOIN.register(this);
    }

    @Override
    public void receive(
        @NotNull
        TokenPayload payload,
        @NotNull
        ClientPlayNetworking.Context context
    ) {
        String ip = Objects.requireNonNull(context.client().getConnection())
            .getConnection().getRemoteAddress().toString();
        ip = String.format("%s%s", ip.substring(0, ip.indexOf("/")), ip.substring(ip.indexOf(":")));

        StorageManager<TokenStorage> tokenStorageManager = PacketAuth.getTokenStorageManager();
        tokenStorageManager.getStorage().saveTokenFor(ip, payload.packet().token());
        tokenStorageManager.saveStorage();
    }

    @Override
    public void onPlayReady(
        @NotNull
        ClientPacketListener handler,
        @NotNull
        PacketSender sender,
        @NotNull
        Minecraft client
    ) {
        String ip = handler.getConnection().getRemoteAddress().toString();
        ip = String.format("%s%s", ip.substring(0, ip.indexOf("/")), ip.substring(ip.indexOf(":")));
        String token = PacketAuth.getTokenStorage().getTokenFor(ip).replace(";", "");
        ClientPlayNetworking.send(new AuthPayload(new AuthPacket(Protocol.VERSION, token)));
    }
}
