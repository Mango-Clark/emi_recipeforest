package io.github.mango_clark.emirecipeforest.test;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.ToLongFunction;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import io.github.mango_clark.emirecipeforest.forest.QuantityDisplay;
import io.github.mango_clark.emirecipeforest.forest.QuantityDisplay.DisplayMode;

class ForestBehaviorTest {
    private static IsolatedEmiRuntime runtime;
    private static Class<?> manager;

    @TempDir
    Path gameDirectory;

    @BeforeAll
    static void createRuntime() throws Exception {
        runtime = new IsolatedEmiRuntime();
        manager = runtime.type("io.github.mango_clark.emirecipeforest.forest.ForestManager");
    }

    @AfterAll
    static void closeRuntime() throws Exception {
        runtime.close();
    }

    @BeforeEach
    void resetForest() throws Exception {
        Object minecraft = call(runtime.type("net.minecraft.client.Minecraft"), "getInstance", types());
        field(minecraft, "gameDirectory", gameDirectory.toFile());
        ((List<?>) runtime.type("dev.emi.emi.runtime.EmiFavorites").getField("favorites").get(null)).clear();
        call(manager, "clear", types());
        call(runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks"), "load", types());
    }

    @Test
    void forestChangesInvalidateEmiInventorySnapshot() throws Exception {
        Object recipe = runtime.recipe("test:refresh", runtime.stack("output", 1), List.of());
        Object tree = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        Class<?> inventory = runtime.type("dev.emi.emi.api.recipe.EmiPlayerInventory");
        var lastInventory = runtime.type("dev.emi.emi.screen.EmiScreenManager").getField("lastPlayerInventory");
        Object snapshot = inventory.getConstructor(List.class).newInstance(List.of());
        lastInventory.set(null, snapshot);
        call(manager, "setCraftingMode", types(boolean.class), true);
        assertNull(lastInventory.get(null));
        lastInventory.set(null, snapshot);
        call(manager, "tryChangeBatches", types(List.class, ToLongFunction.class), List.of(tree),
                (ToLongFunction<Object>) ignored -> 2L);
        assertNull(lastInventory.get(null));
        lastInventory.set(null, snapshot);
        call(manager, "setCraftingMode", types(boolean.class), false);
        assertNull(lastInventory.get(null));
    }

    @Test
    void forestAllowsDuplicateRootsAndKeepsSelectionInsideRemovalBoundaries() throws Exception {
        Object output = runtime.stack("plank", 1);
        Object recipe = runtime.recipe("test:plank", output, List.of());

        assertTrue((boolean) call(manager, "isEmpty", types()));
        Object first = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        Object duplicate = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        assertEquals(2, call(manager, "size", types()));
        assertNotSame(first, duplicate);
        assertEquals(1, call(manager, "getSelectedIndex", types()));

        assertFalse((boolean) call(manager, "select", types(int.class), -1));
        assertFalse((boolean) call(manager, "select", types(int.class), 2));
        assertTrue((boolean) call(manager, "select", types(int.class), 0));
        assertNull(call(manager, "remove", types(int.class), 2));
        assertSame(first, call(manager, "remove", types(int.class), 0));
        assertEquals(0, call(manager, "getSelectedIndex", types()));
        assertSame(duplicate, call(manager, "remove", types(int.class), 0));
        assertTrue((boolean) call(manager, "isEmpty", types()));
        assertEquals(-1, call(manager, "getSelectedIndex", types()));
    }

    @Test
    void listLengthDoesNotLimitRootsAndPersists() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        call(bookmarks, "setListLength", types(int.class), 2);

        Object recipe = runtime.recipe("test:limited", runtime.stack("limited", 1), List.of());
        assertNotSame(null, call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe));
        assertNotSame(null, call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe));
        assertNotSame(null, call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe));
        assertEquals(3, call(manager, "size", types()));
        assertTrue((boolean) call(manager, "containsRecipe", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe));
        assertTrue((boolean) call(manager, "containsRecipe", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:limited", runtime.stack("replacement", 1), List.of())));
        assertFalse((boolean) call(manager, "containsRecipe", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:other", runtime.stack("other", 1), List.of())));

        call(bookmarks, "setListLength", types(int.class), 1);
        assertEquals(1, call(bookmarks, "getListLength", types()));

        call(bookmarks, "load", types());
        assertEquals(1, call(bookmarks, "getListLength", types()));

        Object legacyRoot = jsonObject();
        addProperty(legacyRoot, "schema", 2);
        Object legacySettings = jsonObject();
        addProperty(legacySettings, "maxRoots", 4);
        jsonAdd(legacyRoot, "settings", legacySettings);
        jsonAdd(legacyRoot, "searches", jsonArray());
        jsonAdd(legacyRoot, "trees", jsonArray());
        Path config = gameDirectory.resolve("config/emi_recipeforest.json");
        Files.createDirectories(config.getParent());
        Files.writeString(config, gsonString(legacyRoot));
        call(bookmarks, "load", types());
        assertEquals(4, call(bookmarks, "getListLength", types()));

        call(bookmarks, "setListLength", types(int.class), 3);
        Field gsonValues = runtime.type("com.google.gson.Gson").getDeclaredField("VALUES");
        gsonValues.setAccessible(true);
        Object savedRoot = ((Map<?, ?>) gsonValues.get(null)).get(Files.readString(config));
        Object savedSettings = invoke(savedRoot, "getAsJsonObject", types(String.class), "settings");
        assertTrue((boolean) invoke(savedSettings, "has", types(String.class), "listLength"));
        assertFalse((boolean) invoke(savedSettings, "has", types(String.class), "maxRoots"));
    }

    @Test
    void savedCardsShareOnePersistentOrderAndMigrateLegacyLists() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Class<?> ingredient = runtime.type("dev.emi.emi.api.stack.EmiIngredient");
        Class<?> search = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$SearchBookmark");
        Class<?> tree = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$TreeBookmark");

        Object first = call(bookmarks, "addSearch", types(String.class), "first search");
        Object second = call(bookmarks, "addSearch", types(String.class), "second search");
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:saved-order", runtime.stack("saved-order", 1), List.of()));
        Object forest = call(bookmarks, "addTree", types(String.class), "Saved forest");

        assertEquals(List.of(first, second), call(bookmarks, "searches", types()));
        assertEquals(List.of(forest), call(bookmarks, "trees", types()));
        List<?> cards = List.of(forest, second, first);
        Method toJson = tree.getDeclaredMethod("toJson");
        toJson.setAccessible(true);
        Object legacyRoot = jsonObject();
        addProperty(legacyRoot, "schema", 2);
        jsonAdd(legacyRoot, "settings", jsonObject());
        Object searches = jsonArray();
        jsonArrayAdd(searches, jsonPrimitive("legacy one"));
        jsonArrayAdd(searches, jsonPrimitive("legacy two"));
        jsonAdd(legacyRoot, "searches", searches);
        Object trees = jsonArray();
        jsonArrayAdd(trees, toJson.invoke(cards.get(0)));
        jsonAdd(legacyRoot, "trees", trees);
        Path config = gameDirectory.resolve("config/emi_recipeforest.json");
        Files.createDirectories(config.getParent());
        Files.writeString(config, gsonString(legacyRoot));

        Class<?> persistent = runtime.type("dev.emi.emi.runtime.EmiPersistentData");
        Files.deleteIfExists(((java.io.File) persistent.getField("FILE").get(null)).toPath());
        persistent.getField("fail").setBoolean(null, true);
        call(bookmarks, "load", types());
        assertEquals(6, ((List<?>) runtime.type("dev.emi.emi.runtime.EmiFavorites")
                .getField("favorites").get(null)).size());
        persistent.getField("fail").setBoolean(null, false);
        call(bookmarks, "load", types());
        cards = (List<?>) call(bookmarks, "cards", types());
        assertEquals("legacy one", call(search, cards.get(0), "query", types()));
        assertEquals("legacy two", call(search, cards.get(1), "query", types()));
        assertEquals("Saved forest", call(tree, cards.get(2), "name", types()));
        Field gsonValues = runtime.type("com.google.gson.Gson").getDeclaredField("VALUES");
        gsonValues.setAccessible(true);
        Object migratedRoot = ((Map<?, ?>) gsonValues.get(null)).get(Files.readString(config));
        assertEquals(3, invoke(invoke(migratedRoot, "get", types(String.class), "schema"),
                "getAsInt", types()));
        assertTrue((boolean) invoke(migratedRoot, "has", types(String.class), "bookmarks"));
        assertFalse((boolean) invoke(migratedRoot, "has", types(String.class), "searches"));
        assertFalse((boolean) invoke(migratedRoot, "has", types(String.class), "trees"));
        @SuppressWarnings("unchecked")
        List<Object> favorites = (List<Object>) runtime.type("dev.emi.emi.runtime.EmiFavorites")
                .getField("favorites").get(null);
        assertEquals(6, favorites.size());
        favorites.remove(3);
        call(bookmarks, "load", types());
        assertEquals(5, favorites.size(), "completed migration must not restore a deleted favorite");
    }

    @Test
    void backgroundBookmarkReloadSerializesWithSearchAndSettingWrites() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Object minecraft = call(runtime.type("net.minecraft.client.Minecraft"), "getInstance", types());
        call(bookmarks, "addSearch", types(String.class), "first search");

        var worker = Executors.newSingleThreadExecutor();
        try {
            var reload = worker.submit(() -> call(bookmarks, "load", types()));
            Runnable task = (Runnable) invoke(minecraft, "awaitTask", types());
            assertNotNull(task);
            try {
                call(bookmarks, "addSearch", types(String.class), "second search");
                call(bookmarks, "setListLength", types(int.class), 12);
            } finally {
                task.run();
            }
            reload.get(5, TimeUnit.SECONDS);
        } finally {
            worker.shutdownNow();
        }

        List<?> searches = (List<?>) call(bookmarks, "searches", types());
        assertEquals(2, searches.size());
        assertEquals("first search", invoke(searches.get(0), "query", types()));
        assertEquals("second search", invoke(searches.get(1), "query", types()));
        assertEquals(12, call(bookmarks, "getListLength", types()));
    }

    @Test
    void resetSavesAllSettingsTogetherAndRetriesRejectedWrite() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Object defaults = call(bookmarks, "captureConfigState", types());
        Class<?> scope = runtime.type(bookmarks.getName() + "$ResolutionScope");
        Class<?> layout = runtime.type(bookmarks.getName() + "$RootLayout");
        Class<?> quantity = runtime.type(bookmarks.getName() + "$QuantityMode");
        call(bookmarks, "setResolutionScope", types(scope), enumConstant(scope, "SELECTED_ROOT"));
        call(bookmarks, "setRootLayout", types(layout), enumConstant(layout, "GRID"));
        call(bookmarks, "setQuantityMode", types(quantity), enumConstant(quantity, "TEXT"));
        call(bookmarks, "setForestKeyCode", types(int.class), 71);
        call(bookmarks, "setBoxEnabled", types(boolean.class), false);
        call(bookmarks, "setStacksPerBox", types(int.class), 9);
        call(bookmarks, "setRootGridSize", types(int.class, int.class), 6, 4);
        call(bookmarks, "setListLength", types(int.class), 12);
        Object previous = call(bookmarks, "captureConfigState", types());
        assertEquals(8, invoke(defaults, "countChanges", types(previous.getClass()), previous));

        Path config = gameDirectory.resolve("config/emi_recipeforest.json");
        String original = Files.readString(config);
        Path blocked = Files.createDirectory(config.resolveSibling("emi_recipeforest.json.tmp"));
        call(bookmarks, "resetConfig", types());
        assertEquals(defaults, call(bookmarks, "captureConfigState", types()));
        assertEquals(original, Files.readString(config));
        Class<?> forestBind = runtime.type("io.github.mango_clark.emirecipeforest.input.ForestBind");
        var bind = forestBind.getField("INSTANCE").get(null);
        call(runtime.type("dev.emi.emi.input.EmiInput"), "setCurrentModifiers", types(int.class), 0);
        assertTrue((boolean) invoke(bind, "matchesKey", types(int.class, int.class), 70, 0));

        Files.delete(blocked);
        var writes = runtime.type("com.google.gson.Gson").getDeclaredField("nextId");
        writes.setAccessible(true);
        int before = writes.getInt(null);
        call(bookmarks, "load", types());
        assertEquals(before + 1, writes.getInt(null));
        assertEquals(defaults, call(bookmarks, "captureConfigState", types()));
        assertFalse(Files.exists(blocked));

        call(bookmarks, "restoreConfigState", types(previous.getClass()), previous);
        before = writes.getInt(null);
        call(bookmarks, "resetConfig", types());
        assertEquals(before + 1, writes.getInt(null));
        call(bookmarks, "load", types());
        assertEquals(defaults, call(bookmarks, "captureConfigState", types()));
    }

    @Test
    void configSnapshotCountsAndRevertsRecipeForestChanges() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Object original = call(bookmarks, "captureConfigState", types());

        call(bookmarks, "setBoxEnabled", types(boolean.class), false);
        call(bookmarks, "setRootGridSize", types(int.class, int.class), 3, 4);
        call(bookmarks, "setListLength", types(int.class), 12);
        Object changed = call(bookmarks, "captureConfigState", types());
        assertEquals(3, invoke(original, "countChanges", types(changed.getClass()), changed));

        call(bookmarks, "restoreConfigState", types(original.getClass()), original);
        assertEquals(0, invoke(original, "countChanges", types(original.getClass()),
                call(bookmarks, "captureConfigState", types())));
        assertTrue((boolean) call(bookmarks, "isBoxEnabled", types()));
        assertEquals(8, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(2, call(bookmarks, "getRootGridRows", types()));
        assertEquals(64, call(bookmarks, "getListLength", types()));

        call(bookmarks, "load", types());
        assertTrue((boolean) call(bookmarks, "isBoxEnabled", types()));
        assertEquals(8, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(2, call(bookmarks, "getRootGridRows", types()));
        assertEquals(64, call(bookmarks, "getListLength", types()));
    }

    @Test
    void movingRootsPreservesOrderAndSelectedTreeIdentity() throws Exception {
        Object first = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:first", runtime.stack("first", 1), List.of()));
        Object second = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:second", runtime.stack("second", 1), List.of()));
        Object third = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:third", runtime.stack("third", 1), List.of()));
        call(manager, "select", types(int.class), 1);

        assertFalse((boolean) call(manager, "move", types(int.class, int.class), -1, 0));
        assertFalse((boolean) call(manager, "move", types(int.class, int.class), 0, 3));
        assertTrue((boolean) call(manager, "move", types(int.class, int.class), 0, 2));
        assertEquals(List.of(second, third, first), call(manager, "getTrees", types()));
        assertSame(second, call(manager, "getSelectedTree", types()));
        assertEquals(0, call(manager, "getSelectedIndex", types()));

        assertTrue((boolean) call(manager, "move", types(int.class, int.class), 0, 2));
        assertEquals(List.of(third, first, second), call(manager, "getTrees", types()));
        assertSame(second, call(manager, "getSelectedTree", types()));
        assertEquals(2, call(manager, "getSelectedIndex", types()));
        assertTrue((boolean) call(manager, "move", types(int.class, int.class), 2, 2));
    }

    @Test
    void removingRootsPreservesSelectionIdentityAndChoosesNearestNeighbor() throws Exception {
        Object first = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:first", runtime.stack("first", 1), List.of()));
        Object second = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:second", runtime.stack("second", 1), List.of()));
        Object third = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:third", runtime.stack("third", 1), List.of()));
        Object fourth = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:fourth", runtime.stack("fourth", 1), List.of()));
        Object fifth = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:fifth", runtime.stack("fifth", 1), List.of()));
        call(manager, "select", types(int.class), 2);

        assertSame(first, call(manager, "remove", types(int.class), 0));
        assertSame(third, call(manager, "getSelectedTree", types()));
        assertEquals(1, call(manager, "getSelectedIndex", types()));

        assertSame(fifth, call(manager, "remove", types(int.class), 3));
        assertSame(third, call(manager, "getSelectedTree", types()));
        assertEquals(1, call(manager, "getSelectedIndex", types()));

        assertSame(third, call(manager, "remove", types(int.class), 1));
        assertSame(fourth, call(manager, "getSelectedTree", types()));
        assertEquals(1, call(manager, "getSelectedIndex", types()));

        assertSame(fourth, call(manager, "remove", types(int.class), 1));
        assertSame(second, call(manager, "getSelectedTree", types()));
        assertEquals(0, call(manager, "getSelectedIndex", types()));

        assertSame(second, call(manager, "remove", types(int.class), 0));
        assertTrue((boolean) call(manager, "isEmpty", types()));
        assertNull(call(manager, "getSelectedTree", types()));
        assertEquals(-1, call(manager, "getSelectedIndex", types()));
    }

    @Test
    void soloReplacementClearsForestAndCraftingMode() throws Exception {
        Object firstRecipe = runtime.recipe("test:first", runtime.stack("first", 1), List.of());
        Object soloRecipe = runtime.recipe("test:solo", runtime.stack("solo", 1), List.of());
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), firstRecipe);
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), firstRecipe);
        call(manager, "setCraftingMode", types(boolean.class), true);

        call(manager, "replaceSolo", types("dev.emi.emi.api.recipe.EmiRecipe"), soloRecipe);

        assertEquals(1, call(manager, "size", types()));
        assertEquals(0, call(manager, "getSelectedIndex", types()));
        assertFalse((boolean) call(manager, "isCraftingMode", types()));
        Object selected = call(manager, "getSelectedTree", types());
        assertSame(soloRecipe, field(field(selected, "goal"), "recipe"));
    }

    @Test
    void resolvingAnotherIngredientKeepsFoldedBranches() throws Exception {
        Object left = runtime.stack("left", 1);
        Object right = runtime.stack("right", 1);
        Object extra = runtime.stack("extra", 1);
        Object expanded = runtime.stack("expanded", 1);
        Object tree = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:fold-root", runtime.stack("result", 1), List.of(left, right, extra, expanded)));
        Class<?> node = runtime.type("dev.emi.emi.bom.MaterialNode");
        Class<?> fold = runtime.type("dev.emi.emi.bom.FoldState");
        Object goal = field(tree, "goal");
        List<?> children = (List<?>) field(goal, "children");
        node.getField("state").set(children.get(0), enumConstant(fold, "COLLAPSED"));
        node.getField("state").set(children.get(2), enumConstant(fold, "COLLAPSED"));
        node.getField("state").set(children.get(3), enumConstant(fold, "EXPANDED"));
        Class<?> scope = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$ResolutionScope");
        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient", "dev.emi.emi.api.recipe.EmiRecipe", scope),
                right, runtime.recipe("test:fold-right", right, List.of()), enumConstant(scope, "ALL_ROOTS"));
        Object rebuilt = field(tree, "goal");
        List<?> rebuiltChildren = (List<?>) field(rebuilt, "children");
        assertEquals(enumConstant(fold, "COLLAPSED"), field(rebuiltChildren.get(0), "state"));
        assertEquals(enumConstant(fold, "COLLAPSED"), field(rebuiltChildren.get(2), "state"));
        assertEquals(enumConstant(fold, "EXPANDED"), field(rebuiltChildren.get(3), "state"));
    }

    @Test
    void resolutionScopeDistinguishesSelectedTreeFromWholeForest() throws Exception {
        Class<?> scope = runtime.type(
                "io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$ResolutionScope");
        Object resolution = runtime.recipe("test:resolution", runtime.stack("resolved", 1), List.of());
        Object ingredient = runtime.stack("ore", 1);
        Object first = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:first", runtime.stack("first", 1), List.of(ingredient)));
        Object middle = runtime.stack("middle", 1);
        Object second = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:second", runtime.stack("second", 1), List.of(middle)));
        Object middleRecipe = runtime.recipe("test:middle", middle, List.of(ingredient));
        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", scope), middle, middleRecipe, enumConstant(scope, "SELECTED_ROOT"));
        Object third = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:third", runtime.stack("third", 1), List.of(runtime.stack("other", 1))));
        call(manager, "select", types(int.class), 0);

        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", scope), ingredient, resolution,
                enumConstant(scope, "SELECTED_ROOT"));
        assertSame(resolution, castMap(field(first, "resolutions")).get(ingredient));
        assertFalse(castMap(field(second, "resolutions")).containsKey(ingredient));
        assertTrue(castMap(field(third, "resolutions")).isEmpty());
        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", scope), ingredient, null,
                enumConstant(scope, "SELECTED_ROOT"));
        assertTrue(castMap(field(first, "resolutions")).containsKey(ingredient));
        assertNull(castMap(field(first, "resolutions")).get(ingredient));

        clearResolution(ingredient, first, second, third);
        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", scope), ingredient, resolution,
                enumConstant(scope, "MATCHING_ROOTS"));
        assertSame(resolution, castMap(field(first, "resolutions")).get(ingredient));
        assertSame(resolution, castMap(field(second, "resolutions")).get(ingredient));
        assertTrue(castMap(field(third, "resolutions")).isEmpty());
        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", scope), ingredient, null,
                enumConstant(scope, "MATCHING_ROOTS"));
        assertNull(castMap(field(first, "resolutions")).get(ingredient));
        assertNull(castMap(field(second, "resolutions")).get(ingredient));
        assertFalse(castMap(field(third, "resolutions")).containsKey(ingredient));

        clearResolution(ingredient, first, second, third);
        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", boolean.class), ingredient, resolution, true);
        assertSame(resolution, castMap(field(first, "resolutions")).get(ingredient));
        assertSame(resolution, castMap(field(second, "resolutions")).get(ingredient));
        assertSame(resolution, castMap(field(third, "resolutions")).get(ingredient));
        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", scope), ingredient, null,
                enumConstant(scope, "ALL_ROOTS"));
        assertNull(castMap(field(first, "resolutions")).get(ingredient));
        assertNull(castMap(field(second, "resolutions")).get(ingredient));
        assertNull(castMap(field(third, "resolutions")).get(ingredient));
    }

    @Test
    void overflowingResolutionLeavesEveryTargetRootUnchanged() throws Exception {
        Object output = runtime.stack("transaction-output", 1);
        Object input = runtime.stack("transaction-input", 1);
        Object original = runtime.recipe("test:transaction-original", output, List.of(input));
        Object alternate = runtime.recipe("test:transaction-alternate", output,
                List.of(runtime.stack("transaction-input", 2)));
        Object first = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), original);
        Object second = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), original);
        Object firstGoal = field(first, "goal");
        Object secondGoal = field(second, "goal");
        Class<?>[] resolutionTypes = types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", boolean.class);

        assertTrue((boolean) call(manager, "tryChangeBatches", types(List.class, ToLongFunction.class),
                List.of(second), (ToLongFunction<Object>) tree -> Long.MAX_VALUE - 1));
        call(manager, "addResolution", resolutionTypes, output, alternate, true);
        assertSame(second, call(manager, "getSelectedTree", types()));
        assertSame(firstGoal, field(first, "goal"));
        assertSame(secondGoal, field(second, "goal"));
        assertSame(original, field(firstGoal, "recipe"));
        assertSame(original, field(secondGoal, "recipe"));
        assertTrue(castMap(field(first, "resolutions")).isEmpty());
        assertTrue(castMap(field(second, "resolutions")).isEmpty());

        assertTrue((boolean) call(manager, "tryChangeBatches", types(List.class, ToLongFunction.class),
                List.of(first, second), (ToLongFunction<Object>) tree -> Long.MAX_VALUE / 2));
        call(manager, "addResolution", resolutionTypes, output, alternate, true);
        assertSame(firstGoal, field(first, "goal"));
        assertSame(secondGoal, field(second, "goal"));
        assertTrue(castMap(field(first, "resolutions")).isEmpty());
        assertTrue(castMap(field(second, "resolutions")).isEmpty());

        assertTrue((boolean) call(manager, "tryChangeBatches", types(List.class, ToLongFunction.class),
                List.of(first, second), (ToLongFunction<Object>) tree -> 1));
        call(manager, "addResolution", resolutionTypes, output, alternate, true);
        assertSame(alternate, field(field(first, "goal"), "recipe"));
        assertSame(alternate, field(field(second, "goal"), "recipe"));
    }

    @Test
    void pendingAggregateResolutionValidatesContextConsumesOnceAndResets() throws Exception {
        Class<?> scope = runtime.type(
                "io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$ResolutionScope");
        Class<?> treeType = runtime.type("dev.emi.emi.bom.MaterialTree");
        Object ingredient = runtime.stack("ore", 1);
        Object mismatch = runtime.stack("other", 1);
        Object resolution = runtime.recipe("test:resolution", runtime.stack("resolved", 1), List.of());
        Object first = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:first", runtime.stack("first", 1), List.of(ingredient)));
        Object second = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:second", runtime.stack("second", 1), List.of(ingredient)));
        call(manager, "select", types(int.class), 0);

        call(manager, "beginPendingResolution", types("dev.emi.emi.api.stack.EmiIngredient", scope),
                ingredient, enumConstant(scope, "ALL_ROOTS"));
        assertTrue((boolean) call(manager, "hasPendingResolution", types()));
        assertFalse((boolean) call(manager, "tryApplyPendingResolution", types(treeType,
                "dev.emi.emi.api.stack.EmiIngredient", "dev.emi.emi.api.recipe.EmiRecipe"),
                second, ingredient, resolution));
        assertFalse((boolean) call(manager, "hasPendingResolution", types()));
        call(manager, "beginPendingResolution", types("dev.emi.emi.api.stack.EmiIngredient", scope),
                ingredient, enumConstant(scope, "ALL_ROOTS"));
        assertFalse((boolean) call(manager, "tryApplyPendingResolution", types(treeType,
                "dev.emi.emi.api.stack.EmiIngredient", "dev.emi.emi.api.recipe.EmiRecipe"),
                first, mismatch, resolution));
        assertFalse((boolean) call(manager, "hasPendingResolution", types()));
        call(manager, "beginPendingResolution", types("dev.emi.emi.api.stack.EmiIngredient", scope),
                ingredient, enumConstant(scope, "ALL_ROOTS"));
        assertTrue((boolean) call(manager, "tryApplyPendingResolution", types(treeType,
                "dev.emi.emi.api.stack.EmiIngredient", "dev.emi.emi.api.recipe.EmiRecipe"),
                first, ingredient, resolution));
        assertFalse((boolean) call(manager, "hasPendingResolution", types()));
        assertSame(resolution, castMap(field(first, "resolutions")).get(ingredient));
        assertSame(resolution, castMap(field(second, "resolutions")).get(ingredient));
        assertFalse((boolean) call(manager, "tryApplyPendingResolution", types(treeType,
                "dev.emi.emi.api.stack.EmiIngredient", "dev.emi.emi.api.recipe.EmiRecipe"),
                first, ingredient, null));
        assertSame(resolution, castMap(field(first, "resolutions")).get(ingredient));

        call(manager, "beginPendingResolution", types("dev.emi.emi.api.stack.EmiIngredient", scope),
                ingredient, enumConstant(scope, "ALL_ROOTS"));
        call(manager, "cancelPendingResolution", types());
        assertFalse((boolean) call(manager, "tryApplyPendingResolution", types(treeType,
                "dev.emi.emi.api.stack.EmiIngredient", "dev.emi.emi.api.recipe.EmiRecipe"),
                first, ingredient, null));

        call(manager, "beginPendingResolution", types("dev.emi.emi.api.stack.EmiIngredient", scope),
                ingredient, enumConstant(scope, "ALL_ROOTS"));
        call(manager, "replaceSolo", types("dev.emi.emi.api.recipe.EmiRecipe"),
                runtime.recipe("test:solo", runtime.stack("solo", 1), List.of()));
        assertFalse((boolean) call(manager, "hasPendingResolution", types()));

        Object selected = call(manager, "getSelectedTree", types());
        call(manager, "beginPendingResolution", types("dev.emi.emi.api.stack.EmiIngredient", scope),
                ingredient, enumConstant(scope, "ALL_ROOTS"));
        Class<?> bom = runtime.type("dev.emi.emi.bom.BoM");
        Field bomTree = bom.getField("tree");
        bomTree.set(null, newTree(runtime.recipe("test:external", runtime.stack("external", 1), List.of())));
        call(manager, "synchronizeSetGoal", types());
        assertFalse((boolean) call(manager, "hasPendingResolution", types()));
        assertNotSame(selected, call(manager, "getSelectedTree", types()));
    }

    @Test
    void reloadValidationScalesLinearlyWhenAllRootsAreValid() throws Exception {
        assertEquals(25, reloadValidationCount(24)); // One cost per restored root, then one forest validation.
    }

    private int reloadValidationCount(int count) throws Exception {
        call(manager, "clear", types());
        Object recipe = runtime.recipe("reload:scale", runtime.stack("scale", 1),
                List.of(runtime.stack("scale-input", 1)));
        registerRecipe(recipe);
        for (int i = 0; i < count; i++) {
            call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        }
        call(manager, "beginRecipeReload", types());
        var reads = runtime.type("dev.emi.emi.bom.TreeCost").getField("created");
        reads.setInt(null, 0);
        call(manager, "finishRecipeReload", types());
        assertEquals(count, call(manager, "size", types()));
        return reads.getInt(null);
    }

    @Test
    void reloadSkipsRootsThatOverflowCombinedCosts() throws Exception {
        Object recipe = runtime.recipe("reload:overflow", runtime.stack("output", 1),
                List.of(runtime.stack("ingredient", 1)));
        registerRecipe(recipe);
        Object first = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        field(first, "batches", Long.MAX_VALUE);
        call(manager, "beginRecipeReload", types());
        call(manager, "finishRecipeReload", types());
        assertEquals(1, call(manager, "size", types()));
        assertEquals(Long.MAX_VALUE, field(call(manager, "getSelectedTree", types()), "batches"));
    }

    @Test
    void reloadSnapshotRestoresRecoverableDuplicateStateAndSkipsMissingRoots() throws Exception {
        Object oldDuplicate = runtime.recipe("reload:duplicate", runtime.stack("duplicate-old", 1),
                List.of(runtime.stack("ingredient", 1)));
        Object missing = runtime.recipe("reload:missing", runtime.stack("missing", 1), List.of());
        Object oldLast = runtime.recipe("reload:last", runtime.stack("last-old", 1), List.of());
        Object first = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), oldDuplicate);
        Object skipped = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), missing);
        Object selected = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), oldDuplicate);
        Object last = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), oldLast);
        field(first, "batches", 2L);
        field(skipped, "batches", 3L);
        field(selected, "batches", 4L);
        field(last, "batches", 5L);
        call(manager, "select", types(int.class), 2);
        call(manager, "setCraftingMode", types(boolean.class), true);

        Object ingredient = runtime.stack("ingredient", 1);
        Object oldResolution = runtime.recipe("reload:resolution", runtime.stack("resolved-old", 1), List.of());
        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", boolean.class), ingredient, oldResolution, false);
        Object selectedGoal = field(selected, "goal");
        Object selectedChild = ((List<?>) field(selectedGoal, "children")).get(0);
        field(selectedChild, "state", enumConstant(runtime.type("dev.emi.emi.bom.FoldState"), "COLLAPSED"));

        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        call(bookmarks, "addTree", types(String.class), "Before reload");
        call(manager, "beginRecipeReload", types());
        assertTrue((boolean) call(manager, "isEmpty", types()));
        assertTrue((boolean) call(manager, "hasPendingRecipeReload", types()));

        Object newDuplicate = runtime.recipe("reload:duplicate", runtime.stack("duplicate-new", 1),
                List.of(runtime.stack("ingredient", 1)));
        Object newLast = runtime.recipe("reload:last", runtime.stack("last-new", 1), List.of());
        Object newResolution = runtime.recipe("reload:resolution", runtime.stack("resolved-new", 1), List.of());
        registerRecipe(newDuplicate);
        registerRecipe(newLast);
        registerRecipe(newResolution);
        call(manager, "finishRecipeReload", types());
        assertFalse((boolean) call(manager, "hasPendingRecipeReload", types()));

        List<?> restored = (List<?>) call(manager, "getTrees", types());
        assertEquals(3, restored.size());
        assertSame(newDuplicate, field(field(restored.get(0), "goal"), "recipe"));
        assertSame(newDuplicate, field(field(restored.get(1), "goal"), "recipe"));
        assertSame(newLast, field(field(restored.get(2), "goal"), "recipe"));
        assertEquals(2L, field(restored.get(0), "batches"));
        assertEquals(4L, field(restored.get(1), "batches"));
        assertEquals(5L, field(restored.get(2), "batches"));
        assertEquals(1, call(manager, "getSelectedIndex", types()));
        assertTrue((boolean) call(manager, "isCraftingMode", types()));
        Object restoredChild = ((List<?>) field(field(restored.get(1), "goal"), "children")).get(0);
        assertEquals("COLLAPSED", field(restoredChild, "state").toString());
        assertSame(newResolution, castMap(field(restored.get(1), "resolutions")).get(ingredient));

        call(bookmarks, "load", types());
        Object bookmark = ((List<?>) call(bookmarks, "trees", types())).get(0);
        assertTrue((boolean) call(bookmark.getClass(), bookmark, "apply", types()));
        List<?> fromDisk = (List<?>) call(manager, "getTrees", types());
        assertEquals(3, fromDisk.size());
        assertEquals(2L, field(fromDisk.get(0), "batches"));
        assertEquals(4L, field(fromDisk.get(1), "batches"));
        assertEquals(5L, field(fromDisk.get(2), "batches"));
        assertEquals(1, call(manager, "getSelectedIndex", types()));
        assertTrue((boolean) call(manager, "isCraftingMode", types()));
        Object savedGoal = field(fromDisk.get(1), "goal");
        assertSame(newDuplicate, field(savedGoal, "recipe"));
        assertEquals("COLLAPSED", field(((List<?>) field(savedGoal, "children")).get(0), "state").toString());
        assertSame(newResolution, castMap(field(fromDisk.get(1), "resolutions")).get(ingredient));
    }

    @Test
    void savedAndReloadedRootsKeepTheirGoalWhenItIsNotTheFirstOutput() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Object goal = runtime.stack("target", 1);
        Object byproduct = runtime.stack("byproduct", 1);
        Object original = runtime.recipe("snapshot:original", goal, List.of());
        Object alternative = runtime.recipe("snapshot:alternative", List.of(byproduct, goal), List.of());
        registerRecipe(alternative);
        Object root = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), original);
        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", boolean.class), goal, alternative, false);
        assertEquals(goal, field(field(root, "goal"), "ingredient"));
        assertSame(alternative, field(field(root, "goal"), "recipe"));
        call(bookmarks, "addTree", types(String.class), "Secondary output");
        Class<?> snapshotType = runtime.type("io.github.mango_clark.emirecipeforest.forest.RootSnapshot");
        Object snapshot = call(snapshotType, "capture", types("dev.emi.emi.bom.MaterialTree"), root);
        assertEquals(goal, invoke(snapshot, "previewOutput", types()), "Saved Forest preview goal");

        call(manager, "beginRecipeReload", types());
        call(manager, "finishRecipeReload", types());
        Object reloadGoal = field(call(manager, "getSelectedTree", types()), "goal");

        call(bookmarks, "load", types());
        Object saved = ((List<?>) call(bookmarks, "trees", types())).get(0);
        assertTrue((boolean) call(saved.getClass(), saved, "apply", types()));
        Object savedGoal = field(call(manager, "getSelectedTree", types()), "goal");
        assertAll(
                () -> assertEquals(goal, field(reloadGoal, "ingredient"), "EMI reload goal"),
                () -> assertEquals(goal, field(savedGoal, "ingredient"), "Saved Forest goal"));
    }

    @Test
    void snapshotRetainsFirstOutputAcrossReorderAndRejectsMissingGoals() throws Exception {
        String recipeId = "snapshot:reordered";
        Object goal = runtime.stack("first-goal", 1);
        Object secondary = runtime.stack("secondary-goal", 1);
        Object recipe = runtime.recipe(recipeId, List.of(goal, secondary), List.of());
        registerRecipe(recipe);
        Object root = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        Class<?> snapshotType = runtime.type("io.github.mango_clark.emirecipeforest.forest.RootSnapshot");
        Class<?> jsonType = runtime.type("com.google.gson.JsonObject");
        Object snapshot = call(snapshotType, "capture", types("dev.emi.emi.bom.MaterialTree"), root);
        Object encoded = invoke(snapshot, "toJson", types());
        Object restoredSnapshot = call(snapshotType, "fromJson", types(jsonType), encoded);
        Object empty = runtime.type("dev.emi.emi.api.stack.EmiStack").getField("EMPTY").get(null);

        field(goal, "serializable", false);
        Object unavailable = call(snapshotType, "capture", types("dev.emi.emi.bom.MaterialTree"), root);
        Object unavailableJson = invoke(unavailable, "toJson", types());
        unavailable = call(snapshotType, "fromJson", types(jsonType), unavailableJson);
        field(goal, "serializable", true);

        call(manager, "beginRecipeReload", types());
        registerRecipe(runtime.recipe(recipeId, List.of(secondary, goal), List.of()));
        call(manager, "finishRecipeReload", types());
        assertEquals(goal, field(field(call(manager, "getSelectedTree", types()), "goal"), "ingredient"));
        assertEquals(goal, invoke(restoredSnapshot, "previewOutput", types()));
        assertEquals(goal, field(field(invoke(restoredSnapshot, "restore", types()), "goal"), "ingredient"));
        assertSame(empty, invoke(unavailable, "previewOutput", types()));
        assertNull(invoke(unavailable, "restore", types()));

        Object legacyJson = jsonObject();
        addProperty(legacyJson, "recipe", recipeId);
        Object legacy = call(snapshotType, "fromJson", types(jsonType), legacyJson);
        assertEquals(secondary, invoke(legacy, "previewOutput", types()));
        assertEquals(secondary, field(field(invoke(legacy, "restore", types()), "goal"), "ingredient"));

        registerRecipe(runtime.recipe(recipeId, secondary, List.of()));
        assertSame(empty, invoke(restoredSnapshot, "previewOutput", types()));
        assertNull(invoke(restoredSnapshot, "restore", types()));
    }

    @Test
    void snapshotRestoresFoldStateByIngredientAfterInputsReorder() throws Exception {
        Object left = runtime.stack("fold-left", 1);
        Object right = runtime.stack("fold-right", 1);
        Object output = runtime.stack("fold-output", 1);
        Object original = runtime.recipe("test:fold-path", output, List.of(left, right));
        Object tree = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), original);
        List<?> children = (List<?>) field(field(tree, "goal"), "children");
        Class<?> fold = runtime.type("dev.emi.emi.bom.FoldState");
        field(children.get(0), "state", enumConstant(fold, "COLLAPSED"));
        field(children.get(1), "state", enumConstant(fold, "EXPANDED"));
        Class<?> snapshotType = runtime.type("io.github.mango_clark.emirecipeforest.forest.RootSnapshot");
        Object snapshot = call(snapshotType, "capture", types("dev.emi.emi.bom.MaterialTree"), tree);
        Object json = invoke(snapshot, "toJson", types());
        snapshot = call(snapshotType, "fromJson", types("com.google.gson.JsonObject"), json);
        registerRecipe(runtime.recipe("test:fold-path", output, List.of(right, left)));

        Object restored = invoke(snapshot, "restore", types());
        List<?> restoredChildren = (List<?>) field(field(restored, "goal"), "children");
        assertEquals("EXPANDED", field(restoredChildren.get(0), "state").toString());
        assertEquals("COLLAPSED", field(restoredChildren.get(1), "state").toString());
    }

    @Test
    void rootsSidebarRefreshesRecipeAndPreservesCardsAcrossReorder() throws Exception {
        Object target = runtime.stack("card-target", 1);
        Object original = runtime.recipe("sidebar:original", target, List.of());
        Object alternative = runtime.recipe("sidebar:alternative",
                List.of(runtime.stack("card-byproduct", 1), target), List.of());
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), original);
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), original);
        Class<?> sidebar = runtime.type("io.github.mango_clark.emirecipeforest.screen.ForestSidebar");
        List<?> cards = (List<?>) call(sidebar, "rootCards", types());
        assertNotSame(cards.get(0), cards.get(1));
        assertSame(cards, call(sidebar, "rootCards", types()));
        assertTrue((boolean) call(manager, "move", types(int.class, int.class), 1, 0));
        List<?> reordered = (List<?>) call(sidebar, "rootCards", types());
        assertSame(cards.get(1), reordered.get(0));
        assertSame(cards.get(0), reordered.get(1));

        call(manager, "addResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "dev.emi.emi.api.recipe.EmiRecipe", boolean.class), target, alternative, false);
        List<?> refreshed = (List<?>) call(sidebar, "rootCards", types());
        Object changed = refreshed.get(0);
        assertAll(
                () -> assertSame(alternative, call(changed.getClass(), changed, "getRecipe", types())),
                () -> assertEquals(target, call(changed.getClass(), changed, "getStack", types())),
                () -> assertSame(reordered.get(1), refreshed.get(1)));
    }

    @Test
    void removedRootCardDoesNotTargetAnIdenticalRemainingRoot() throws Exception {
        Object recipe = runtime.recipe("sidebar:duplicate", runtime.stack("same-goal", 1), List.of());
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        Class<?> sidebar = runtime.type("io.github.mango_clark.emirecipeforest.screen.ForestSidebar");
        List<?> cards = (List<?>) call(sidebar, "rootCards", types());
        Object removed = cards.get(0);
        Object remaining = cards.get(cards.size() - 1);

        call(manager, "remove", types(int.class), 0);

        assertEquals(-1, invoke(removed, "index", types()));
        assertEquals(0, invoke(remaining, "index", types()));
        assertSame(remaining, ((List<?>) call(sidebar, "rootCards", types())).get(0));
    }

    @Test
    void reloadSnapshotSurvivesRetryUntilSuccess() throws Exception {
        Object oldRecipe = runtime.recipe("reload:retry", runtime.stack("retry-old", 1), List.of());
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), oldRecipe);
        call(manager, "beginRecipeReload", types());
        call(manager, "beginRecipeReload", types());
        assertTrue((boolean) call(manager, "isEmpty", types()));

        Object currentRecipe = runtime.recipe("reload:retry", runtime.stack("retry-new", 1), List.of());
        registerRecipe(currentRecipe);
        call(manager, "finishRecipeReload", types());
        assertEquals(1, call(manager, "size", types()));
        assertSame(currentRecipe, field(field(call(manager, "getSelectedTree", types()), "goal"), "recipe"));
    }

    @Test
    void sessionClearDropsPendingReloadSnapshot() throws Exception {
        Object oldRecipe = runtime.recipe("reload:session-clear", runtime.stack("session-old", 1), List.of());
        call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), oldRecipe);
        call(manager, "beginRecipeReload", types());
        call(manager, "clear", types());
        assertFalse((boolean) call(manager, "hasPendingRecipeReload", types()));

        registerRecipe(runtime.recipe("reload:session-clear", runtime.stack("session-new", 1), List.of()));
        call(manager, "finishRecipeReload", types());
        assertTrue((boolean) call(manager, "isEmpty", types()));
    }

    @Test
    void costsShareRemaindersAndTrackChanceAndCraftingProgress() throws Exception {
        Object material = runtime.stack("material", 1);
        Object product = runtime.stack("product", 2);
        Object producerRecipe = runtime.recipe("test:producer", product, List.of(material));
        Object producer = newTree(producerRecipe);
        field(field(producer, "goal"), "amount", 1L);

        Object consumer = newTree(runtime.recipe("test:consumer", runtime.stack("unused", 1), List.of()));
        Object consumerGoal = runtime.type("dev.emi.emi.bom.MaterialNode")
                .getConstructor(runtime.type("dev.emi.emi.api.stack.EmiIngredient")).newInstance(runtime.stack("product", 1));
        field(consumer, "goal", consumerGoal);

        Object costs = call(runtime.type("io.github.mango_clark.emirecipeforest.forest.ForestCosts"),
                "calculateNew", types(List.class, "dev.emi.emi.api.recipe.EmiPlayerInventory"),
                List.of(producer, consumer), null);
        Object total = call(costs.getClass(), costs, "getTotal", types());
        Map<?, ?> flatCosts = castMap(field(total, "costs"));
        assertEquals(1, flatCosts.size());
        assertEquals(1L, field(flatCosts.values().iterator().next(), "amount"));
        assertTrue(castMap(field(total, "remainders")).isEmpty());

        Object chanceInput = runtime.stack("chance", 1);
        chanceInput.getClass().getMethod("setChance", float.class).invoke(chanceInput, 0.5F);
        Object chanceTree = newTree(runtime.recipe("test:chance", runtime.stack("chance-output", 1),
                List.of(chanceInput)));
        Object chanceCosts = call(runtime.type("io.github.mango_clark.emirecipeforest.forest.ForestCosts"),
                "calculateNew", types(List.class, "dev.emi.emi.api.recipe.EmiPlayerInventory"),
                List.of(chanceTree), null);
        Object chanceTotal = call(chanceCosts.getClass(), chanceCosts, "getTotal", types());
        Object chanceCost = castMap(field(chanceTotal, "chanceCosts")).values().iterator().next();
        assertEquals(0.5F, (float) field(chanceCost, "chance"), 0.0001F);

        Object needed = runtime.stack("needed", 2);
        Object progressTree = newTree(runtime.recipe("test:progress", runtime.stack("unused-progress", 1), List.of()));
        Object progressGoal = runtime.type("dev.emi.emi.bom.MaterialNode")
                .getConstructor(runtime.type("dev.emi.emi.api.stack.EmiIngredient")).newInstance(needed);
        field(progressTree, "goal", progressGoal);
        Object inventory = runtime.type("dev.emi.emi.api.recipe.EmiPlayerInventory").getConstructor(List.class)
                .newInstance(List.of(runtime.stack("needed", 1)));
        Object progressCosts = call(runtime.type("io.github.mango_clark.emirecipeforest.forest.ForestCosts"),
                "calculateNew", types(List.class, "dev.emi.emi.api.recipe.EmiPlayerInventory"),
                List.of(progressTree), inventory);
        assertEquals("PARTIAL", field(progressGoal, "progress").toString());
        Object progress = call(progressCosts.getClass(), progressCosts, "getProgress", types());
        assertEquals(1L, field(castMap(field(progress, "costs")).values().iterator().next(), "amount"));
    }

    @Test
    void skippedByproductProducerAddsOrIncreasesRemainingCosts() throws Exception {
        Class<?> costsType = runtime.type("io.github.mango_clark.emirecipeforest.forest.ForestCosts");
        Class<?> inventoryType = runtime.type("dev.emi.emi.api.recipe.EmiPlayerInventory");
        Class<?> flatCost = runtime.type("dev.emi.emi.bom.FlatMaterialCost");
        Object target = runtime.stack("byproduct-target", 1);
        Object byproduct = runtime.stack("byproduct-extra", 1);
        Object raw = runtime.stack("byproduct-source", 1);
        Object otherRaw = runtime.stack("byproduct-replacement", 1);
        Object producer = newTree(runtime.recipe("test:byproduct-producer", List.of(target, byproduct), List.of(raw)));
        Object consumer = newTree(runtime.recipe("test:byproduct-replacement", byproduct, List.of(otherRaw)));
        Object inventory = inventoryType.getConstructor(List.class).newInstance(List.of(target));
        for (long batches : new long[] {1, 2}) {
            field(consumer, "batches", batches);
            Object costs = call(costsType, "calculateNew", types(List.class, inventoryType),
                    List.of(producer, consumer), inventory);
            Map<?, ?> total = castMap(field(invoke(costs, "getTotal", types()), "costs"));
            Map<?, ?> progress = castMap(field(invoke(costs, "getProgress", types()), "costs"));
            assertTrue(total.containsKey(raw));
            assertFalse(progress.containsKey(raw));
            assertEquals(batches > 1, total.containsKey(otherRaw));
            assertEquals(batches, call(costsType, "remainingAmount", types(flatCost, flatCost),
                    total.get(otherRaw), progress.get(otherRaw)));
        }
        Class<?> chanceCost = runtime.type("dev.emi.emi.bom.ChanceMaterialCost");
        var chance = chanceCost.getConstructor(runtime.type("dev.emi.emi.api.stack.EmiIngredient"), long.class, float.class);
        assertEquals(4L, call(costsType, "remainingAmount", types(flatCost, flatCost),
                chance.newInstance(otherRaw, 4L, 0.5f), chance.newInstance(otherRaw, 8L, 0.5f)));
    }

    @Test
    void bookmarkJsonRoundTripSkipsCorruptRootsAndMissingRecipeWithoutReplacingForest() throws Exception {
        Class<?> jsonObject = runtime.type("com.google.gson.JsonObject");
        Class<?> jsonArray = runtime.type("com.google.gson.JsonArray");
        Object validRoot = jsonObject.getConstructor().newInstance();
        addProperty(validRoot, "recipe", "test:saved");
        addProperty(validRoot, "batches", 3);
        invoke(validRoot, "add", types(String.class, runtime.type("com.google.gson.JsonElement")),
                "resolutions", jsonArray.getConstructor().newInstance());
        Object folds = jsonObject.getConstructor().newInstance();
        addProperty(folds, "", "COLLAPSED");
        invoke(validRoot, "add", types(String.class, runtime.type("com.google.gson.JsonElement")), "folds", folds);
        Object corruptRoot = jsonObject.getConstructor().newInstance();
        addProperty(corruptRoot, "batches", "not-a-number");

        Object treeJson = jsonObject.getConstructor().newInstance();
        addProperty(treeJson, "name", "Saved forest");
        addProperty(treeJson, "selected", 4);
        addProperty(treeJson, "crafting", true);
        Object roots = jsonArray.getConstructor().newInstance();
        invoke(roots, "add", types(runtime.type("com.google.gson.JsonElement")), corruptRoot);
        invoke(roots, "add", types(runtime.type("com.google.gson.JsonElement")), validRoot);
        invoke(treeJson, "add", types(String.class, runtime.type("com.google.gson.JsonElement")), "roots", roots);

        Class<?> bookmark = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$TreeBookmark");
        Method fromJson = bookmark.getDeclaredMethod("fromJson", jsonObject, boolean.class);
        fromJson.setAccessible(true);
        Object restored = fromJson.invoke(null, treeJson, false);
        assertEquals("Saved forest", call(bookmark, restored, "name", types()));
        assertEquals(1, ((List<?>) field(restored, "roots")).size());
        Method toJson = bookmark.getDeclaredMethod("toJson");
        toJson.setAccessible(true);
        Object serialized = toJson.invoke(restored);
        Object roundTripped = fromJson.invoke(null, serialized, false);
        assertEquals("Saved forest", call(bookmark, roundTripped, "name", types()));
        assertEquals(1, ((List<?>) field(roundTripped, "roots")).size());

        Object existingRecipe = runtime.recipe("test:existing", runtime.stack("existing", 1), List.of());
        Object existingTree = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), existingRecipe);
        assertFalse((boolean) call(bookmark, restored, "apply", types()));
        assertEquals(1, call(manager, "size", types()));
        assertSame(existingTree, call(manager, "getSelectedTree", types()));
    }

    @Test
    void bookmarkSelectsSameRootWhenAnEarlierRecipeIsMissing() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Object missing = runtime.recipe("bookmark:missing", runtime.stack("bookmark-missing", 1), List.of());
        Object selected = runtime.recipe("bookmark:selected", runtime.stack("bookmark-selected", 1), List.of());
        Object trailing = runtime.recipe("bookmark:trailing", runtime.stack("bookmark-trailing", 1), List.of());
        for (Object recipe : List.of(missing, selected, trailing)) {
            call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        }
        assertTrue((boolean) call(manager, "select", types(int.class), 1));
        call(bookmarks, "addTree", types(String.class), "Three roots");
        call(bookmarks, "load", types());
        Object saved = ((List<?>) call(bookmarks, "trees", types())).get(0);
        registerRecipe(selected);
        registerRecipe(trailing);

        assertTrue((boolean) invoke(saved, "apply", types()));
        assertEquals(2, call(manager, "size", types()));
        assertEquals(0, call(manager, "getSelectedIndex", types()));
        assertSame(selected, field(field(call(manager, "getSelectedTree", types()), "goal"), "recipe"));
    }

    @Test
    void forestGridSettingsDefaultClampRoundTripAndPreserveCorruptFile() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        assertEquals(8, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(2, call(bookmarks, "getRootGridRows", types()));

        call(bookmarks, "setRootGridSize", types(int.class, int.class), 0, 99);
        assertEquals(1, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(8, call(bookmarks, "getRootGridRows", types()));
        call(bookmarks, "load", types());
        assertEquals(1, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(8, call(bookmarks, "getRootGridRows", types()));

        call(bookmarks, "setRootGridSize", types(int.class, int.class), 99, 0);
        call(bookmarks, "load", types());
        assertEquals(16, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(1, call(bookmarks, "getRootGridRows", types()));

        Path config = gameDirectory.resolve("config/emi_recipeforest.json");
        String corrupt = "{ definitely-not-json";
        Files.writeString(config, corrupt);
        call(bookmarks, "load", types());
        assertEquals(8, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(2, call(bookmarks, "getRootGridRows", types()));
        assertEquals(corrupt, Files.readString(config));
    }

    @Test
    void malformedSettingsArePreservedWhenSettingsChange() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Path config = gameDirectory.resolve("config/emi_recipeforest.json");
        Files.createDirectories(config.getParent());
        for (String field : List.of("rootGridColumns", "rootLayout", "boxEnabled", "forestBindings")) {
            Object root = jsonObject();
            addProperty(root, "schema", 3);
            Object settings = jsonObject();
            addProperty(settings, field, "damaged");
            jsonAdd(root, "settings", settings);
            jsonAdd(root, "bookmarks", jsonArray());
            String original = gsonString(root);
            Files.writeString(config, original);

            call(bookmarks, "load", types());
            call(bookmarks, "setRootGridSize", types(int.class, int.class), 6, 4);

            assertEquals(original, Files.readString(config), field);
        }
    }

    @Test
    void malformedBookmarkIsPreservedWhenSettingsChange() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Object root = jsonObject();
        addProperty(root, "schema", 3);
        Object cards = jsonArray();
        Object card = jsonObject();
        addProperty(card, "type", "tree");
        Object roots = jsonArray();
        jsonArrayAdd(roots, jsonObject());
        jsonAdd(card, "roots", roots);
        jsonArrayAdd(cards, card);
        jsonAdd(root, "bookmarks", cards);
        Path config = gameDirectory.resolve("config/emi_recipeforest.json");
        Files.createDirectories(config.getParent());
        String original = gsonString(root);
        Files.writeString(config, original);

        call(bookmarks, "load", types());
        call(bookmarks, "setRootGridSize", types(int.class, int.class), 6, 4);

        assertEquals(original, Files.readString(config));
    }

    @Test
    void modernForestSerializerRecoversValidRootsAndPreservesDamagedOnes() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Class<?> registryType = runtime.type("dev.emi.emi.api.EmiInitRegistry");
        Class<?> bookmarkType = runtime.type(bookmarks.getName() + "$TreeBookmark");
        Object[] serializer = {null};
        Object registry = Proxy.newProxyInstance(registryType.getClassLoader(), new Class<?>[] {registryType},
                (proxy, method, args) -> {
                    if (args[0] == bookmarkType) serializer[0] = args[1];
                    return null;
                });
        call(bookmarks, "registerSerializers", new Class<?>[] {registryType}, registry);
        Class<?> serializerType = serializer[0].getClass();
        Method deserialize = serializerType.getMethod("deserialize", runtime.type("com.google.gson.JsonElement"));
        Method serialize = serializerType.getMethod("serialize", bookmarkType);
        deserialize.setAccessible(true);
        serialize.setAccessible(true);

        Object recipe = runtime.recipe("test:valid-root", runtime.stack("valid-output", 1), List.of());
        registerRecipe(recipe);
        Object valid = jsonObject();
        addProperty(valid, "recipe", "test:valid-root");
        Object damaged = jsonObject();
        addProperty(damaged, "recipe", "test:damaged-root");
        addProperty(damaged, "foldKeys", "broken");

        for (boolean partlyValid : List.of(true, false)) {
            Object roots = jsonArray();
            jsonArrayAdd(roots, damaged);
            if (partlyValid) jsonArrayAdd(roots, valid);
            Object card = jsonObject();
            addProperty(card, "type", "emi_recipeforest:forest");
            addProperty(card, "id", "forest-id");
            addProperty(card, "selected", 1);
            jsonAdd(card, "roots", roots);

            Object loaded = deserialize.invoke(serializer[0], card);
            Object saved = serialize.invoke(serializer[0], loaded);
            assertNotSame(card, saved);
            assertEquals("forest-id", invoke(invoke(saved, "get", types(String.class), "id"),
                    "getAsString", types()));
            assertEquals(roots.toString(), invoke(saved, "getAsJsonArray", types(String.class), "roots").toString());
            Object restarted = deserialize.invoke(serializer[0], saved);
            assertEquals(partlyValid, invoke(restarted, "apply", types()));
            if (partlyValid) {
                assertEquals(1, call(manager, "size", types()));
                assertSame(recipe, field(field(call(manager, "getSelectedTree", types()), "goal"), "recipe"));
            }
        }
    }

    @Test
    void malformedFoldKeysArePreservedWhenSettingsChange() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Object root = jsonObject();
        addProperty(root, "schema", 3);
        Object cards = jsonArray();
        Object card = jsonObject();
        addProperty(card, "type", "tree");
        Object roots = jsonArray();
        Object savedRoot = jsonObject();
        addProperty(savedRoot, "recipe", "test:recipe");
        addProperty(savedRoot, "foldKeys", "broken");
        jsonArrayAdd(roots, savedRoot);
        jsonAdd(card, "roots", roots);
        jsonArrayAdd(cards, card);
        jsonAdd(root, "bookmarks", cards);
        Path config = gameDirectory.resolve("config/emi_recipeforest.json");
        Files.createDirectories(config.getParent());
        String original = gsonString(root);
        Files.writeString(config, original);
        call(bookmarks, "load", types());
        call(bookmarks, "setRootGridSize", types(int.class, int.class), 6, 4);
        assertEquals(original, Files.readString(config));
    }

    @Test
    void quantityDisplayHandlesBoxBoundariesStackSizesAndOverflow() {
        QuantityDisplay zero = QuantityDisplay.decompose(0, 64, true, 27, DisplayMode.ICON);
        assertFalse(zero.hasBoxes());
        assertFalse(zero.hasFullStacks());
        assertFalse(zero.hasItems());

        assertEquals(new QuantityDisplay(0, 26, 0, 64, 1728, DisplayMode.ICON),
                QuantityDisplay.decompose(26 * 64L, 64, true, 27, DisplayMode.ICON));
        assertEquals(new QuantityDisplay(1, 0, 0, 64, 1728, DisplayMode.ICON),
                QuantityDisplay.decompose(27 * 64L, 64, true, 27, DisplayMode.ICON));
        assertEquals(new QuantityDisplay(1, 1, 5, 64, 1728, DisplayMode.TEXT),
                QuantityDisplay.decompose(28 * 64L + 5, 64, true, 27, DisplayMode.TEXT));
        assertEquals(new QuantityDisplay(0, 28, 5, 64, 1728, DisplayMode.TEXT),
                QuantityDisplay.decompose(28 * 64L + 5, 64, false, 27, DisplayMode.TEXT));

        assertEquals(new QuantityDisplay(0, 2, 1, 16, 432, DisplayMode.ICON),
                QuantityDisplay.decompose(33, 16, false, 27, DisplayMode.ICON));
        assertEquals(64, QuantityDisplay.decompose(65, 64, false, 27, DisplayMode.ICON).stackUnitCapacity());
        assertEquals(new QuantityDisplay(0, 2, 50, 100, 2700, DisplayMode.TEXT),
                QuantityDisplay.decompose(250, 100, false, 27, DisplayMode.TEXT));

        QuantityDisplay saturated = QuantityDisplay.decompose(Long.MAX_VALUE, Long.MAX_VALUE,
                true, 2, DisplayMode.ICON);
        assertEquals(0, saturated.boxes());
        assertEquals(1, saturated.fullStacks());
        assertEquals(0, saturated.items());
        assertEquals(Long.MAX_VALUE, saturated.boxUnitCapacity());
    }

    @Test
    void optionalSettingsDefaultRoundTripAndRecoverUnknownValues() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Class<?> resolutionScope = runtime.type(
                "io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$ResolutionScope");
        Class<?> rootLayout = runtime.type(
                "io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$RootLayout");
        Class<?> quantityMode = runtime.type(
                "io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$QuantityMode");

        assertEquals("ALL_ROOTS", call(bookmarks, "getResolutionScope", types()).toString());
        assertEquals("LIST", call(bookmarks, "getRootLayout", types()).toString());
        assertEquals("ICON", call(bookmarks, "getQuantityMode", types()).toString());
        assertEquals(70, call(bookmarks, "getForestKeyCode", types()));
        assertTrue((boolean) call(bookmarks, "isBoxEnabled", types()));
        assertEquals(27, call(bookmarks, "getStacksPerBox", types()));
        assertEquals(64, call(bookmarks, "getListLength", types()));

        call(bookmarks, "setResolutionScope", types(resolutionScope), enumConstant(resolutionScope, "MATCHING_ROOTS"));
        call(bookmarks, "setRootLayout", types(rootLayout), enumConstant(rootLayout, "GRID"));
        call(bookmarks, "setQuantityMode", types(quantityMode), enumConstant(quantityMode, "TEXT"));
        call(bookmarks, "setForestKeyCode", types(int.class), 71);
        call(bookmarks, "setBoxEnabled", types(boolean.class), false);
        call(bookmarks, "setStacksPerBox", types(int.class), 999);
        call(bookmarks, "setListLength", types(int.class), 999);
        call(bookmarks, "load", types());

        assertEquals("MATCHING_ROOTS", call(bookmarks, "getResolutionScope", types()).toString());
        assertEquals("GRID", call(bookmarks, "getRootLayout", types()).toString());
        assertEquals("TEXT", call(bookmarks, "getQuantityMode", types()).toString());
        assertEquals(71, call(bookmarks, "getForestKeyCode", types()));
        assertFalse((boolean) call(bookmarks, "isBoxEnabled", types()));
        assertEquals(256, call(bookmarks, "getStacksPerBox", types()));
        assertEquals(256, call(bookmarks, "getListLength", types()));

        call(bookmarks, "setStacksPerBox", types(int.class), -1);
        call(bookmarks, "load", types());
        assertEquals(1, call(bookmarks, "getStacksPerBox", types()));

        Path config = gameDirectory.resolve("config/emi_recipeforest.json");
        call(bookmarks, "setRootGridSize", types(int.class, int.class), 4, 3);
        Field gsonValues = runtime.type("com.google.gson.Gson").getDeclaredField("VALUES");
        gsonValues.setAccessible(true);
        Object root = ((Map<?, ?>) gsonValues.get(null)).get(Files.readString(config));
        Object settings = invoke(root, "getAsJsonObject", types(String.class), "settings");
        addProperty(settings, "resolutionScope", "FUTURE_SCOPE");
        addProperty(settings, "rootLayout", "FUTURE_LAYOUT");
        addProperty(settings, "quantityMode", "FUTURE_MODE");
        addProperty(settings, "forestBindings", "broken");
        addProperty(settings, "boxEnabled", "broken");
        addProperty(settings, "stacksPerBox", "broken");
        addProperty(settings, "listLength", "broken");
        call(bookmarks, "load", types());

        assertEquals(4, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(3, call(bookmarks, "getRootGridRows", types()));
        assertEquals("ALL_ROOTS", call(bookmarks, "getResolutionScope", types()).toString());
        assertEquals("LIST", call(bookmarks, "getRootLayout", types()).toString());
        assertEquals("ICON", call(bookmarks, "getQuantityMode", types()).toString());
        assertEquals(70, call(bookmarks, "getForestKeyCode", types()));
        assertTrue((boolean) call(bookmarks, "isBoxEnabled", types()));
        assertEquals(27, call(bookmarks, "getStacksPerBox", types()));
        assertEquals(64, call(bookmarks, "getListLength", types()));
    }

    @Test
    void forestBindingsDefaultRoundTripLegacyMigrationAndCorruptionFallback() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Class<?> binding = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$ForestBinding");
        Class<?> bindingType = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$BindingType");

        List<?> defaults = (List<?>) call(bookmarks, "getForestBindings", types());
        assertEquals(1, defaults.size());
        assertBinding(defaults.get(0), "KEYSYM", "key.keyboard.f", 70, 0);

        List<Object> configured = List.of(
                newBinding(binding, bindingType, "KEYSYM", "key.keyboard.g", 71, 1),
                newBinding(binding, bindingType, "MOUSE", "key.mouse.left", 0, 4),
                newBinding(binding, bindingType, "SCANCODE", "scancode.30", 30, 2),
                newBinding(binding, bindingType, "KEYSYM", "key.keyboard.r", 82, 5));
        call(bookmarks, "setForestBindings", types(List.class), configured);
        call(bookmarks, "setRootGridSize", types(int.class, int.class), 6, 4);
        call(bookmarks, "load", types());
        assertEquals(configured, call(bookmarks, "getForestBindings", types()));
        assertEquals(6, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(4, call(bookmarks, "getRootGridRows", types()));

        call(bookmarks, "resetForestBindings", types());
        assertEquals(defaults, call(bookmarks, "getForestBindings", types()));

        Path config = gameDirectory.resolve("config/emi_recipeforest.json");
        Object legacyRoot = jsonObject();
        addProperty(legacyRoot, "schema", 1);
        Object legacySettings = jsonObject();
        addProperty(legacySettings, "forestKeyCode", 72);
        addProperty(legacySettings, "rootGridColumns", 5);
        addProperty(legacySettings, "rootGridRows", 3);
        addProperty(legacySettings, "boxEnabled", false);
        jsonAdd(legacyRoot, "settings", legacySettings);
        Object legacySearches = jsonArray();
        jsonArrayAdd(legacySearches, jsonPrimitive("legacy query"));
        jsonAdd(legacyRoot, "searches", legacySearches);
        jsonAdd(legacyRoot, "trees", jsonArray());
        Files.writeString(config, gsonString(legacyRoot));
        call(bookmarks, "load", types());
        List<?> migrated = (List<?>) call(bookmarks, "getForestBindings", types());
        assertEquals(2, migrated.size());
        assertBinding(migrated.get(0), "KEYSYM", "key.keyboard.72", 72, 0);
        assertBinding(migrated.get(1), "KEYSYM", "key.keyboard.72", 72, 4);
        assertEquals(5, call(bookmarks, "getRootGridColumns", types()));
        assertEquals(3, call(bookmarks, "getRootGridRows", types()));
        assertFalse((boolean) call(bookmarks, "isBoxEnabled", types()));
        List<?> migratedSearches = (List<?>) call(bookmarks, "searches", types());
        assertEquals(1, migratedSearches.size());
        assertEquals("legacy query", invoke(migratedSearches.get(0), "query", types()));

        Field gsonValues = runtime.type("com.google.gson.Gson").getDeclaredField("VALUES");
        gsonValues.setAccessible(true);
        Object migratedRoot = ((Map<?, ?>) gsonValues.get(null)).get(Files.readString(config));
        assertEquals(3, invoke(invoke(migratedRoot, "get", types(String.class), "schema"),
                "getAsInt", types()));
        Object migratedSettings = invoke(migratedRoot, "getAsJsonObject", types(String.class), "settings");
        assertFalse((boolean) invoke(migratedSettings, "has", types(String.class), "forestKeyCode"));
        assertTrue((boolean) invoke(migratedSettings, "has", types(String.class), "forestBindings"));
        Object migratedBindings = invoke(migratedSettings, "getAsJsonArray", types(String.class), "forestBindings");
        assertEquals(2, invoke(migratedBindings, "size", types()));
        assertEquals(5, invoke(invoke(migratedSettings, "get", types(String.class), "rootGridColumns"),
                "getAsInt", types()));
        assertFalse((boolean) invoke(invoke(migratedSettings, "get", types(String.class), "boxEnabled"),
                "getAsBoolean", types()));
        Object rewrittenCards = invoke(migratedRoot, "getAsJsonArray", types(String.class), "bookmarks");
        Object rewrittenSearch = invoke(invoke(rewrittenCards, "get", types(int.class), 0),
                "getAsJsonObject", types());
        assertEquals("legacy query", invoke(invoke(rewrittenSearch, "get", types(String.class), "query"),
                "getAsString", types()));

        Object brokenLegacyRoot = jsonObject();
        addProperty(brokenLegacyRoot, "schema", 1);
        Object brokenLegacySettings = jsonObject();
        addProperty(brokenLegacySettings, "forestKeyCode", "broken");
        jsonAdd(brokenLegacyRoot, "settings", brokenLegacySettings);
        jsonAdd(brokenLegacyRoot, "searches", jsonArray());
        jsonAdd(brokenLegacyRoot, "trees", jsonArray());
        String brokenLegacyJson = gsonString(brokenLegacyRoot);
        Files.writeString(config, brokenLegacyJson);
        call(bookmarks, "load", types());
        assertEquals(brokenLegacyJson, Files.readString(config));
        assertEquals(defaults, call(bookmarks, "getForestBindings", types()));

        Object corruptRoot = jsonObject();
        addProperty(corruptRoot, "schema", 2);
        Object corruptSettings = jsonObject();
        Object corruptBindings = jsonArray();
        Object corruptBinding = jsonObject();
        addProperty(corruptBinding, "type", "FUTURE");
        addProperty(corruptBinding, "name", "");
        addProperty(corruptBinding, "value", -1);
        addProperty(corruptBinding, "modifiers", 64);
        jsonArrayAdd(corruptBindings, corruptBinding);
        jsonAdd(corruptSettings, "forestBindings", corruptBindings);
        jsonAdd(corruptRoot, "settings", corruptSettings);
        jsonAdd(corruptRoot, "searches", jsonArray());
        jsonAdd(corruptRoot, "trees", jsonArray());
        Files.writeString(config, gsonString(corruptRoot));
        call(bookmarks, "load", types());
        assertEquals(defaults, call(bookmarks, "getForestBindings", types()));
    }

    @Test
    void nativeForestBindMatchesPersistsReloadsResetsAndReportsCollisions() throws Exception {
        Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
        Class<?> forestBindType = runtime.type("io.github.mango_clark.emirecipeforest.input.ForestBind");
        Class<?> modifiedKey = runtime.type("dev.emi.emi.input.EmiBind$ModifiedKey");
        Class<?> inputType = runtime.type("com.mojang.blaze3d.platform.InputConstants$Type");
        Class<?> inputKey = runtime.type("com.mojang.blaze3d.platform.InputConstants$Key");
        Class<?> emiInput = runtime.type("dev.emi.emi.input.EmiInput");
        Object bind = forestBindType.getField("INSTANCE").get(null);

        call(bookmarks, "resetForestBindings", types());
        call(forestBindType, bind, "reloadFromBookmarks", types());
        call(emiInput, "setCurrentModifiers", types(int.class), 0);
        assertTrue((boolean) call(forestBindType, bind, "matchesKey", types(int.class, int.class), 70, 0));
        call(emiInput, "setCurrentModifiers", types(int.class), 4);
        assertFalse((boolean) call(forestBindType, bind, "matchesKey", types(int.class, int.class), 70, 0));
        call(emiInput, "setCurrentModifiers", types(int.class), 1);
        assertFalse((boolean) call(forestBindType, bind, "matchesKey", types(int.class, int.class), 70, 0));

        Object keyG = modifiedKey(modifiedKey, inputType, inputKey, "KEYSYM", 71, 1);
        Object mouseLeft = modifiedKey(modifiedKey, inputType, inputKey, "MOUSE", 0, 4);
        Object scan30 = modifiedKey(modifiedKey, inputType, inputKey, "SCANCODE", 30, 2);
        Object keyR = modifiedKey(modifiedKey, inputType, inputKey, "KEYSYM", 82, 5);
        Object ignoredFifth = modifiedKey(modifiedKey, inputType, inputKey, "KEYSYM", 70, 0);
        Object array = java.lang.reflect.Array.newInstance(modifiedKey, 5);
        for (int i = 0; i < 5; i++) {
            java.lang.reflect.Array.set(array, i, List.of(keyG, mouseLeft, scan30, keyR, ignoredFifth).get(i));
        }
        call(forestBindType, bind, "setBinds", types(array.getClass()), array);
        assertEquals(4, ((List<?>) call(bookmarks, "getForestBindings", types())).size());
        Path addonConfig = gameDirectory.resolve("config/emi_recipeforest.json");
        assertTrue(Files.isRegularFile(addonConfig));
        assertFalse(Files.exists(gameDirectory.resolve("config/emi.json")));
        assertFalse(Files.exists(gameDirectory.resolve("config/emi.css")));

        call(emiInput, "setCurrentModifiers", types(int.class), 4);
        assertTrue((boolean) call(forestBindType, bind, "matchesMouse", types(int.class), 0));
        call(emiInput, "setCurrentModifiers", types(int.class), 2);
        assertTrue((boolean) call(forestBindType, bind, "matchesKey", types(int.class, int.class), -1, 30));

        String beforeReload = Files.readString(addonConfig);
        call(forestBindType, bind, "reloadFromBookmarks", types());
        assertEquals(beforeReload, Files.readString(addonConfig));

        Object keyA = modifiedKey(modifiedKey, inputType, inputKey, "KEYSYM", 65, 0);
        call(forestBindType, bind, "setBind", types(int.class, modifiedKey), 0, keyA);
        List<?> collisions = (List<?>) call(forestBindType, bind, "getCollisions", types());
        assertTrue(collisions.stream().anyMatch(collision -> {
            try {
                return "binds.favorite".equals(invoke(collision, "configKey", types()));
            } catch (Exception exception) {
                throw new AssertionError(exception);
            }
        }));
        assertFalse(collisions.stream().anyMatch(collision -> {
            try {
                return "ui.not-a-bind".equals(invoke(collision, "configKey", types()));
            } catch (Exception exception) {
                throw new AssertionError(exception);
            }
        }));

        call(forestBindType, bind, "setToDefault", types());
        List<?> reset = (List<?>) call(bookmarks, "getForestBindings", types());
        assertEquals(1, reset.size());
        assertBinding(reset.get(0), "KEYSYM", "key.keyboard.f", 70, 0);
    }

    @Test
    void batchChangesAreAtomicAcrossRootsAndSharedCosts() throws Exception {
        Object recipe = runtime.recipe("test:batch-safe", runtime.stack("product", 1),
                List.of(runtime.stack("shared", 1)));
        Object first = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        Object second = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
        call(manager, "setCraftingMode", types(boolean.class), true);
        call(manager, "beginPendingResolution", types("dev.emi.emi.api.stack.EmiIngredient",
                "io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$ResolutionScope"),
                runtime.stack("shared", 1), enumConstant(runtime.type(
                        "io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$ResolutionScope"), "ALL_ROOTS"));
        ToLongFunction<Object> tooLarge = tree -> tree == first ? Long.MAX_VALUE : 2;
        assertFalse((boolean) call(manager, "tryChangeBatches", types(List.class, ToLongFunction.class),
                List.of(first, second), tooLarge));
        assertEquals(1L, field(first, "batches"));
        assertEquals(1L, field(second, "batches"));
        assertSame(second, call(manager, "getSelectedTree", types()));
        assertTrue((boolean) call(manager, "isCraftingMode", types()));
        assertTrue((boolean) call(manager, "hasPendingResolution", types()));
        ToLongFunction<Object> unchanged = tree -> 1;
        assertTrue((boolean) call(manager, "tryChangeBatches", types(List.class, ToLongFunction.class),
                List.of(first, second), unchanged));
        assertSame(second, call(manager, "getSelectedTree", types()));
        ToLongFunction<Object> maximum = tree -> tree == first ? Long.MAX_VALUE - 1 : 1;
        assertTrue((boolean) call(manager, "tryChangeBatches", types(List.class, ToLongFunction.class),
                List.of(first, second), maximum));
        assertEquals(Long.MAX_VALUE - 1, field(first, "batches"));
        ToLongFunction<Object> increment = tree -> Math.addExact(Long.MAX_VALUE, 1);
        assertFalse((boolean) call(manager, "tryChangeBatches", types(List.class, ToLongFunction.class),
                List.of(first, second), increment));
        assertEquals(Long.MAX_VALUE - 1, field(first, "batches"));
        assertEquals(1L, field(second, "batches"));
    }

    @Test
    void overflowingBookmarkKeepsStoredQuantityAndLiveForest() throws Exception {
        Object liveRecipe = runtime.recipe("test:live", runtime.stack("live", 1), List.of());
        Object live = call(manager, "add", types("dev.emi.emi.api.recipe.EmiRecipe"), liveRecipe);
        Object savedRecipe = runtime.recipe("test:huge", runtime.stack("huge", 2), List.of());
        registerRecipe(savedRecipe);
        Object root = jsonObject();
        addProperty(root, "recipe", "test:huge");
        addProperty(root, "batches", Long.MAX_VALUE);
        jsonAdd(root, "resolutions", jsonArray());
        jsonAdd(root, "folds", jsonObject());
        Object roots = jsonArray();
        jsonArrayAdd(roots, root);
        Object json = jsonObject();
        addProperty(json, "name", "Huge forest");
        addProperty(json, "selected", 0);
        addProperty(json, "crafting", true);
        jsonAdd(json, "roots", roots);
        Class<?> bookmark = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks$TreeBookmark");
        Method fromJson = bookmark.getDeclaredMethod("fromJson", runtime.type("com.google.gson.JsonObject"), boolean.class);
        fromJson.setAccessible(true);
        Object saved = fromJson.invoke(null, json, false);
        assertFalse((boolean) call(bookmark, saved, "apply", types()));
        assertSame(live, call(manager, "getSelectedTree", types()));
        assertEquals(1, call(manager, "size", types()));
        assertFalse((boolean) call(manager, "isCraftingMode", types()));
        Method toJson = bookmark.getDeclaredMethod("toJson");
        toJson.setAccessible(true);
        Object serialized = toJson.invoke(saved);
        Object serializedRoots = invoke(serialized, "getAsJsonArray", types(String.class), "roots");
        Object serializedRoot = invoke(serializedRoots, "get", types(int.class), 0);
        assertEquals(Long.MAX_VALUE, invoke(invoke(serializedRoot, "get", types(String.class), "batches"),
                "getAsLong", types()));
    }

    private static Object newTree(Object recipe) throws Exception {
        return runtime.type("dev.emi.emi.bom.MaterialTree")
                .getConstructor(runtime.type("dev.emi.emi.api.recipe.EmiRecipe")).newInstance(recipe);
    }

    private static void registerRecipe(Object recipe) throws Exception {
        Object recipeManager = call(runtime.type("dev.emi.emi.api.EmiApi"), "getRecipeManager", types());
        call(recipeManager.getClass(), recipeManager, "put", types("dev.emi.emi.api.recipe.EmiRecipe"), recipe);
    }

    private static void clearResolution(Object ingredient, Object... trees) throws Exception {
        for (Object tree : trees) {
            castMap(field(tree, "resolutions")).remove(ingredient);
        }
    }

    @SuppressWarnings({ "rawtypes", "unchecked" })
    private static Object enumConstant(Class<?> type, String name) {
        return Enum.valueOf((Class) type, name);
    }

    private static Class<?>[] types(Object... names) throws Exception {
        Class<?>[] result = new Class<?>[names.length];
        for (int i = 0; i < names.length; i++) {
            result[i] = names[i] instanceof Class<?> type ? type : runtime.type((String) names[i]);
        }
        return result;
    }

    private static Object call(Class<?> owner, String name, Class<?>[] parameterTypes, Object... args) throws Exception {
        return call(owner, null, name, parameterTypes, args);
    }

    private static Object call(Class<?> owner, Object target, String name, Class<?>[] parameterTypes, Object... args)
            throws Exception {
        return owner.getMethod(name, parameterTypes).invoke(target, args);
    }

    private static Object invoke(Object target, String name, Class<?>[] parameterTypes, Object... args) throws Exception {
        return call(target.getClass(), target, name, parameterTypes, args);
    }

    private static Object field(Object target, String name) throws Exception {
        Field field = findField(target.getClass(), name);
        field.setAccessible(true);
        return field.get(target);
    }

    private static void field(Object target, String name, Object value) throws Exception {
        Field field = findField(target.getClass(), name);
        field.setAccessible(true);
        field.set(target, value);
    }

    private static Field findField(Class<?> type, String name) throws NoSuchFieldException {
        for (Class<?> owner = type; owner != null; owner = owner.getSuperclass()) {
            try {
                return owner.getDeclaredField(name);
            } catch (NoSuchFieldException ignored) {
                // Native EMI costs now have a narrow precision subclass.
            }
        }
        throw new NoSuchFieldException(name);
    }

    private static void addProperty(Object json, String name, Object value) throws Exception {
        Class<?> parameter = value instanceof Number ? Number.class : value instanceof Boolean ? Boolean.class : String.class;
        invoke(json, "addProperty", types(String.class, parameter), name, value);
    }

    private static Object newBinding(Class<?> binding, Class<?> bindingType, String type, String name,
            int value, int modifiers) throws Exception {
        return binding.getConstructor(bindingType, String.class, int.class, int.class)
                .newInstance(enumConstant(bindingType, type), name, value, modifiers);
    }

    private static Object modifiedKey(Class<?> modifiedKey, Class<?> inputType, Class<?> inputKey,
            String type, int value, int modifiers) throws Exception {
        Object keyType = enumConstant(inputType, type);
        Object key = call(inputType, keyType, "getOrCreate", types(int.class), value);
        return modifiedKey.getConstructor(inputKey, int.class).newInstance(key, modifiers);
    }

    private static void assertBinding(Object binding, String type, String name, int value, int modifiers)
            throws Exception {
        assertEquals(type, invoke(binding, "type", types()).toString());
        assertEquals(name, invoke(binding, "name", types()));
        assertEquals(value, invoke(binding, "value", types()));
        assertEquals(modifiers, invoke(binding, "modifiers", types()));
    }

    private static Object jsonObject() throws Exception {
        return runtime.type("com.google.gson.JsonObject").getConstructor().newInstance();
    }

    private static Object jsonArray() throws Exception {
        return runtime.type("com.google.gson.JsonArray").getConstructor().newInstance();
    }

    private static Object jsonPrimitive(Object value) throws Exception {
        return runtime.type("com.google.gson.JsonPrimitive").getConstructor(Object.class).newInstance(value);
    }

    private static void jsonAdd(Object object, String name, Object value) throws Exception {
        invoke(object, "add", types(String.class, "com.google.gson.JsonElement"), name, value);
    }

    private static void jsonArrayAdd(Object array, Object value) throws Exception {
        invoke(array, "add", types("com.google.gson.JsonElement"), value);
    }

    private static String gsonString(Object value) throws Exception {
        Object gson = runtime.type("com.google.gson.Gson").getConstructor().newInstance();
        return (String) invoke(gson, "toJson", types("com.google.gson.JsonElement"), value);
    }

    @SuppressWarnings("unchecked")
    private static Map<Object, Object> castMap(Object value) {
        return (Map<Object, Object>) value;
    }
}
