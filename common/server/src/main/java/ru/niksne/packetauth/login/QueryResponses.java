package ru.niksne.packetauth.login;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class QueryResponses<C> {
    private final Map<C, Pending> pending = new ConcurrentHashMap<>();

    public CompletableFuture<byte[]> expect(C connection, String channel) {
        var request = new Pending(channel, new CompletableFuture<>());
        if (pending.putIfAbsent(connection, request) != null) {
            throw new IllegalStateException("PacketAuth query is already pending");
        }
        return request.response();
    }

    public void receive(C connection, String channel, byte[] payload) {
        Pending request = pending.get(connection);
        if (request != null && request.channel().equals(channel) && pending.remove(connection, request)) {
            request.response().complete(payload);
        }
    }

    public void close(C connection) {
        Pending request = pending.remove(connection);
        if (request != null) {
            request.response().complete(null);
        }
    }

    private record Pending(String channel, CompletableFuture<byte[]> response) {}
}
