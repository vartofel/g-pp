package com.teamping.client;

import com.teamping.TeamPing;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class TeamPingClient implements ClientModInitializer {
    public static KeyBinding toggleKey;

    private boolean active;
    /** True while others may still be showing our marker. */
    private boolean shown;

    @Override
    public void onInitializeClient() {
        KeyBinding.Category category = KeyBinding.Category.create(TeamPing.id("main"));
        toggleKey = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.teamping.toggle", GLFW.GLFW_KEY_G, category));

        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> client.execute(() -> {
            active = false;
            shown = false;
            Relay.disconnect();
        }));
        ClientTickEvents.END_CLIENT_TICK.register(this::tick);

        // addFirst: drawn underneath the vanilla HUD, so it never covers the hotbar or chat.
        HudElementRegistry.addFirst(TeamPing.id("markers"), MarkerHud::render);
    }

    private void tick(MinecraftClient client) {
        if (client.player == null || client.world == null) return;
        Markers.tick();

        // Don't reconnect on every keystroke while the settings are being edited.
        if (client.currentScreen instanceof ConfigScreen) return;
        boolean configured = Relay.tick(client);

        while (toggleKey.wasPressed()) {
            if (!configured) {
                client.player.sendMessage(Text.translatable("teamping.no_relay"), true);
                continue;
            }
            active = !active;
            String message = !active ? "teamping.off" : Relay.connected() ? "teamping.on" : "teamping.connecting";
            client.player.sendMessage(Text.translatable(message, Config.get().channel), true);
        }

        if (active && client.player.isAlive() && !client.player.isSpectator() && Relay.connected()) {
            Relay.sendPosition(new Relay.Update(client.player.getUuid(), System.nanoTime() / 1_000_000,
                    client.world.getRegistryKey().getValue().toString(),
                    client.player.getX(), client.player.getY(), client.player.getZ(),
                    Config.get().rgb(),
                    count(client, Items.ENDER_PEARL),
                    count(client, Items.GOLDEN_APPLE),
                    count(client, Items.ENCHANTED_GOLDEN_APPLE)));
            shown = true;
        } else if (shown && (!Relay.connected() || Relay.sendOff())) {
            shown = false;
        }
    }

    private static int count(MinecraftClient client, Item item) {
        int total = 0;
        for (ItemStack stack : client.player.getInventory().getMainStacks()) {
            if (stack.isOf(item)) total += stack.getCount();
        }
        ItemStack offHand = client.player.getOffHandStack();
        if (offHand.isOf(item)) total += offHand.getCount();
        return total;
    }
}
