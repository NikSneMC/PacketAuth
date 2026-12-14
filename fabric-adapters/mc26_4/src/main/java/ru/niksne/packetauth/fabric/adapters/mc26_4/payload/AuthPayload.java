package ru.niksne.packetauth.fabric.adapters.mc26_4.payload;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.NotNull;
import org.jspecify.annotations.NonNull;
import ru.niksne.packetauth.Channel;

// TODO: implement normal packets on plugin side, not just stupid semicolon-separated string
public record AuthPayload(
    @NotNull
    String token
) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<AuthPayload> ID = new CustomPacketPayload.Type<>(Identifier.fromNamespaceAndPath(Channel.namespace, Channel.suffix_c2s));

    public static final StreamCodec<RegistryFriendlyByteBuf, AuthPayload> CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            AuthPayload::token,
            AuthPayload::new
    );

    @Override
    public CustomPacketPayload.@NonNull Type<? extends CustomPacketPayload> type() {
        return ID;
    }
}
