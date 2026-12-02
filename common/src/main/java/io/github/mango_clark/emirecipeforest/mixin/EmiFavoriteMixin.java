package io.github.mango_clark.emirecipeforest.mixin;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.runtime.EmiFavorite;
import io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EmiFavorite.class, remap = false)
public abstract class EmiFavoriteMixin {
    @Inject(method = "strictEquals", at = @At("HEAD"), cancellable = true)
    private void recipeForest$compareBookmarks(EmiIngredient other, CallbackInfoReturnable<Boolean> cir) {
        String left = ForestBookmarks.bookmarkId((EmiIngredient) (Object) this);
        String right = ForestBookmarks.bookmarkId(other);
        if (left != null || right != null) {
            cir.setReturnValue(left != null && left.equals(right));
        }
    }
}
