package ru.niksne.packetauth.bukkit;

import io.netty.buffer.ByteBuf;
import io.netty.channel.Channel;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import io.netty.util.ReferenceCountUtil;
import ru.niksne.packetauth.protocol.Protocol;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;

final class LoginQueries extends ChannelInboundHandlerAdapter implements AutoCloseable {
    private static final int CLIENTBOUND_QUERY = 0x04;
    private static final int SERVERBOUND_REPLY = 0x02;
    private final Channel channel;
    private final int firstId = ThreadLocalRandom.current().nextInt(1 << 28, Integer.MAX_VALUE - 1);

    private CompletableFuture<byte[]> pending;
    private int queryId = firstId - 1;
    private boolean closed;

    LoginQueries(Channel channel) {
        this.channel = channel;
    }

    CompletableFuture<byte[]> send(String name, byte[] payload) {
        var reply = new CompletableFuture<byte[]>();
        channel.eventLoop().execute(() -> {
            try {
                if (closed || !channel.isActive() || pending != null) {
                    throw new IllegalStateException("PacketAuth login connection is unavailable");
                }
                var pipeline = channel.pipeline();
                if (pipeline.context(this) == null) {
                    pipeline.addBefore("decoder", "packetauth_login", this);
                }
                var encoder = pipeline.context("encoder");
                if (encoder == null) {
                    throw new IllegalStateException("Minecraft login encoder is unavailable");
                }

                ByteBuf packet = encoder.alloc().buffer();
                writeVarInt(packet, CLIENTBOUND_QUERY);
                writeVarInt(packet, ++queryId);
                byte[] channelName = name.getBytes(StandardCharsets.UTF_8);
                writeVarInt(packet, channelName.length);
                packet.writeBytes(channelName).writeBytes(payload);
                pending = reply;
                encoder.writeAndFlush(packet).addListener(result -> {
                    if (!result.isSuccess()) {
                        reply.completeExceptionally(result.cause());
                    }
                });
            } catch (RuntimeException e) {
                reply.completeExceptionally(e);
            }
        });
        return reply;
    }

    @Override
    public void channelRead(ChannelHandlerContext context, Object message) {
        if (pending == null || !(message instanceof ByteBuf frame)) {
            context.fireChannelRead(message);
            return;
        }

        ByteBuf packet = frame.duplicate();
        if (readVarInt(packet) != SERVERBOUND_REPLY || readVarInt(packet) != queryId) {
            context.fireChannelRead(message);
            return;
        }

        byte[] response = null;
        if (packet.isReadable() && packet.readUnsignedByte() == 1
            && packet.readableBytes() <= Protocol.MAX_PACKET_BYTES) {
            response = new byte[packet.readableBytes()];
            packet.readBytes(response);
        }
        ReferenceCountUtil.release(message);
        var reply = pending;
        pending = null;
        reply.complete(response);
    }

    @Override
    public void channelInactive(ChannelHandlerContext context) {
        cancelPending();
        context.fireChannelInactive();
    }

    @Override
    public void close() {
        channel.eventLoop().execute(() -> {
            closed = true;
            cancelPending();
            if (channel.pipeline().context(this) != null) {
                channel.pipeline().remove(this);
            }
        });
    }

    private void cancelPending() {
        var reply = pending;
        pending = null;
        if (reply != null) {
            reply.complete(null);
        }
    }

    private static int readVarInt(ByteBuf buffer) {
        int value = 0;
        for (int shift = 0; shift < 35 && buffer.isReadable(); shift += 7) {
            int next = buffer.readUnsignedByte();
            value |= (next & 0x7f) << shift;
            if ((next & 0x80) == 0) {
                return value;
            }
        }
        return -1;
    }

    private static void writeVarInt(ByteBuf buffer, int value) {
        while ((value & ~0x7f) != 0) {
            buffer.writeByte((value & 0x7f) | 0x80);
            value >>>= 7;
        }
        buffer.writeByte(value);
    }
}
