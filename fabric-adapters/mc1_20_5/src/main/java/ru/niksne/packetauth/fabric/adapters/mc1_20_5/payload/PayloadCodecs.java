package ru.niksne.packetauth.fabric.adapters.mc1_20_5.payload;

import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;

import java.util.function.Function;

final class PayloadCodecs {
    private PayloadCodecs() {}

    static <T, P> PacketCodec<RegistryByteBuf, P> of(
        ru.niksne.packetauth.protocol.codec.PacketCodec<T> codec, Function<T, P> wrap, Function<P, T> unwrap
    ) {
        var bytes = new PayloadBytes<>(codec);
        return PacketCodec.<RegistryByteBuf, T>ofStatic(bytes::write, bytes::read).xmap(wrap, unwrap);
    }
}
