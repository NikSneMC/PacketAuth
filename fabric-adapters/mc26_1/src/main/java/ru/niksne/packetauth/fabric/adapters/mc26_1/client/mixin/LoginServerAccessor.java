package ru.niksne.packetauth.fabric.adapters.mc26_1.client.mixin;

import net.minecraft.client.multiplayer.ClientHandshakePacketListenerImpl;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.network.Connection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@SuppressWarnings("UnusedMixin")
@Mixin(ClientHandshakePacketListenerImpl.class)
public interface LoginServerAccessor {
    @Accessor("serverData")
    ServerData packetauth$getServer();

    @Accessor("connection")
    Connection packetauth$getConnection();
}
