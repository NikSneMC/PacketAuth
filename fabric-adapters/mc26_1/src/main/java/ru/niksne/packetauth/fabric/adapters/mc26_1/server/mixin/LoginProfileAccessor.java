package ru.niksne.packetauth.fabric.adapters.mc26_1.server.mixin;

import com.mojang.authlib.GameProfile;
import net.minecraft.server.network.ServerLoginPacketListenerImpl;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import ru.niksne.packetauth.fabric.adapters.mc26_1.server.LoginProfile;

@Mixin(ServerLoginPacketListenerImpl.class)
public abstract class LoginProfileAccessor implements LoginProfile {
    @Shadow(aliases = "resolvedUserProfile")
    private GameProfile authenticatedProfile;

    @Override
    public GameProfile packetauth$getProfile() {
        return authenticatedProfile;
    }
}
