package io.github.mango_clark.emirecipeforest.mixin;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.bom.MaterialNode;
import java.util.List;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = MaterialNode.class, remap = false)
public abstract class MaterialNodeMixin {
    @Shadow public List<MaterialNode> children;

    @ModifyExpressionValue(method = "defineRecipe", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/api/stack/EmiIngredient;areEqual(Ldev/emi/emi/api/stack/EmiIngredient;Ldev/emi/emi/api/stack/EmiIngredient;)Z",
            ordinal = 0))
    private boolean recipeForest$matchConsumptionChance(boolean sameIngredient, @Local EmiIngredient input,
            @Local MaterialNode previous) {
        return sameIngredient && Float.compare(input.getChance(), previous.consumeChance) == 0;
    }
    @Inject(method = "defineRecipe", at = @At("RETURN"))
    private void recipeForest$orderConsumptionVariants(EmiRecipe recipe, CallbackInfo ci) {
        if (recipe == null) return;
        // Spend shared inventory on guaranteed inputs first, retaining unrelated input positions.
        for (int i = 1; i < children.size(); i++) {
            MaterialNode current = children.get(i);
            for (int j = 0; j < i; j++) {
                MaterialNode previous = children.get(j);
                if (current.consumeChance > previous.consumeChance
                        && EmiIngredient.areEqual(current.ingredient, previous.ingredient)
                        && EmiIngredient.areEqual(current.remainder, previous.remainder)) {
                    children.set(j, current);
                    current = previous;
                }
            }
            children.set(i, current);
        }
    }
}
