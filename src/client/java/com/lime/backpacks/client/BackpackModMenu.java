package com.lime.backpacks.client;

import net.minecraft.client.util.InputUtil;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.util.Formatting;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.gui.widget.CyclingButtonWidget;
import net.minecraft.client.gui.tooltip.Tooltip;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.input.KeyInput;
import net.minecraft.client.gui.Click;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

public final class BackpackModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return OptionsScreen::new;
    }

    private static final class OptionsScreen extends Screen {
        private static final int OPTIONS_WIDTH = 280;
        private final Screen parent;
        private final List<KeybindRow> keybindRows = new ArrayList<>(2);
        private KeyBinding editingKey;

        private OptionsScreen(Screen parent) {
            super(Text.translatable("options.limesbackpacks.title"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            int left = (width - OPTIONS_WIDTH) / 2;
            int firstRow = height / 2 - 49;
            var hide = addDrawableChild(CyclingButtonWidget.onOffBuilder(BackpackClientOptions.hideWornBackpack())
                    .build(left, firstRow, OPTIONS_WIDTH, 20,
                            Text.translatable("options.limesbackpacks.hide_worn"),
                            (button, hidden) -> BackpackClientOptions.setHideWornBackpack(hidden)));
            hide.setTooltip(Tooltip.of(Text.translatable("options.limesbackpacks.hide_worn_help")));
            firstRow += 26;
            addDrawableChild(CyclingButtonWidget.onOffBuilder(BackpackClientOptions.lanternPhysics())
                    .build(left, firstRow, OPTIONS_WIDTH, 20,
                            Text.translatable("options.limesbackpacks.lantern_physics"),
                            (button, enabled) -> BackpackClientOptions.setLanternPhysics(enabled)));
            keybindRows.clear();
            addKeybind(LimesBackpacksClient.OPEN_BACKPACK_KEY, left, firstRow + 26);
            addKeybind(LimesBackpacksClient.TOGGLE_LANTERN_KEY, left, firstRow + 52);
            refreshKeybinds();
            addDrawableChild(ButtonWidget.builder(Text.translatable("gui.done"), button -> close())
                    .dimensions(width / 2 - 100, height - 32, 200, 20).build());
        }

        private void addKeybind(KeyBinding mapping, int left, int y) {
            var change = addDrawableChild(ButtonWidget.builder(Text.empty(), button -> {
                editingKey = mapping;
                refreshKeybinds();
            }).dimensions(left, y, OPTIONS_WIDTH - 60, 20).build());
            var reset = addDrawableChild(ButtonWidget.builder(Text.translatable("controls.reset"),
                    button -> saveKey(mapping, mapping.getDefaultKey()))
                    .dimensions(left + OPTIONS_WIDTH - 56, y, 56, 20).build());
            keybindRows.add(new KeybindRow(mapping, change, reset));
        }

        private void refreshKeybinds() {
            for (var row : keybindRows) {
                KeyBinding mapping = row.mapping();
                Text key = mapping.getBoundKeyLocalizedText();
                Tooltip tooltip = null;
                if (mapping == editingKey) {
                    key = Text.translatable("options.limesbackpacks.keybind_listening").formatted(Formatting.YELLOW);
                    tooltip = Tooltip.of(Text.translatable("options.limesbackpacks.keybind_help"));
                } else if (!mapping.isUnbound()) {
                    for (KeyBinding other : client.options.allKeys) {
                        if (other != mapping && mapping.equals(other)) {
                            key = key.copy().formatted(Formatting.RED);
                            tooltip = Tooltip.of(Text.translatable("controls.keybinds.duplicateKeybinds",
                                    Text.translatable(other.getId())));
                            break;
                        }
                    }
                }
                row.change().setMessage(Text.translatable("options.limesbackpacks.keybind",
                        Text.translatable(mapping.getId()), key));
                row.change().setTooltip(tooltip);
                row.reset().active = !mapping.isDefault();
            }
        }

        private void saveKey(KeyBinding mapping, InputUtil.Key key) {
            mapping.setBoundKey(key);
            KeyBinding.updateKeysByCode();
            client.options.write();
            editingKey = null;
            refreshKeybinds();
        }

        @Override
        public boolean keyPressed(KeyInput event) {
            if (editingKey == null) return super.keyPressed(event);
            saveKey(editingKey, event.key() == GLFW.GLFW_KEY_ESCAPE ? InputUtil.UNKNOWN_KEY : InputUtil.fromKeyCode(event));
            return true;
        }

        @Override
        public boolean mouseClicked(Click event, boolean doubleClick) {
            if (editingKey == null) return super.mouseClicked(event, doubleClick);
            saveKey(editingKey, InputUtil.Type.MOUSE.createFromCode(event.button()));
            return true;
        }

        private record KeybindRow(KeyBinding mapping, ButtonWidget change, ButtonWidget reset) {}

        @Override
        public void render(DrawContext graphics, int mouseX, int mouseY, float delta) {
            super.render(graphics, mouseX, mouseY, delta);
            graphics.drawCenteredTextWithShadow(textRenderer, title, width / 2, 20, 0xFFFFFFFF);
        }

        @Override
        public void close() {
            client.setScreen(parent);
        }
    }
}
