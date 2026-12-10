package io.github.mango_clark.emirecipeforest.forest;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonPrimitive;

import dev.emi.emi.EmiPort;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.recipe.EmiResolutionRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import dev.emi.emi.bom.FoldState;
import dev.emi.emi.bom.MaterialNode;
import dev.emi.emi.bom.MaterialTree;
import io.github.mango_clark.emirecipeforest.Constants;

/** Data needed to rebuild one root using the current EMI recipe registry. */
public final class RootSnapshot {
    private final String recipeId;
    private final long batches;
    private final JsonElement goal;
    private final List<ResolutionSnapshot> resolutions;
    private final Map<String, FoldState> folds;
    private final Map<String, FoldKey> foldKeys;

    private RootSnapshot(String recipeId, long batches, JsonElement goal, List<ResolutionSnapshot> resolutions,
            Map<String, FoldState> folds, Map<String, FoldKey> foldKeys) {
        this.recipeId = recipeId;
        this.batches = batches;
        this.goal = goal == null ? null : goal.deepCopy();
        this.resolutions = List.copyOf(resolutions);
        // Preserve the saved field order so legacy bookmark migration IDs survive a restart.
        this.folds = Collections.unmodifiableMap(new LinkedHashMap<>(folds));
        this.foldKeys = foldKeys == null ? null : Collections.unmodifiableMap(new LinkedHashMap<>(foldKeys));
    }

    /** Captures a live root, or returns null when the root has no recipe ID. */
    public static RootSnapshot capture(MaterialTree tree) {
        if (tree == null || tree.goal == null || tree.goal.recipe == null || tree.goal.recipe.getId() == null) {
            return null;
        }
        List<ResolutionSnapshot> resolutions = new ArrayList<>();
        for (Map.Entry<EmiIngredient, EmiRecipe> entry : tree.resolutions.entrySet()) {
            ResolutionSnapshot snapshot = ResolutionSnapshot.capture(entry.getKey(), entry.getValue());
            if (snapshot != null) {
                resolutions.add(snapshot);
            }
        }
        Map<String, FoldState> folds = new LinkedHashMap<>();
        Map<String, FoldKey> foldKeys = new LinkedHashMap<>();
        captureFolds(tree.goal, "", folds, foldKeys);
        List<EmiStack> outputs = tree.goal.recipe.getOutputs();
        JsonElement goal = null;
        if (outputs.size() != 1 || !outputs.getFirst().equals(tree.goal.ingredient)) {
            goal = EmiIngredientSerializer.getSerialized(tree.goal.ingredient);
            // An empty encoding keeps an unsupported goal distinct from the legacy first-output default.
            if (goal == null) goal = new JsonPrimitive("");
        }
        return new RootSnapshot(tree.goal.recipe.getId().toString(), tree.batches, goal, resolutions, folds, foldKeys);
    }

    /** Reads the root format used in saved bookmark files. */
    public static RootSnapshot fromJson(JsonObject object) {
        if (!object.has("recipe")) {
            return null;
        }
        List<ResolutionSnapshot> resolutions = new ArrayList<>();
        JsonElement entries = object.get("resolutions");
        for (JsonElement element : entries != null && entries.isJsonArray()
                ? entries.getAsJsonArray() : new JsonArray()) {
            if (element.isJsonObject()) {
                ResolutionSnapshot snapshot = ResolutionSnapshot.fromJson(element.getAsJsonObject());
                if (snapshot != null) {
                    resolutions.add(snapshot);
                }
            }
        }
        Map<String, FoldState> folds = new LinkedHashMap<>();
        JsonObject foldObject = object.has("folds") && object.get("folds").isJsonObject()
            ? object.getAsJsonObject("folds") : new JsonObject();
        for (String path : foldObject.keySet()) {
            try {
                folds.put(path, FoldState.valueOf(foldObject.get(path).getAsString()));
            } catch (IllegalArgumentException ignored) {
                // Unknown future fold state: retain the default.
            }
        }
        Map<String, FoldKey> foldKeys = null;
        if (object.has("foldKeys")) {
            foldKeys = new LinkedHashMap<>();
            JsonObject keys = object.getAsJsonObject("foldKeys");
            for (String path : keys.keySet()) {
                JsonObject key = keys.getAsJsonObject(path);
                foldKeys.put(path, new FoldKey(key.get("ingredient"), key.get("occurrence").getAsInt()));
            }
        }
        return new RootSnapshot(object.get("recipe").getAsString(),
                readBatches(object), object.get("goal"), resolutions, folds, foldKeys);
    }

