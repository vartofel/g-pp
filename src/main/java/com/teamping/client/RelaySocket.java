package com.teamping.client;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.WebSocket;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * One self-reconnecting WebSocket. Plain Java, so it has no Minecraft dependencies.
 * Public methods must be called from a single thread (the client thread); they never block.
 */
public final class RelaySocket {
    private static final int MAX_MESSAGE = 4096;
    private static final long PING_NANOS = TimeUnit.SECONDS.toNanos(20);
    private static final long DEAD_NANOS = TimeUnit.SECONDS.toNanos(60);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
    private final Consumer<String> onMessage;

    private Connection connection;
    private URI uri;
    private String hello;
    private long retryAt;
    private long retryDelay = 2;

    public RelaySocket(Consumer<String> onMessage) {
        this.onMessage = onMessage;
    }

    /** Connects to the target, or drops the connection when uri is null. Returns true if the target changed. */
    public boolean target(URI newUri, String newHello) {
        if (java.util.Objects.equals(uri, newUri) && java.util.Objects.equals(hello, newHello)) return false;
        drop();
        uri = newUri;
        hello = newHello;
        retryAt = System.nanoTime();
        retryDelay = 2;
        return true;
    }

    /** Call every tick: reconnects, pings and detects silent connection loss. */
    public void tick() {
        if (uri == null) return;
        long now = System.nanoTime();
        Connection c = connection;
        if (c != null && (c.closed || (c.socket != null && now - c.lastHeard > DEAD_NANOS))) {
            drop();
            retryAt = now + TimeUnit.SECONDS.toNanos(retryDelay);
            retryDelay = Math.min(retryDelay * 2, 30);
            return;
        }
        if (c == null) {
            if (now - retryAt >= 0) connect();
        } else if (c.socket != null) {
            retryDelay = 2;
            if (now - c.lastPing > PING_NANOS) {
                c.lastPing = now;
                c.socket.sendPing(java.nio.ByteBuffer.allocate(0));
            }
        }
    }

    public boolean connected() {
        return connection != null && connection.socket != null && !connection.closed;
    }

    /** Sends a message. A droppable one is skipped while an earlier send is still in flight. */
    public boolean send(String text, boolean droppable) {
        if (!connected()) return false;
        Connection c = connection;
        if (droppable && !c.pending.isDone()) return false;
        c.pending = c.pending.thenCompose(ignored -> c.socket.sendText(text, true));
        c.pending.exceptionally(error -> {
            c.closed = true;
            return null;
        });
        return true;
    }

    private void connect() {
        Connection c = new Connection(hello);
        connection = c;
        try {
            http.newWebSocketBuilder().connectTimeout(Duration.ofSeconds(10)).buildAsync(uri, c)
                    .exceptionally(error -> {
                        c.closed = true;
                        return null;
                    });
        } catch (RuntimeException e) {
            c.closed = true;
        }
    }

    private void drop() {
        Connection c = connection;
        connection = null;
        if (c == null) return;
        c.dropped = true;
        if (c.socket != null) c.socket.abort();
    }

    private final class Connection implements WebSocket.Listener {
        private final String greeting;
        private final StringBuilder buffer = new StringBuilder();
        private volatile WebSocket socket;
        private volatile boolean closed;
        private volatile boolean dropped;
        private volatile long lastHeard = System.nanoTime();
        private long lastPing = System.nanoTime();
        private volatile CompletableFuture<?> pending = CompletableFuture.completedFuture(null);

        private Connection(String greeting) {
            this.greeting = greeting;
        }

        @Override
        public void onOpen(WebSocket ws) {
            if (dropped) {
                ws.abort();
                return;
            }
            // The greeting is queued before the socket is published, so it is always sent first.
            pending = ws.sendText(greeting, true);
            lastHeard = System.nanoTime();
            socket = ws;
            ws.request(1);
        }

        @Override
        public CompletionStage<?> onText(WebSocket ws, CharSequence data, boolean last) {
            lastHeard = System.nanoTime();
            if (buffer.length() + data.length() > MAX_MESSAGE) {
                closed = true;
                ws.abort();
                return null;
            }
            buffer.append(data);
            if (last) {
                if (!dropped) onMessage.accept(buffer.toString());
                buffer.setLength(0);
            }
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onPing(WebSocket ws, java.nio.ByteBuffer message) {
            lastHeard = System.nanoTime();
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onPong(WebSocket ws, java.nio.ByteBuffer message) {
            lastHeard = System.nanoTime();
            ws.request(1);
            return null;
        }

        @Override
        public CompletionStage<?> onClose(WebSocket ws, int statusCode, String reason) {
            closed = true;
            return null;
        }

        @Override
        public void onError(WebSocket ws, Throwable error) {
            closed = true;
        }
    }
}
