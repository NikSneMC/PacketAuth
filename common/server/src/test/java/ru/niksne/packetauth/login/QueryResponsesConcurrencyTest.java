package ru.niksne.packetauth.login;

import org.junit.jupiter.api.Test;
import ru.niksne.packetauth.Channel;

import java.util.ArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class QueryResponsesConcurrencyTest {
    @Test
    void concurrentDisconnectsAndRepliesStayBoundToTheirConnection() throws Exception {
        int workers = 8;
        var replies = new QueryResponses<Object>();
        var ready = new CountDownLatch(workers);
        var start = new CountDownLatch(1);
        var sessions = Executors.newFixedThreadPool(workers);
        var senders = Executors.newFixedThreadPool(workers);
        var tasks = new ArrayList<Future<?>>();
        try {
            for (int worker = 0; worker < workers; worker++) {
                tasks.add(sessions.submit(() -> {
                    ready.countDown();
                    assertTrue(start.await(5, TimeUnit.SECONDS));
                    for (int cycle = 0; cycle < 100; cycle++) {
                        var oldConnection = new Object();
                        var newConnection = new Object();
                        byte[] oldPayload = {(byte) cycle};
                        byte[] newPayload = {(byte) (cycle + 1)};
                        var oldReply = replies.expect(oldConnection, Channel.hello);
                        var racingReply = senders.submit(() -> replies.receive(oldConnection, Channel.hello, oldPayload));
                        replies.close(oldConnection);
                        var newReply = replies.expect(newConnection, Channel.hello);

                        racingReply.get(5, TimeUnit.SECONDS);
                        byte[] result = oldReply.get(5, TimeUnit.SECONDS);
                        if (result != null) {
                            assertSame(oldPayload, result);
                        }
                        replies.receive(oldConnection, Channel.hello, oldPayload);
                        assertFalse(newReply.isDone());
                        replies.receive(newConnection, Channel.hello, newPayload);
                        assertSame(newPayload, newReply.get(5, TimeUnit.SECONDS));
                        replies.close(newConnection);

                        var reopened = replies.expect(oldConnection, Channel.challenge);
                        replies.close(oldConnection);
                        assertNull(reopened.get(5, TimeUnit.SECONDS));
                    }
                    return null;
                }));
            }
            assertTrue(ready.await(5, TimeUnit.SECONDS));
            start.countDown();
            for (Future<?> task : tasks) {
                task.get(15, TimeUnit.SECONDS);
            }
        } finally {
            sessions.shutdownNow();
            senders.shutdownNow();
        }
    }
}
