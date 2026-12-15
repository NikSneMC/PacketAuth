package ru.niksne.packetauth.fabric.adapters.mc26_1.payload;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;

import java.util.function.Function;

final class PayloadCodecs {
    private PayloadCodecs() {}

    static <T, P> StreamCodec<RegistryFriendlyByteBuf, P> of(
        ru.niksne.packetauth.protocol.codec.PacketCodec<T> codec, Function<T, P> wrap, Function<P, T> unwrap
    ) {
        var bytes = new PayloadBytes<>(codec);
        return StreamCodec.<RegistryFriendlyByteBuf, T>of(bytes::write, bytes::read).map(wrap, unwrap);
    }
}
