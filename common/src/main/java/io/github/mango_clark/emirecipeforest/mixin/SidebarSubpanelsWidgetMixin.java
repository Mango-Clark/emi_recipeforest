package io.github.mango_clark.emirecipeforest.mixin;

import dev.emi.emi.config.ConfigEnum;
import dev.emi.emi.screen.widget.config.SidebarSubpanelsWidget;
import io.github.mango_clark.emirecipeforest.screen.ForestSidebar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SidebarSubpanelsWidget.class, remap = false)
public abstract class SidebarSubpanelsWidgetMixin {
    @Inject(method = {"lambda$updateButtons$0", "lambda$updateButtons$5"}, at = @At("HEAD"), cancellable = true)
    private static void recipeForest$excludeRoots(ConfigEnum value, CallbackInfoReturnable<Boolean> cir) {
        if (value == ForestSidebar.type()) {
            cir.setReturnValue(false);
        }
    }
}
