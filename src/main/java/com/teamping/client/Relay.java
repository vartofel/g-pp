package com.teamping.client;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ServerInfo;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;

/** The relay protocol: which room to join, what to send and how to read what arrives. */
final class Relay {
    /** One marker update. "time" is the sender's clock in milliseconds. */
    record Update(UUID id, long time, String dim, double x, double y, double z,
                  int color, int pearls, int gaps, int notches) {}

    private static final Gson GSON = new Gson();
    private static final Pattern LOCAL = Pattern.compile(
            "(localhost|127\\..*|10\\..*|192\\.168\\..*|172\\.(1[6-9]|2\\d|3[01])\\..*|\\[?::1]?|.*\\.local)(:\\d+)?");

    private static final RelaySocket SOCKET = new RelaySocket(text -> {
        MinecraftClient client = MinecraftClient.getInstance();
        client.execute(() -> receive(text));
    });

    private Relay() {}

    /** Call every tick while in a world. Returns false if no usable relay address is set. */
    static boolean tick(MinecraftClient client) {
        URI uri = uri(Config.get().relayUrl);
        if (uri == null) {
            disconnect();
            return false;
        }
        String room = room(client);
        JsonObject hello = new JsonObject();
        hello.addProperty("type", "join");
        hello.addProperty("v", 1);
        hello.addProperty("room", room);
        hello.addProperty("id", client.player.getUuid().toString());
        if (SOCKET.target(uri, GSON.toJson(hello))) Markers.clear();
        SOCKET.tick();
        if (!SOCKET.connected()) Markers.clear();
        return true;
    }

    static void disconnect() {
        SOCKET.target(null, null);
        Markers.clear();
    }

    static boolean connected() {
        return SOCKET.connected();
    }

    static void sendPosition(Update u) {
        JsonObject json = GSON.toJsonTree(u).getAsJsonObject();
        json.remove("id");
        json.remove("time");
        json.addProperty("type", "pos");
        json.addProperty("t", u.time());
        SOCKET.send(GSON.toJson(json), true);
    }

    static boolean sendOff() {
        return SOCKET.send("{\"type\":\"off\"}", false);
    }

    /** ws:// or wss:// address; wss:// is assumed when no scheme is given. */
    private static URI uri(String text) {
        String address = text.strip();
        if (address.isEmpty()) return null;
        if (!address.contains("://")) address = "wss://" + address;
        try {
            URI uri = URI.create(address);
            boolean webSocket = "ws".equalsIgnoreCase(uri.getScheme()) || "wss".equalsIgnoreCase(uri.getScheme());
            return webSocket && uri.getHost() != null ? uri : null;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    /**
     * Players share markers only with the same Minecraft server, channel and team key.
     * Singleplayer (open to LAN) and LAN addresses all count as "lan", so host and guests match.
     */
    private static String room(MinecraftClient client) {
        ServerInfo server = client.getCurrentServerEntry();
        String address = server == null ? "lan" : server.address.strip().toLowerCase(Locale.ROOT);
        if (address.endsWith(":25565")) address = address.substring(0, address.length() - 6);
        if (address.endsWith(".")) address = address.substring(0, address.length() - 1);
        if (LOCAL.matcher(address).matches()) address = "lan";

        String source = address + "\n" + Config.get().channel + "\n" + Config.get().teamKey;
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void receive(String text) {
        try {
            JsonObject json = JsonParser.parseString(text).getAsJsonObject();
            UUID id = UUID.fromString(json.get("id").getAsString());
            switch (json.get("type").getAsString()) {
                case "off" -> Markers.remove(id);
                case "pos" -> Markers.update(new Update(id, json.get("t").getAsLong(), json.get("dim").getAsString(),
                        json.get("x").getAsDouble(), json.get("y").getAsDouble(), json.get("z").getAsDouble(),
                        json.get("color").getAsInt(), json.get("pearls").getAsInt(),
                        json.get("gaps").getAsInt(), json.get("notches").getAsInt()));
                default -> { }
            }
        } catch (RuntimeException e) {
            // A malformed message from a relay is ignored rather than crashing the game.
        }
    }
}
