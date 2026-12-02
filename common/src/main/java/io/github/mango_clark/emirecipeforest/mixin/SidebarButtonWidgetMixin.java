package io.github.mango_clark.emirecipeforest.mixin;

import dev.emi.emi.screen.EmiScreenManager.SidebarPanel;
import dev.emi.emi.screen.widget.SidebarButtonWidget;
import dev.emi.emi.screen.widget.SizedButtonWidget;
import io.github.mango_clark.emirecipeforest.screen.ForestSidebar;
import io.github.mango_clark.emirecipeforest.screen.SidebarButtonAccess;
import net.minecraft.client.gui.components.Button;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = SidebarButtonWidget.class, remap = false)
public abstract class SidebarButtonWidgetMixin extends SizedButtonWidget implements SidebarButtonAccess {
    @Shadow @Final private SidebarPanel panel;

    protected SidebarButtonWidgetMixin(int x, int y, Button.OnPress action) {
        super(x, y, 16, 16, 0, 0, () -> true, action);
    }

    @Override
    public boolean recipeForest$isRoots() {
        return panel.getType() == ForestSidebar.type();
    }

    @Inject(method = "getU", at = @At("HEAD"), cancellable = true)
    private void recipeForest$iconU(int mouseX, int mouseY, CallbackInfoReturnable<Integer> cir) {
        if (recipeForest$isRoots()) {
            cir.setReturnValue(240);
        }
    }

    @Inject(method = "getV", at = @At("HEAD"), cancellable = true)
    private void recipeForest$iconV(int mouseX, int mouseY, CallbackInfoReturnable<Integer> cir) {
        if (panel.getType() == ForestSidebar.type()) {
            cir.setReturnValue(0);
        }
    }
}
