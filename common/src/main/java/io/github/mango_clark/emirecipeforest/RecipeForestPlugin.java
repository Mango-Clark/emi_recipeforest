package io.github.mango_clark.emirecipeforest;

import dev.emi.emi.api.EmiEntrypoint;
import dev.emi.emi.api.EmiInitRegistry;
import dev.emi.emi.api.EmiPlugin;
import io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks;

@EmiEntrypoint
public final class RecipeForestPlugin implements EmiPlugin {
    @Override
    public void register(dev.emi.emi.api.EmiRegistry registry) {
    }

    @Override
    public void initialize(EmiInitRegistry registry) {
        ForestBookmarks.registerSerializers(registry);
    }
}