    private static long readBatches(JsonObject object) {
        try {
            return Math.max(1, object.get("batches").getAsLong());
        } catch (RuntimeException exception) {
            return 1;
        }
    }

    /** Writes the existing bookmark root format. */
    public JsonObject toJson() {
        JsonObject object = new JsonObject();
        object.addProperty("recipe", recipeId);
        object.addProperty("batches", batches);
        if (goal != null) {
            object.add("goal", goal.deepCopy());
        }
        JsonArray resolutionJson = new JsonArray();
        for (ResolutionSnapshot resolution : resolutions) {
            resolutionJson.add(resolution.toJson());
        }
        object.add("resolutions", resolutionJson);
        JsonObject foldJson = new JsonObject();
        folds.forEach((path, state) -> foldJson.addProperty(path, state.name()));
        object.add("folds", foldJson);
        if (foldKeys != null) {
            JsonObject keys = new JsonObject();
            foldKeys.forEach((path, key) -> {
                JsonObject value = new JsonObject();
                value.add("ingredient", key.ingredient.deepCopy());
                value.addProperty("occurrence", key.occurrence);
                keys.add(path, value);
            });
            object.add("foldKeys", keys);
        }
        return object;
    }

    /** @return identifier of the captured root recipe */
    public String recipeId() {
        return recipeId;
    }

    /** Returns the saved goal output without rebuilding the material tree. */
    public EmiStack previewOutput() {
        EmiRecipe recipe = EmiApi.getRecipeManager().getRecipe(EmiPort.id(recipeId));
        return selectOutput(recipe);
    }

    private EmiStack selectOutput(EmiRecipe recipe) {
        if (recipe == null || !recipe.supportsRecipeTree() || recipe.getOutputs().isEmpty()) {
            return EmiStack.EMPTY;
        }
        if (goal == null) {
            return recipe.getOutputs().getFirst();
        }
        if (goal.isJsonPrimitive() && goal.getAsString().isEmpty()) {
            return EmiStack.EMPTY;
        }
        EmiIngredient savedGoal = EmiIngredientSerializer.getDeserialized(goal.deepCopy());
        return savedGoal.isEmpty() ? EmiStack.EMPTY
                : recipe.getOutputs().stream().filter(savedGoal::equals).findFirst().orElse(EmiStack.EMPTY);
    }

    /** Rebuilds this root, or returns null when its recipe or goal is missing or unsupported. */
    public MaterialTree restore() {
        EmiRecipe recipe = EmiApi.getRecipeManager().getRecipe(EmiPort.id(recipeId));
        EmiStack output = selectOutput(recipe);
        if (output.isEmpty()) {
            return null;
        }
        MaterialTree tree = new MaterialTree(recipe);
        if (!output.equals(tree.goal.ingredient)) {
            tree.goal = new MaterialNode(output);
            tree.goal.defineRecipe(recipe);
            tree.recalculate();
        }
        tree.batches = Math.max(1, batches);
        restoreResolutions(tree);
        restoreFolds(tree.goal);
        return tree;
    }

    private void restoreResolutions(MaterialTree tree) {
        for (ResolutionSnapshot snapshot : resolutions) {
            try {
                snapshot.restore(tree);
            } catch (RuntimeException exception) {
                Constants.LOG.warn("Skipping malformed resolution in RecipeForest root '{}'", recipeId, exception);
            }
        }
    }

    private void restoreFolds(MaterialNode root) {
        folds.forEach((path, state) -> {
            MaterialNode node = foldKeys == null ? findNode(root, path) : findNodeByIngredient(root, path);
            if (node != null) {
                node.state = state;
            }
        });
    }

    private static void captureFolds(MaterialNode node, String path, Map<String, FoldState> folds,
            Map<String, FoldKey> foldKeys) {
        folds.put(path, node.state);
        if (node.children != null) {
            for (int i = 0; i < node.children.size(); i++) {
                MaterialNode child = node.children.get(i);
                String childPath = path.isEmpty() ? Integer.toString(i) : path + '/' + i;
                JsonElement ingredient = EmiIngredientSerializer.getSerialized(child.ingredient);
                if (ingredient != null) {
                    int occurrence = 0;
                    for (int j = 0; j < i; j++) {
                        if (Objects.equals(node.children.get(j).ingredient, child.ingredient)) occurrence++;
                    }
                    foldKeys.put(childPath, new FoldKey(ingredient, occurrence));
                }
                captureFolds(child, childPath, folds, foldKeys);
            }
        }
    }

