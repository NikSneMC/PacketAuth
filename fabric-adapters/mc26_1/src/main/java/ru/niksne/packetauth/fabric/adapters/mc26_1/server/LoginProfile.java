package ru.niksne.packetauth.fabric.adapters.mc26_1.server;

import com.mojang.authlib.GameProfile;

public interface LoginProfile {
    GameProfile packetauth$getProfile();
}
