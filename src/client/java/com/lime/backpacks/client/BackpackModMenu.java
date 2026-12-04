package com.lime.backpacks.client;

import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class BackpackModMenu implements ModMenuApi {
    @Override
    public ConfigScreenFactory<?> getModConfigScreenFactory() {
        return OptionsScreen::new;
    }

    private static final class OptionsScreen extends Screen {
        private final Screen parent;

        private OptionsScreen(Screen parent) {
            super(Component.translatable("options.limesbackpacks.title"));
            this.parent = parent;
        }

        @Override
        protected void init() {
            int left = width / 2 - 100;
            addRenderableWidget(CycleButton.onOffBuilder(BackpackClientOptions.lanternPhysics())
                    .create(left, height / 2 - 12, 200, 20,
                            Component.translatable("options.limesbackpacks.lantern_physics"),
                            (button, enabled) -> BackpackClientOptions.setLanternPhysics(enabled)));
            addRenderableWidget(Button.builder(Component.translatable("gui.done"), button -> onClose())
                    .bounds(left, height - 32, 200, 20).build());
        }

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
