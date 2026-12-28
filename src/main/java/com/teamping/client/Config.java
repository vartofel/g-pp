package com.teamping.client;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import net.fabricmc.loader.api.FabricLoader;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Stored in config/teamping.json. */
public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final Path FILE = FabricLoader.getInstance().getConfigDir().resolve("teamping.json");
    private static Config instance;

    public int channel = 1;
    public String color = "#35E0FF";
    /** WebSocket address of your relay, e.g. wss://my-relay.example.com */
   public String relayUrl = "wss://g-pp.onrender.com";
    /** Optional shared password; only players with the same one see each other. */
    public String teamKey = "";

    public static Config get() {
        if (instance == null) instance = load();
        return instance;
    }

    /** Returns 0xRRGGBB, or -1 if the text is not a 6-digit hex color. */
    public static int parseColor(String text) {
        if (text == null || !text.matches("#?[0-9a-fA-F]{6}")) return -1;
        return Integer.parseInt(text.replace("#", ""), 16);
    }

    public int rgb() {
        return parseColor(color);
    }

    private static Config load() {
        Config config = null;
        if (Files.exists(FILE)) {
            try {
                config = GSON.fromJson(Files.readString(FILE), Config.class);
            } catch (IOException | RuntimeException e) {
                System.err.println("[teamping] Could not read config, using defaults: " + e.getMessage());
            }
        }
        if (config == null) config = new Config();
        config.channel = Math.clamp(config.channel, 1, 1000);
        if (parseColor(config.color) < 0) config.color = "#35E0FF";
        if (config.relayUrl == null) config.relayUrl = "";
        if (config.teamKey == null) config.teamKey = "";
        return config;
    }

    public void save() {
        try {
            Files.createDirectories(FILE.getParent());
            Files.writeString(FILE, GSON.toJson(this));
        } catch (IOException e) {
            System.err.println("[teamping] Could not save config: " + e.getMessage());
        }
    }
}
