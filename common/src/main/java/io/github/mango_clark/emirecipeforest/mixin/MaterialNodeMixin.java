package io.github.mango_clark.emirecipeforest.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.bom.MaterialNode;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(value = MaterialNode.class, remap = false)
public abstract class MaterialNodeMixin {
    @ModifyExpressionValue(method = "defineRecipe", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/api/stack/EmiIngredient;areEqual(Ldev/emi/emi/api/stack/EmiIngredient;Ldev/emi/emi/api/stack/EmiIngredient;)Z",
            ordinal = 0))
    private boolean recipeForest$matchConsumptionChance(boolean sameIngredient, @Local EmiIngredient input,
            @Local MaterialNode previous) {
        return sameIngredient && Float.compare(input.getChance(), previous.consumeChance) == 0;
    }
}
