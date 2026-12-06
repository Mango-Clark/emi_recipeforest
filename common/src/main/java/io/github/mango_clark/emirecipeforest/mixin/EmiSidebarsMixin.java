package io.github.mango_clark.emirecipeforest.mixin;

import java.util.List;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.runtime.EmiSidebars;
import io.github.mango_clark.emirecipeforest.screen.ForestSidebar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EmiSidebars.class, remap = false)
public abstract class EmiSidebarsMixin {
    @Inject(method = "getStacks", at = @At("HEAD"), cancellable = true)
    private static void recipeForest$roots(SidebarType type, CallbackInfoReturnable<List<? extends EmiIngredient>> cir) {
        if (type == ForestSidebar.type()) {
            cir.setReturnValue(ForestSidebar.rootCards());
        }
    }
}
