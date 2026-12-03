package io.github.mango_clark.emirecipeforest.mixin;

import static io.github.mango_clark.emirecipeforest.compat.MinecraftNames.INTERMEDIARY_RENDER;

import dev.emi.emi.EmiPort;
import dev.emi.emi.input.EmiInput;
import dev.emi.emi.widget.RecipeButtonWidget;
import dev.emi.emi.widget.RecipeTreeButtonWidget;
import net.minecraft.resources.ResourceLocation;
import org.objectweb.asm.Opcodes;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

/** Keeps EMI's native recipe-button renderer while selecting RecipeForest's tree-button texture. */
@Mixin(value = RecipeButtonWidget.class, remap = false)
public abstract class RecipeButtonWidgetMixin {
    @Unique
    private static final ResourceLocation RECIPE_FOREST$BUTTONS = EmiPort.id("emi_recipeforest",
            "textures/gui/buttons.png");

    @ModifyExpressionValue(method = { "render", INTERMEDIARY_RENDER }, at = {
        @At(value = "FIELD", target = "Ldev/emi/emi/EmiRenderHelper;BUTTONS:Lnet/minecraft/resources/ResourceLocation;",
                opcode = Opcodes.GETSTATIC),
        @At(value = "FIELD", target = "Ldev/emi/emi/EmiRenderHelper;BUTTONS:Lnet/minecraft/class_2960;",
                opcode = Opcodes.GETSTATIC)
    })
    private ResourceLocation recipeForest$treeButtonTexture(ResourceLocation nativeTexture) {
        return (Object) this instanceof RecipeTreeButtonWidget && !EmiInput.isShiftDown()
                ? RECIPE_FOREST$BUTTONS
                : nativeTexture;
    }
}
