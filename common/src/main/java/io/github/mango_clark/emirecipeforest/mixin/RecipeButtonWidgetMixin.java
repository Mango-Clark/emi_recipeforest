package io.github.mango_clark.emirecipeforest.mixin;

import static io.github.mango_clark.emirecipeforest.compat.MinecraftNames.INTERMEDIARY_RENDER;

import dev.emi.emi.EmiPort;
import dev.emi.emi.EmiRenderHelper;
import dev.emi.emi.input.EmiInput;
import dev.emi.emi.widget.RecipeButtonWidget;
import dev.emi.emi.widget.RecipeTreeButtonWidget;
import net.minecraft.resources.ResourceLocation;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.Group;

/** Keeps EMI's native recipe-button renderer while selecting RecipeForest's tree-button texture. */
@Mixin(value = RecipeButtonWidget.class, remap = false)
public abstract class RecipeButtonWidgetMixin {
    @Unique
    private static final ResourceLocation RECIPE_FOREST$BUTTONS = EmiPort.id("emi_recipeforest",
            "textures/gui/buttons.png");

    @Group(name = "recipeForest$buttonTexture", min = 1, max = 1)
    @Redirect(method = { "render", INTERMEDIARY_RENDER, "m_88315_" }, at = @At(value = "FIELD",
            target = "Ldev/emi/emi/EmiRenderHelper;BUTTONS:Lnet/minecraft/resources/ResourceLocation;",
            opcode = Opcodes.GETSTATIC), require = 0)
    private ResourceLocation recipeForest$namedTreeButtonTexture() {
        return recipeForest$treeButtonTexture();
    }

    @Group(name = "recipeForest$buttonTexture", min = 1, max = 1)
    @Redirect(method = { "render", INTERMEDIARY_RENDER, "m_88315_" }, at = @At(value = "FIELD",
            target = "Ldev/emi/emi/EmiRenderHelper;BUTTONS:Lnet/minecraft/class_2960;",
            opcode = Opcodes.GETSTATIC), require = 0)
    private ResourceLocation recipeForest$intermediaryTreeButtonTexture() {
        return recipeForest$treeButtonTexture();
    }

    @Unique
    private ResourceLocation recipeForest$treeButtonTexture() {
        return (Object) this instanceof RecipeTreeButtonWidget && !EmiInput.isShiftDown()
                ? RECIPE_FOREST$BUTTONS : EmiRenderHelper.BUTTONS;
    }
}
