package ru.niksne.packetauth.fabric.adapters.mc1_20_2.client.mixin;

import net.minecraft.client.network.ClientLoginNetworkHandler;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.network.ClientConnection;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@SuppressWarnings("UnusedMixin")
@Mixin(ClientLoginNetworkHandler.class)
public interface LoginServerAccessor {
    @Accessor("serverInfo")
    ServerInfo packetauth$getServer();

    @Accessor("connection")
    ClientConnection packetauth$getConnection();
}
