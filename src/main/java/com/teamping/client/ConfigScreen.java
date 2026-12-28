package com.teamping.client;

import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.minecraft.client.gui.Click;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.TextFieldWidget;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class ConfigScreen extends Screen {
    private static final String[] PRESETS = {"#35E0FF", "#55FF55", "#FFDD33", "#FF8A00", "#FF4D4D", "#C266FF"};

    private final Screen parent;
    private TextFieldWidget colorField;
    private ButtonWidget keyButton;
    private boolean listening;

    public ConfigScreen(Screen parent) {
        super(Text.translatable("teamping.config.title"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        Config config = Config.get();
        int left = width / 2 - 100;

        addTextField(left, 34, 200, "teamping.config.relay", config.relayUrl, value -> config.relayUrl = value.strip());
        addTextField(left, 66, 256, "teamping.config.team_key", config.teamKey, value -> config.teamKey = value);

        TextFieldWidget channelField = new TextFieldWidget(textRenderer, left, 98, 200, 20,
                Text.translatable("teamping.config.channel"));
        channelField.setMaxLength(4);
        channelField.setTextPredicate(text -> text.matches("\\d{0,4}"));
        channelField.setText(Integer.toString(config.channel));
        channelField.setChangedListener(text -> {
            if (text.isEmpty()) return;
            int value = Integer.parseInt(text);
            if (value >= 1 && value <= 1000) config.channel = value;
        });
        addDrawableChild(channelField);

        colorField = new TextFieldWidget(textRenderer, left, 130, 176, 20,
                Text.translatable("teamping.config.color"));
        colorField.setMaxLength(7);
        colorField.setText(config.color);
        colorField.setChangedListener(text -> {
            if (Config.parseColor(text) >= 0) config.color = text.startsWith("#") ? text : "#" + text;
        });
        addDrawableChild(colorField);

        for (int i = 0; i < PRESETS.length; i++) {
            String preset = PRESETS[i];
            Text block = Text.literal("\u25A0").withColor(Config.parseColor(preset));
            addDrawableChild(ButtonWidget.builder(block, button -> colorField.setText(preset))
                    .dimensions(left + i * 34, 154, 30, 20).build());
        }

        keyButton = addDrawableChild(ButtonWidget.builder(keyLabel(), button -> {
            listening = true;
            button.setMessage(Text.translatable("teamping.config.listening"));
        }).dimensions(width / 2 - 120, 178, 240, 20).build());

        addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), button -> close())
                .dimensions(left, 202, 200, 20).build());
    }

    private void addTextField(int x, int y, int maxLength, String label, String value,
                              java.util.function.Consumer<String> onChange) {
        TextFieldWidget field = new TextFieldWidget(textRenderer, x, y, 200, 20, Text.translatable(label));
        field.setMaxLength(maxLength);
        field.setText(value);
        field.setChangedListener(onChange);
        addDrawableChild(field);
    }

    private Text keyLabel() {
        return Text.translatable("teamping.config.key", TeamPingClient.toggleKey.getBoundKeyLocalizedText());
    }

    private void bind(InputUtil.Key key) {
        TeamPingClient.toggleKey.setBoundKey(key);
        KeyBinding.updateKeysByCode();
        client.options.write();
        listening = false;
        keyButton.setMessage(keyLabel());
    }

    @Override
    public boolean keyPressed(KeyInput input) {
        if (listening) {
            bind(input.key() == GLFW.GLFW_KEY_ESCAPE
                    ? KeyBindingHelper.getBoundKeyOf(TeamPingClient.toggleKey)
                    : InputUtil.fromKeyCode(input));
            return true;
        }
        return super.keyPressed(input);
    }

    @Override
    public boolean mouseClicked(Click click, boolean doubled) {
        if (listening) {
            bind(InputUtil.Type.MOUSE.createFromCode(click.button()));
            return true;
        }
        return super.mouseClicked(click, doubled);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float deltaTicks) {
        super.render(context, mouseX, mouseY, deltaTicks);
        int left = width / 2 - 100;
        context.drawCenteredTextWithShadow(textRenderer, title, width / 2, 8, 0xFFFFFFFF);
        context.drawTextWithShadow(textRenderer, Text.translatable("teamping.config.relay"), left, 23, 0xFFAAAAAA);
        context.drawTextWithShadow(textRenderer, Text.translatable("teamping.config.team_key"), left, 55, 0xFFAAAAAA);
        context.drawTextWithShadow(textRenderer, Text.translatable("teamping.config.channel"), left, 87, 0xFFAAAAAA);
        context.drawTextWithShadow(textRenderer, Text.translatable("teamping.config.color"), left, 119, 0xFFAAAAAA);
        context.fill(left + 180, 130, left + 200, 150, 0xFF000000 | Config.get().rgb());
    }

    @Override
    public void close() {
        Config.get().save();
        client.setScreen(parent);
    }
}
