package com.lime.backpacks.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

public final class BackpackModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return OptionsScreen::new;
    }

    private static final class OptionsScreen extends Screen {
        private static final int OPTIONS_WIDTH = 280;
        private final Screen parent;
        private final List<KeybindRow> keybindRows = new ArrayList<>(2);
        private KeyMapping editingKey;

        private OptionsScreen(Screen parent) {
            super(Component.translatable("options.limesbackpacks.title"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            int left = (width - OPTIONS_WIDTH) / 2;
            int firstRow = height / 2 - 49;
            var hide = addRenderableWidget(CycleButton.onOffBuilder(BackpackClientOptions.hideWornBackpack())
                    .create(left, firstRow, OPTIONS_WIDTH, 20,
                            Component.translatable("options.limesbackpacks.hide_worn"),
                            (button, hidden) -> BackpackClientOptions.setHideWornBackpack(hidden)));
            hide.setTooltip(Tooltip.create(Component.translatable("options.limesbackpacks.hide_worn_help")));
            firstRow += 26;
            addRenderableWidget(CycleButton.onOffBuilder(BackpackClientOptions.lanternPhysics())
                    .create(left, firstRow, OPTIONS_WIDTH, 20,
                            Component.translatable("options.limesbackpacks.lantern_physics"),
                            (button, enabled) -> BackpackClientOptions.setLanternPhysics(enabled)));
            keybindRows.clear();
            addKeybind(LimesBackpacksClient.OPEN_BACKPACK_KEY, left, firstRow + 26);
            addKeybind(LimesBackpacksClient.TOGGLE_LANTERN_KEY, left, firstRow + 52);
            refreshKeybinds();
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                    .bounds(width / 2 - 100, height - 32, 200, 20).build());
        }

        private void addKeybind(KeyMapping mapping, int left, int y) {
            var change = addRenderableWidget(Button.builder(Component.empty(), button -> {
                editingKey = mapping;
                refreshKeybinds();
            }).bounds(left, y, OPTIONS_WIDTH - 60, 20).build());
            var reset = addRenderableWidget(Button.builder(Component.translatable("controls.reset"),
                    button -> saveKey(mapping, mapping.getDefaultKey()))
                    .bounds(left + OPTIONS_WIDTH - 56, y, 56, 20).build());
            keybindRows.add(new KeybindRow(mapping, change, reset));
        }

        private void refreshKeybinds() {
            for (var row : keybindRows) {
                KeyMapping mapping = row.mapping();
                Component key = mapping.getTranslatedKeyMessage();
                Tooltip tooltip = null;
                if (mapping == editingKey) {
                    key = Component.translatable("options.limesbackpacks.keybind_listening").withStyle(ChatFormatting.YELLOW);
                    tooltip = Tooltip.create(Component.translatable("options.limesbackpacks.keybind_help"));
                } else if (!mapping.isUnbound()) {
                    for (KeyMapping other : minecraft.options.keyMappings) {
                        if (other != mapping && mapping.same(other)) {
                            key = key.copy().withStyle(ChatFormatting.RED);
                            tooltip = Tooltip.create(Component.translatable("controls.keybinds.duplicateKeybinds",
                                    Component.translatable(other.getName())));
                            break;
                        }
                    }
                }
                row.change().setMessage(Component.translatable("options.limesbackpacks.keybind",
                        Component.translatable(mapping.getName()), key));
                row.change().setTooltip(tooltip);
                row.reset().active = !mapping.isDefault();
            }
        }

        private void saveKey(KeyMapping mapping, InputConstants.Key key) {
            mapping.setKey(key);
            KeyMapping.resetMapping();
            minecraft.options.save();
            editingKey = null;
            refreshKeybinds();
        }

        @Override
        public boolean keyPressed(KeyEvent event) {
            if (editingKey == null) return super.keyPressed(event);
            saveKey(editingKey, event.isEscape() ? InputConstants.UNKNOWN : InputConstants.getKey(event));
            return true;
        }

        @Override
        public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
            if (editingKey == null) return super.mouseClicked(event, doubleClick);
            saveKey(editingKey, InputConstants.Type.MOUSE.getOrCreate(event.button()));
            return true;
        }

        private record KeybindRow(KeyMapping mapping, Button change, Button reset) {}

        @Override
        public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float delta) {
            super.extractRenderState(graphics, mouseX, mouseY, delta);
            graphics.centeredText(font, title, width / 2, 20, 0xFFFFFFFF);
        }

        @Override
        public void onClose() {
            minecraft.setScreenAndShow(parent);
        }
    }
}
