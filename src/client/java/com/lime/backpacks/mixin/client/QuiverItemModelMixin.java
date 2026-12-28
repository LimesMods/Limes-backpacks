package com.lime.backpacks.mixin.client;

import com.lime.backpacks.QuiverAmmo;
import com.lime.backpacks.BackpackLantern;
import com.lime.backpacks.QuiverUser;
import com.lime.backpacks.client.BackpackTints;
import com.lime.backpacks.client.LanternSprites;
import com.lime.backpacks.client.LanternSwing;
import com.lime.backpacks.client.LanternSwingRenderState;
import net.minecraft.client.renderer.item.ItemModelResolver;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.Minecraft;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.ItemOwner;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ItemModelResolver.class)
public abstract class QuiverItemModelMixin {
    @Inject(method = "updateForTopItem", at = @At("TAIL"), require = 1)
    private void limesbackpacks$setLanternPose(ItemStackRenderState state, ItemStack stack, ItemDisplayContext display,
                                             Level world, ItemOwner owner, int seed, CallbackInfo ci) {
        var lanternState = (LanternSwingRenderState) state;
        lanternState.limesbackpacks$setLanternPose(LanternSwing.forItem(stack, display, owner));
        lanternState.limesbackpacks$setReplaceDarkLanternFaces(BackpackLantern.isEnabled(stack)
                && limesbackpacks$hasDarkBase(stack.get(DataComponents.ITEM_MODEL)));
    }

    @ModifyVariable(method = "appendItemLayers", at = @At("HEAD"), argsOnly = true, ordinal = 0, require = 1)
    private ItemStack limesbackpacks$chooseQuiver(ItemStack stack, ItemStackRenderState state, ItemStack original,
                                               ItemDisplayContext display, Level world, ItemOwner context, int seed) {
        Identifier sprite = LanternSprites.forStack(stack);
        if (state != null) {
            ((LanternSwingRenderState) state).limesbackpacks$setLanternSprite(sprite);
            // The GUI caches icons before the lantern texture is swapped at submission.
            if (sprite != null) state.appendModelIdentityElement(sprite);
        }
        var rendered = BackpackTints.render(limesbackpacks$selectModel(stack, display, context));
        if (sprite == null || !sprite.getPath().endsWith("copper_lantern")) return rendered;
        var model = rendered.get(DataComponents.ITEM_MODEL);
        if (model == null || !model.getNamespace().equals("limesbackpacks")) return rendered;
        String path = model.getPath();
        if (path.startsWith("dyed/")) path = path.substring(5);
        if (!path.startsWith("diamond_backpack") && !path.startsWith("netherite_backpack")) return rendered;
        var copper = rendered == stack ? stack.copy() : rendered;
        copper.set(DataComponents.ITEM_MODEL, model.withPrefix("copper_lantern/"));
        return copper;
    }

    @Unique
    private static ItemStack limesbackpacks$selectModel(ItemStack stack, ItemDisplayContext display, ItemOwner context) {
        boolean quiver = QuiverAmmo.isQuiver(stack);
        Identifier modelOverride = stack.get(DataComponents.ITEM_MODEL);
        // Worn and placed renderers can select the dark base and draw the lit details separately.
        boolean unlit = BackpackLantern.hasLantern(stack)
                && (!BackpackLantern.isEnabled(stack) || limesbackpacks$hasDarkBase(modelOverride));
        boolean handDisplay = limesbackpacks$isHeld(display);
        boolean heldLantern = BackpackLantern.isEnabled(stack) && handDisplay;
        if (!quiver && !unlit && !heldLantern) return stack;
        boolean arrows = !quiver || QuiverAmmo.hasStoredArrows(stack)
                || (context instanceof Player player && QuiverAmmo.hasAvailableArrows(player))
                || (context instanceof QuiverUser user && user.limesbackpacks$hasArrows())
                // ItemModelResolver may not provide the owning Player for a
                // first-person hand render. Read the local inventory as a
                // fallback so the visible quiver matches the arrows available
                // to the player, just like vanilla bow selection.
                || (handDisplay && Minecraft.getInstance().player != null
                && QuiverAmmo.hasAvailableArrows(Minecraft.getInstance().player));
        if (arrows && !unlit && !heldLantern) return stack;
        String model = quiver ? (arrows ? "netherite_backpack" : "netherite_backpack_empty_quiver")
                : "diamond_backpack";
        Identifier selectedModel = Identifier.fromNamespaceAndPath("limesbackpacks", model + (unlit || heldLantern ? "_unlit" : ""));
        if (selectedModel.equals(modelOverride)) return stack;
        ItemStack rendered = stack.copy();
        rendered.set(DataComponents.ITEM_MODEL, selectedModel);
        return rendered;
    }

    @Unique
    private static boolean limesbackpacks$hasDarkBase(Identifier model) {
        return model != null && model.getNamespace().equals("limesbackpacks") && model.getPath().endsWith("_unlit");
    }

    @Unique
    private static boolean limesbackpacks$isHeld(ItemDisplayContext display) {
        return display.firstPerson() || display == ItemDisplayContext.THIRD_PERSON_LEFT_HAND
                || display == ItemDisplayContext.THIRD_PERSON_RIGHT_HAND;
    }
}
