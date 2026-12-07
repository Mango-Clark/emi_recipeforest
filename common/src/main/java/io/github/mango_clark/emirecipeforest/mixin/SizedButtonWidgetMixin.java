package io.github.mango_clark.emirecipeforest.mixin;

import dev.emi.emi.EmiPort;
import dev.emi.emi.EmiRenderHelper;
import dev.emi.emi.screen.widget.SizedButtonWidget;
import io.github.mango_clark.emirecipeforest.screen.SidebarButtonAccess;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SizedButtonWidget.class, remap = false)
public abstract class SizedButtonWidgetMixin {
    @Shadow protected ResourceLocation texture;

    @Inject(method = {"renderWidget", "method_48579", "m_87963_"}, at = @At("HEAD"))
    private void recipeForest$sidebarTexture(GuiGraphics graphics, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        if ((Object) this instanceof SidebarButtonAccess sidebar) {
            texture = sidebar.recipeForest$isRoots()
                    ? EmiPort.id("emi_recipeforest", "textures/gui/widgets.png") : EmiRenderHelper.WIDGETS;
        }
    }
}
