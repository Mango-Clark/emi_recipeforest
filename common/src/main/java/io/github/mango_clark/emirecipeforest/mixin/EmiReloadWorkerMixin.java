package io.github.mango_clark.emirecipeforest.mixin;

import io.github.mango_clark.emirecipeforest.forest.ReloadCompletion;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.emi.emi.runtime.EmiReloadManager$ReloadWorker", remap = false)
public abstract class EmiReloadWorkerMixin {
    @Inject(method = "run", at = @At("RETURN"))
    private void recipeForest$recalculateLoadedSidebars(CallbackInfo ci) {
        ReloadCompletion.CLIENT.request();
    }
}
