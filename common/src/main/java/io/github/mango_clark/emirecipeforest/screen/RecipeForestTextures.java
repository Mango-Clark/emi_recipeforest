package io.github.mango_clark.emirecipeforest.screen;

import dev.emi.emi.EmiPort;
import dev.emi.emi.api.render.EmiTexture;
import io.github.mango_clark.emirecipeforest.Constants;
import net.minecraft.resources.ResourceLocation;

/** Shared GUI textures and sprite coordinates used by RecipeForest screens and mixins. */
public final class RecipeForestTextures {
    /** 256x256 sprite sheet; EmiDrawContext's short drawTexture overload matches this size. */
    public static final ResourceLocation WIDGETS = EmiPort.id(Constants.MOD_ID, "textures/gui/widgets.png");

    public static final int ICON_SIZE = 16;
    public static final int FOREST_ICON_U = 0;
    public static final int FOREST_ICON_V = 16;
    public static final int DETAILS_ICON_U = 16;
    public static final int DETAILS_ICON_V = 16;

    public static final int QUANTITY_ICON_V = 0;
    public static final int BOX_ICON_U = 0;
    public static final int STACK_16_ICON_U = 16;
    public static final int STACK_ICON_U = 32;
    public static final int ITEM_ICON_U = 48;

    /** Temporary green and lime markers reserved for saved bookmark cards. */
    public static final EmiTexture SAVED_SEARCH_ICON = new EmiTexture(WIDGETS, 64, 0, ICON_SIZE, ICON_SIZE);
    public static final EmiTexture SAVED_FOREST_ICON = new EmiTexture(WIDGETS, 80, 0, ICON_SIZE, ICON_SIZE);

    private RecipeForestTextures() {
    }
}
