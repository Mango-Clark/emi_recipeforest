package io.github.mango_clark.emirecipeforest.bookmark;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.search.EmiSearch;
import io.github.mango_clark.emirecipeforest.Constants;
import io.github.mango_clark.emirecipeforest.forest.RootSnapshot;

/** Resolves bookmark previews without changing the current EMI search or forest. */
public final class BookmarkPreview {
    private static final int MAX_CACHED_SEARCHES = 128;
    private static final Map<String, List<EmiStack>> SEARCHES = new LinkedHashMap<>(16, 0.75f, true);
    private static final Map<List<RootSnapshot>, List<EmiStack>> FORESTS = new WeakHashMap<>();
    private static List<? extends EmiIngredient> source;
    private static List<? extends EmiIngredient> sourceSnapshot = List.of();
    private static Set<EmiStack> bakedStacks;

    private BookmarkPreview() {
    }

    /** Clears search results when EMI rebuilds its search data. */
    public static void clear() {
        SEARCHES.clear();
        FORESTS.clear();
        source = null;
        sourceSnapshot = List.of();
        bakedStacks = null;
    }

    /** Returns matching stacks in EMI's current search source order. */
    public static List<EmiStack> search(String query) {
        List<? extends EmiIngredient> currentSource = EmiScreenManager.getSearchSource();
        if (source != currentSource || !sourceSnapshot.equals(currentSource) || bakedStacks != EmiSearch.bakedStacks) {
            clear();
            source = currentSource;
            sourceSnapshot = List.copyOf(currentSource);
            bakedStacks = EmiSearch.bakedStacks;
        }
        if (bakedStacks == null) {
            return List.of();
        }
        List<EmiStack> cached = SEARCHES.get(query);
        if (cached != null) {
            return cached;
        }
        EmiSearch.CompiledQuery compiled = new EmiSearch.CompiledQuery(query);
        List<EmiStack> matches = new ArrayList<>();
        for (EmiIngredient ingredient : currentSource) {
            List<EmiStack> stacks = ingredient.getEmiStacks();
            if (compiled.isEmpty()) {
                matches.addAll(stacks);
            } else if (stacks.size() == 1 && compiled.test(stacks.getFirst())) {
                matches.add(stacks.getFirst());
            }
        }
        List<EmiStack> result = List.copyOf(matches);
        SEARCHES.put(query, result);
        if (SEARCHES.size() > MAX_CACHED_SEARCHES) {
            SEARCHES.remove(SEARCHES.keySet().iterator().next());
        }
        return result;
    }

    /** Returns the surviving saved goal outputs in root order. */
    public static List<EmiStack> forest(List<RootSnapshot> roots) {
        List<EmiStack> cached = FORESTS.get(roots);
        if (cached != null) {
            return cached;
        }
        List<EmiStack> outputs = new ArrayList<>(roots.size());
        for (RootSnapshot root : roots) {
            try {
                EmiStack output = root.previewOutput();
                if (!output.isEmpty()) {
                    outputs.add(output);
                }
            } catch (RuntimeException exception) {
                Constants.LOG.warn("Could not resolve preview for RecipeForest root '{}'", root.recipeId(), exception);
            }
        }
        List<EmiStack> result = List.copyOf(outputs);
        FORESTS.put(roots, result);
        return result;
    }
}
