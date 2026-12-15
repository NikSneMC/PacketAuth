package ru.niksne.packetauth.fabric.adapters.mc1_18.server.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.network.ServerLoginNetworkHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@SuppressWarnings("UnusedMixin")
@Mixin(ServerLoginNetworkHandler.class)
public interface LoginProfileAccessor {
    @Accessor("profile")
    GameProfile packetauth$getProfile();
}
