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
        EmiIngredient left = ForestBookmarks.bookmark((EmiIngredient) (Object) this);
        EmiIngredient right = ForestBookmarks.bookmark(other);
        if (left != null || right != null) {
            cir.setReturnValue(left != null && right != null && left.getClass() == right.getClass()
                    && ForestBookmarks.bookmarkId(left).equals(ForestBookmarks.bookmarkId(right)));
        }
    }
}
