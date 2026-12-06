package io.github.mango_clark.emirecipeforest.mixin;

import dev.emi.emi.runtime.EmiReloadManager;
import dev.emi.emi.screen.EmiScreenManager;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "dev.emi.emi.runtime.EmiReloadManager$ReloadWorker", remap = false)
public abstract class EmiReloadWorkerMixin {
    @Inject(method = "run", at = @At("RETURN"))
    private void recipeForest$recalculateLoadedSidebars(CallbackInfo ci) {
        // EMI has no public reload-completion callback; its worker recalculates before isLoaded becomes true.
        Minecraft.getInstance().execute(() -> {
            if (EmiReloadManager.isLoaded()) {
                EmiScreenManager.forceRecalculate();
            }
        });
    }
}
