package io.github.mango_clark.emirecipeforest.mixin;

import dev.emi.emi.runtime.EmiReloadManager;
import dev.emi.emi.screen.EmiScreenManager;
import io.github.mango_clark.emirecipeforest.forest.ReloadCompletion;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Minecraft.class)
public abstract class MinecraftReloadMixin {
    @Inject(method = "tick", at = @At("TAIL"))
    private void recipeForest$finishReload(CallbackInfo ci) {
        ReloadCompletion.CLIENT.consume(EmiReloadManager::isLoaded, EmiScreenManager::forceRecalculate);
    }
}