    private MaterialNode findNodeByIngredient(MaterialNode node, String path) {
        if (path.isEmpty()) return node;
        String prefix = "";
        for (String part : path.split("/")) {
            prefix = prefix.isEmpty() ? part : prefix + '/' + part;
            FoldKey key = foldKeys.get(prefix);
            if (key == null || node.children == null) return null;
            EmiIngredient ingredient = EmiIngredientSerializer.getDeserialized(key.ingredient.deepCopy());
            int occurrence = key.occurrence;
            MaterialNode match = null;
            for (MaterialNode child : node.children) {
                if (Objects.equals(child.ingredient, ingredient) && occurrence-- == 0) {
                    match = child;
                    break;
                }
            }
            if (match == null) return null;
            node = match;
        }
        return node;
    }

    private record FoldKey(JsonElement ingredient, int occurrence) {
        private FoldKey {
            ingredient = Objects.requireNonNull(ingredient).deepCopy();
            if (occurrence < 0) throw new IllegalArgumentException("Negative fold key occurrence");
        }
    }

    private static MaterialNode findNode(MaterialNode node, String path) {
        if (path.isEmpty()) {
            return node;
        }
        for (String part : path.split("/")) {
            if (node.children == null) {
                return null;
            }
            try {
                int index = Integer.parseInt(part);
                if (index < 0 || index >= node.children.size()) {
                    return null;
                }
                node = node.children.get(index);
            } catch (NumberFormatException exception) {
                return null;
            }
        }
        return node;
    }

    private static final class ResolutionSnapshot {
        private final JsonElement ingredient;
        private final String recipeId;
        private final JsonElement selectedStack;

        private ResolutionSnapshot(JsonElement ingredient, String recipeId, JsonElement selectedStack) {
            this.ingredient = ingredient.deepCopy();
            this.recipeId = recipeId;
            this.selectedStack = selectedStack == null ? null : selectedStack.deepCopy();
        }

        private static ResolutionSnapshot capture(EmiIngredient ingredient, EmiRecipe recipe) {
            JsonElement ingredientJson = EmiIngredientSerializer.getSerialized(ingredient);
            if (ingredientJson == null) {
                return null;
            }
            if (recipe == null) {
                return new ResolutionSnapshot(ingredientJson, null, null);
            }
            if (recipe instanceof EmiResolutionRecipe resolution) {
                JsonElement stackJson = EmiIngredientSerializer.getSerialized(resolution.stack);
                return stackJson == null ? null : new ResolutionSnapshot(ingredientJson, null, stackJson);
            }
            return recipe.getId() == null ? null
                : new ResolutionSnapshot(ingredientJson, recipe.getId().toString(), null);
        }

        private static ResolutionSnapshot fromJson(JsonObject object) {
            if (!object.has("ingredient")) {
                return null;
            }
            String recipeId = object.has("recipe") ? object.get("recipe").getAsString() : null;
            JsonElement stack = object.has("stack") ? object.get("stack") : null;
            return new ResolutionSnapshot(object.get("ingredient"), recipeId, stack);
        }

        private JsonObject toJson() {
            JsonObject object = new JsonObject();
            object.add("ingredient", ingredient.deepCopy());
            if (recipeId != null) {
                object.addProperty("recipe", recipeId);
            }
            if (selectedStack != null) {
                object.add("stack", selectedStack.deepCopy());
            }
            return object;
        }

        private void restore(MaterialTree tree) {
            EmiIngredient key = EmiIngredientSerializer.getDeserialized(ingredient.deepCopy());
            if (key.isEmpty()) {
                return;
            }
            EmiRecipe recipe = null;
            if (selectedStack != null) {
                EmiIngredient stack = EmiIngredientSerializer.getDeserialized(selectedStack.deepCopy());
                if (!stack.isEmpty() && stack.getEmiStacks().size() == 1) {
                    recipe = new EmiResolutionRecipe(key, stack.getEmiStacks().get(0));
                } else {
                    return;
                }
            } else if (recipeId != null) {
                recipe = EmiApi.getRecipeManager().getRecipe(EmiPort.id(recipeId));
                if (recipe == null) {
                    return;
                }
            }
            tree.addResolution(key, recipe);
        }
    }
}
