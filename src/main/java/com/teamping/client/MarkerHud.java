package com.teamping.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.font.TextRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.util.math.Vec3d;

/** Draws each marker as a flat, camera-facing tag anchored above the owner's head. */
public final class MarkerHud {
    private static final int ICON = 8;
    private static final int PADDING = 2;
    private static final int GAP = 3;
    private static final int HEIGHT = 12;

    private MarkerHud() {}

    static void render(DrawContext context, RenderTickCounter tickCounter) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world == null || client.player == null || client.getNetworkHandler() == null) return;

        float tickDelta = tickCounter.getTickProgress(false);
        String dimension = client.world.getRegistryKey().getValue().toString();

        for (Markers.Tracked marker : Markers.all()) {
            Relay.Update data = marker.data;
            if (!data.dim().equals(dimension) || data.id().equals(client.player.getUuid())) continue;
            // Only draw players who are really on this Minecraft server.
            if (client.getNetworkHandler().getPlayerListEntry(data.id()) == null) continue;

            // Prefer the loaded entity (moves exactly like the player model); fall back to relayed positions.
            PlayerEntity entity = client.world.getPlayerByUuid(data.id());
            Vec3d feet = entity != null
                    ? entity.getLerpedPos(tickDelta)
                    : marker.position();
            double height = entity != null ? entity.getHeight() : 1.8;
            Vec3d anchor = feet.add(0, height + 0.75, 0);

            float[] screen = Projection.toScreen(anchor,
                    context.getScaledWindowWidth(), context.getScaledWindowHeight());
            if (screen != null) {
                // 0.8 up close, easing down to 0.6 at about 100 blocks and beyond.
                float scale = (float) Math.clamp(0.8 - Projection.distanceTo(anchor) * 0.002, 0.6, 0.8);
                draw(context, client.textRenderer, data, screen[0], screen[1], scale);
            }
        }
    }

    private static void draw(DrawContext context, TextRenderer font, Relay.Update state,
                             float x, float y, float scale) {
        ItemStack[] icons = {
                new ItemStack(Items.ENDER_PEARL),
                new ItemStack(Items.GOLDEN_APPLE),
                new ItemStack(Items.ENCHANTED_GOLDEN_APPLE)
        };
        int[] counts = {state.pearls(), state.gaps(), state.notches()};

        int width = PADDING * 2 + GAP * 2;
        for (int count : counts) width += ICON + 1 + font.getWidth(Integer.toString(count));

        int accent = 0xFF000000 | state.color();
        var matrices = context.getMatrices();
        matrices.pushMatrix();
        matrices.translate(x, y);
        matrices.scale(scale, scale);
        matrices.translate(-width / 2.0f, -HEIGHT);

        context.fill(0, 0, width, HEIGHT, 0x80101014);
        // Thin accent line along the bottom plus short side ticks.
        context.fill(0, HEIGHT - 1, width, HEIGHT, accent);
        context.fill(0, HEIGHT - 4, 1, HEIGHT - 1, accent);
        context.fill(width - 1, HEIGHT - 4, width, HEIGHT - 1, accent);

        int cursor = PADDING;
        for (int i = 0; i < icons.length; i++) {
            matrices.pushMatrix();
            matrices.translate(cursor, 1.5f);
            matrices.scale(ICON / 16.0f, ICON / 16.0f);
            context.drawItemWithoutEntity(icons[i], 0, 0);
            matrices.popMatrix();
            cursor += ICON + 1;

            String text = Integer.toString(counts[i]);
            context.drawText(font, text, cursor, 2, counts[i] > 0 ? 0xFFFFFFFF : 0xFF777777, true);
            cursor += font.getWidth(text) + GAP;
        }
        matrices.popMatrix();
    }
}
