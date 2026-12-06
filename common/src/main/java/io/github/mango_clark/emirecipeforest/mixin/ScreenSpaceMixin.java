package io.github.mango_clark.emirecipeforest.mixin;

import java.util.List;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.screen.EmiScreenManager.ScreenSpace;
import io.github.mango_clark.emirecipeforest.screen.ForestSidebar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = ScreenSpace.class, remap = false)
public abstract class ScreenSpaceMixin {
    @Shadow public abstract SidebarType getType();

    @Inject(method = "getStacks", at = @At("HEAD"), cancellable = true)
    private void recipeForest$roots(CallbackInfoReturnable<List<? extends EmiIngredient>> cir) {
        if (getType() == ForestSidebar.type()) {
            cir.setReturnValue(ForestSidebar.rootCards());
        }
    }
}
