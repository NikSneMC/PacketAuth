package ru.niksne.packetauth.login;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;

public final class QueryResponses<C> {
    private final Map<C, Pending> pending = new ConcurrentHashMap<>();

    public CompletableFuture<byte[]> expect(C connection, String channel) {
        var request = new Pending(channel, new CompletableFuture<>());
        Pending active = pending.compute(connection, (key, previous) ->
            previous == null || previous.response().isDone() ? request : previous);
        if (active != request) {
            throw new IllegalStateException("PacketAuth query is already pending");
        }
        request.response().whenComplete((payload, failure) -> pending.remove(connection, request));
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
