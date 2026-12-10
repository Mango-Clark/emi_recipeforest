package io.github.mango_clark.emirecipeforest.mixin;

import static io.github.mango_clark.emirecipeforest.compat.MinecraftNames.INTERMEDIARY_INIT;
import static io.github.mango_clark.emirecipeforest.compat.MinecraftNames.INTERMEDIARY_KEY_PRESSED;
import static io.github.mango_clark.emirecipeforest.compat.MinecraftNames.INTERMEDIARY_KEY_RELEASED;
import static io.github.mango_clark.emirecipeforest.compat.MinecraftNames.INTERMEDIARY_MOUSE_CLICKED;

import dev.emi.emi.EmiPort;
import dev.emi.emi.input.EmiBind;
import dev.emi.emi.screen.ConfigScreen;
import dev.emi.emi.screen.widget.config.ConfigSearch;
import dev.emi.emi.screen.widget.config.ConfigJumpButton;
import dev.emi.emi.screen.widget.config.GroupNameWidget;
import dev.emi.emi.screen.widget.config.ListWidget;
import dev.emi.emi.screen.widget.config.ListWidget.Entry;
import io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks;
import io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks.ConfigState;
import io.github.mango_clark.emirecipeforest.input.ForestBind;
import io.github.mango_clark.emirecipeforest.screen.RecipeForestTextures;
import io.github.mango_clark.emirecipeforest.screen.widget.RecipeForestConfigWidgets;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Desc;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Adds RecipeForest settings to EMI's native configuration list. */
@Mixin(value = ConfigScreen.class, remap = false)
public abstract class ConfigScreenMixin extends Screen {
    @Shadow
    public ListWidget list;
    @Shadow
    private ConfigSearch search;
    @Shadow
    public EmiBind activeBind;
    @Unique
    private boolean recipeForest$groupCollapsed;
    @Unique
    private boolean recipeForest$forestBindWasActive;
    @Unique
    private boolean recipeForest$anyBindWasActive;
    @Unique
    private ConfigState recipeForest$originalConfig;

    protected ConfigScreenMixin(Component title) {
        super(title);
    }

    @Inject(method = "<init>", at = @At("RETURN"))
    private void recipeForest$captureOriginalConfig(Screen last, CallbackInfo ci) {
        recipeForest$originalConfig = ForestBookmarks.captureConfigState();
    }

    @Inject(method = { "init", INTERMEDIARY_INIT, "m_7856_" }, at = @At("HEAD"))
    private void recipeForest$rememberGroupState(CallbackInfo ci) {
        recipeForest$forestBindWasActive = false;
        recipeForest$anyBindWasActive = false;
        if (list == null) {
            return;
        }
        for (Entry entry : list.children()) {
            if (entry instanceof GroupNameWidget group && RecipeForestConfigWidgets.GROUP_ID.equals(group.id)) {
                recipeForest$groupCollapsed = group.collapsed;
                return;
            }
        }
    }

    @Inject(method = { "init", INTERMEDIARY_INIT, "m_7856_" }, at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/screen/ConfigScreen;addJumpButtons()V"))
    private void recipeForest$addSettingsGroup(CallbackInfo ci) {
        RecipeForestConfigWidgets.addSettings((ConfigScreen) (Object) this, list, search,
                recipeForest$groupCollapsed);
    }

    @ModifyVariable(method = "updateChanges", at = @At("STORE"), ordinal = 0, require = 1)
    private int recipeForest$includeConfigChanges(int emiChanges) {
        return emiChanges + recipeForest$originalConfig.countChanges(ForestBookmarks.captureConfigState());
    }

    @ModifyArg(method = { "init", INTERMEDIARY_INIT, "m_7856_" }, at = @At(value = "INVOKE",
            desc = @Desc(owner = EmiPort.class, value = "newButton", ret = Button.class,
                    args = { int.class, int.class, int.class, int.class, Component.class, Button.OnPress.class }),
            ordinal = 0), index = 5)
    private Button.OnPress recipeForest$includeConfigInRevert(Button.OnPress nativeRevert) {
        return button -> {
            ForestBookmarks.restoreConfigState(recipeForest$originalConfig);
            ForestBind.INSTANCE.reloadFromBookmarks();
            nativeRevert.onPress(button);
        };
    }

    // EMI 1.1.24 stores the available space and first button y in slots 3 and 4.
    @ModifyVariable(method = "addJumpButtons", at = @At("STORE"), index = 3, require = 1, allow = 1)
    private int recipeForest$reserveJumpButtonSpace(int space) {
        return space - RecipeForestTextures.ICON_SIZE * 2;
    }

    @ModifyVariable(method = "addJumpButtons", at = @At("STORE"), index = 4, require = 1, allow = 1)
    private int recipeForest$centerNativeJumpButtons(int y) {
        return y - RecipeForestTextures.ICON_SIZE;
    }

    @Inject(method = "addJumpButtons", at = @At("RETURN"))
    private void recipeForest$addJumpButtons(CallbackInfo ci) {
        for (ConfigJumpButton button : RecipeForestConfigWidgets.createJumpButtons(
                (ConfigScreen) (Object) this)) {
            addRenderableWidget(button);
        }
    }

    @Inject(method = { "keyPressed", INTERMEDIARY_KEY_PRESSED, "m_7933_", "keyReleased", INTERMEDIARY_KEY_RELEASED, "m_7920_" }, at = @At("HEAD"))
    private void recipeForest$trackForestBindKeyStart(int keyCode, int scanCode, int modifiers,
            CallbackInfoReturnable<Boolean> cir) {
        recipeForest$forestBindWasActive |= activeBind == ForestBind.INSTANCE;
        recipeForest$anyBindWasActive |= activeBind != null;
    }

    @Inject(method = { "keyPressed", INTERMEDIARY_KEY_PRESSED, "m_7933_", "keyReleased", INTERMEDIARY_KEY_RELEASED, "m_7920_" }, at = @At("RETURN"))
    private void recipeForest$trackForestBindKeyEnd(int keyCode, int scanCode, int modifiers,
            CallbackInfoReturnable<Boolean> cir) {
        recipeForest$persistFinishedForestBind();
    }

    @Inject(method = { "mouseClicked", INTERMEDIARY_MOUSE_CLICKED, "m_6375_" }, at = @At("HEAD"))
    private void recipeForest$trackForestBindMouseStart(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        recipeForest$forestBindWasActive |= activeBind == ForestBind.INSTANCE;
        recipeForest$anyBindWasActive |= activeBind != null;
    }

    @Inject(method = { "mouseClicked", INTERMEDIARY_MOUSE_CLICKED, "m_6375_" }, at = @At("RETURN"))
    private void recipeForest$trackForestBindMouseEnd(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        recipeForest$persistFinishedForestBind();
    }

    @Unique
    private void recipeForest$persistFinishedForestBind() {
        if (recipeForest$anyBindWasActive && activeBind == null) {
            recipeForest$anyBindWasActive = false;
        }
        if (recipeForest$forestBindWasActive && activeBind != ForestBind.INSTANCE) {
            recipeForest$forestBindWasActive = false;
            ForestBind.INSTANCE.setBinds(ForestBind.INSTANCE.boundKeys.stream()
                    .filter(key -> !key.isUnbound()).toArray(EmiBind.ModifiedKey[]::new));
            ((ConfigScreen) (Object) this).updateChanges();
        }
    }

}
