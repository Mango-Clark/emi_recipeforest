package io.github.mango_clark.emirecipeforest.mixin;

import static io.github.mango_clark.emirecipeforest.compat.MinecraftNames.INTERMEDIARY_RENDER;

import dev.emi.emi.EmiPort;
import dev.emi.emi.input.EmiInput;
import dev.emi.emi.runtime.EmiDrawContext;
import dev.emi.emi.widget.RecipeButtonWidget;
import dev.emi.emi.widget.RecipeTreeButtonWidget;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** Keeps EMI's native recipe-button renderer while selecting RecipeForest's tree-button texture. */
@Mixin(value = RecipeButtonWidget.class, remap = false)
public abstract class RecipeButtonWidgetMixin {
    @Unique
    private static final ResourceLocation RECIPE_FOREST$BUTTONS = EmiPort.id("emi_recipeforest",
            "textures/gui/buttons.png");

    @ModifyArg(method = { "render", INTERMEDIARY_RENDER, "m_88315_" }, at = @At(value = "INVOKE",
            desc = @Desc(owner = EmiDrawContext.class, value = "drawTexture", args = {
                    ResourceLocation.class, int.class, int.class, int.class, int.class,
                    float.class, float.class, int.class, int.class, int.class, int.class
            })), index = 0, require = 1)
    private ResourceLocation recipeForest$treeButtonTexture(ResourceLocation texture) {
        return (Object) this instanceof RecipeTreeButtonWidget && !EmiInput.isShiftDown()
                ? RECIPE_FOREST$BUTTONS : texture;
    }
}
