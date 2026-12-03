package io.github.mango_clark.emirecipeforest.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LegacyBookmarkMigrationTest {
    @TempDir Path directory;

    @Test
    void rootSnapshotPreservesFoldOrderUsedForLegacyFavoriteIds() throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            Class<?> json = runtime.type("com.google.gson.JsonObject");
            Class<?> element = runtime.type("com.google.gson.JsonElement");
            Class<?> snapshot = runtime.type("io.github.mango_clark.emirecipeforest.forest.RootSnapshot");
            var property = json.getMethod("addProperty", String.class, String.class);
            for (List<String> paths : List.of(List.of("0", "1"), List.of("1", "0"))) {
                Object root = json.getConstructor().newInstance();
                Object folds = json.getConstructor().newInstance();
                property.invoke(root, "recipe", "minecraft:crafting_table");
                for (String path : paths) {
                    property.invoke(folds, path, "EXPANDED");
                }
                json.getMethod("add", String.class, element).invoke(root, "folds", folds);
                Object restored = snapshot.getMethod("fromJson", json).invoke(null, root);
                Object encoded = snapshot.getMethod("toJson").invoke(restored);
                Object encodedFolds = json.getMethod("getAsJsonObject", String.class).invoke(encoded, "folds");
                var encodedPaths = (java.util.Set<?>) json.getMethod("keySet").invoke(encodedFolds);
                assertEquals(paths, List.copyOf(encodedPaths));
            }
        }
    }

    @Test
    void migrationRetriesFailedFavoriteWritesAndKeepsTheLegacyBackup() throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            Class<?> json = runtime.type("com.google.gson.JsonObject");
            Class<?> element = runtime.type("com.google.gson.JsonElement");
            Class<?> array = runtime.type("com.google.gson.JsonArray");
            Object root = json.getConstructor().newInstance();
            Object settings = json.getConstructor().newInstance();
            json.getMethod("addProperty", String.class, Number.class).invoke(root, "schema", 1);
            json.getMethod("addProperty", String.class, String.class).invoke(settings, "forestKeyCode", "broken");
            json.getMethod("addProperty", String.class, String.class).invoke(settings, "custom", "keep");
            json.getMethod("add", String.class, element).invoke(root, "settings", settings);
            Object searches = array.getConstructor().newInstance();
            array.getMethod("add", String.class).invoke(searches, "legacy");
            json.getMethod("add", String.class, element).invoke(root, "searches", searches);
            json.getMethod("add", String.class, element).invoke(root, "trees", array.getConstructor().newInstance());

            Class<?> gson = runtime.type("com.google.gson.Gson");
            Object codec = gson.getConstructor().newInstance();
            String encoded = (String) gson.getMethod("toJson", Object.class).invoke(codec, root);
            Path config = directory.resolve("config/emi_recipeforest.json");
            Files.createDirectories(config.getParent());
            Files.writeString(config, encoded);
            Class<?> minecraft = runtime.type("net.minecraft.client.Minecraft");
            Object client = minecraft.getMethod("getInstance").invoke(null);
            minecraft.getField("gameDirectory").set(client, directory.toFile());

            Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
            Class<?> persistentData = runtime.type("dev.emi.emi.runtime.EmiPersistentData");
            persistentData.getField("FILE").set(null, directory.resolve("emi.json").toFile());
            var fail = persistentData.getField("fail");
            @SuppressWarnings("unchecked")
            List<Object> favorites = (List<Object>) runtime.type("dev.emi.emi.runtime.EmiFavorites")
                    .getField("favorites").get(null);

            fail.setBoolean(null, true);
            bookmarks.getMethod("load").invoke(null);
            assertEquals(encoded, Files.readString(config));
            assertEquals(1, favorites.size());
            Object firstFavorite = favorites.getFirst();

            fail.setBoolean(null, false);
            bookmarks.getMethod("load").invoke(null);
            assertEquals(1, favorites.size());
            assertSame(firstFavorite, favorites.getFirst());
            Object saved = gson.getMethod("fromJson", String.class, Class.class)
                    .invoke(codec, Files.readString(config), json);
            Object savedSettings = json.getMethod("getAsJsonObject", String.class).invoke(saved, "settings");
            Object value = json.getMethod("get", String.class).invoke(savedSettings, "forestKeyCode");
            assertEquals("broken", element.getMethod("getAsString").invoke(value));
            value = json.getMethod("get", String.class).invoke(savedSettings, "custom");
            assertEquals("keep", element.getMethod("getAsString").invoke(value));
            assertTrue((boolean) json.getMethod("has", String.class).invoke(saved, "favoritesMigrated"));

            favorites.clear();
            bookmarks.getMethod("load").invoke(null);
            assertTrue(favorites.isEmpty());
        }
    }
}
