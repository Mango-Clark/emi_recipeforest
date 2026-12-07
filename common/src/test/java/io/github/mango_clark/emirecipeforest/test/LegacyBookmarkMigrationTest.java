package io.github.mango_clark.emirecipeforest.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class LegacyBookmarkMigrationTest {
    @TempDir Path directory;

    @Test
    void settingsRemainInMemoryUntilFailedWriteCanBeRetried() throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            Path config = directory.resolve("config/emi_recipeforest.json");
            Files.createDirectories(config.getParent());
            Class<?> minecraft = runtime.type("net.minecraft.client.Minecraft");
            minecraft.getField("gameDirectory").set(minecraft.getMethod("getInstance").invoke(null), directory.toFile());
            Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
            bookmarks.getMethod("load").invoke(null);
            Path blocked = Files.createDirectory(config.resolveSibling("emi_recipeforest.json.tmp"));
            bookmarks.getMethod("setListLength", int.class).invoke(null, 12);
            bookmarks.getMethod("load").invoke(null);
            assertEquals(12, bookmarks.getMethod("getListLength").invoke(null));
            Files.delete(blocked);
            bookmarks.getMethod("load").invoke(null);
            assertEquals(12, bookmarks.getMethod("getListLength").invoke(null));
            assertTrue(Files.exists(config));
        }
    }

    @ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(booleans = {true, false})
    void unsupportedOrDamagedConfigurationSurvivesSettingsChanges(boolean unsupported) throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            Class<?> json = runtime.type("com.google.gson.JsonObject");
            Class<?> gson = runtime.type("com.google.gson.Gson");
            Object codec = gson.getConstructor().newInstance();
            Object future = json.getConstructor().newInstance();
            json.getMethod("addProperty", String.class, Number.class).invoke(future, "schema", 4);
            Class<?> array = runtime.type("com.google.gson.JsonArray");
            Object legacySearches = array.getConstructor().newInstance();
            array.getMethod("add", String.class).invoke(legacySearches, "legacy-query");
            json.getMethod("add", String.class, runtime.type("com.google.gson.JsonElement"))
                    .invoke(future, "searches", legacySearches);
            String original = unsupported ? (String) gson.getMethod("toJson", Object.class).invoke(codec, future) : "{broken";
            Path config = directory.resolve("config/emi_recipeforest.json");
            Files.createDirectories(config.getParent());
            Files.writeString(config, original);
            Path emiFile = directory.resolve("emi.json");
            String modernFavorites = "{\"favorites\":[{\"test\":\"keep\"}]}";
            Files.writeString(emiFile, modernFavorites);
            runtime.type("dev.emi.emi.runtime.EmiPersistentData").getField("FILE").set(null, emiFile.toFile());
            Class<?> minecraft = runtime.type("net.minecraft.client.Minecraft");
            minecraft.getField("gameDirectory").set(minecraft.getMethod("getInstance").invoke(null), directory.toFile());
            Class<?> bookmarks = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks");
            bookmarks.getMethod("load").invoke(null);
            bookmarks.getMethod("setListLength", int.class).invoke(null, 12);
            assertEquals(original, Files.readString(config));
            assertEquals(modernFavorites, Files.readString(emiFile));
            Path backup = config.resolveSibling("emi_recipeforest.json.backup");
            Files.move(config, backup);
            bookmarks.getMethod("load").invoke(null);
            bookmarks.getMethod("setListLength", int.class).invoke(null, 12);
            assertEquals(original, Files.readString(backup));
            Object saved = gson.getMethod("fromJson", String.class, Class.class).invoke(codec, Files.readString(config), json);
            Object settings = json.getMethod("getAsJsonObject", String.class).invoke(saved, "settings");
            Object listLength = json.getMethod("get", String.class).invoke(settings, "listLength");
            assertEquals(12, runtime.type("com.google.gson.JsonElement").getMethod("getAsInt").invoke(listLength));
        }
    }

    @Test
    void cp949ReceiptKeepsDeletedFavoritesDeleted() throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            Path config = directory.resolve("config/emi_recipeforest.json");
            Files.createDirectories(config.getParent());
            Class<?> json = runtime.type("com.google.gson.JsonObject");
            Class<?> element = runtime.type("com.google.gson.JsonElement");
            Class<?> array = runtime.type("com.google.gson.JsonArray");
            Object card = json.getConstructor().newInstance();
            json.getMethod("addProperty", String.class, String.class).invoke(card, "type", "search");
            json.getMethod("addProperty", String.class, String.class).invoke(card, "query", "old");
            Object cards = array.getConstructor().newInstance();
            array.getMethod("add", element).invoke(cards, card);
            Object root = json.getConstructor().newInstance();
            json.getMethod("addProperty", String.class, Number.class).invoke(root, "schema", 3);
            json.getMethod("add", String.class, element).invoke(root, "bookmarks", cards);
            Class<?> gson = runtime.type("com.google.gson.Gson");
            Object codec = gson.getConstructor().newInstance();
            Files.writeString(config, (String) gson.getMethod("toJson", Object.class).invoke(codec, root));
            Files.createDirectory(config.resolveSibling("emi_recipeforest.json.tmp"));
            var minecraft = runtime.type("net.minecraft.client.Minecraft");
            minecraft.getField("gameDirectory").set(minecraft.getMethod("getInstance").invoke(null), directory.toFile());
            Path emiFile = directory.resolve("emi.json");
            runtime.type("dev.emi.emi.runtime.EmiPersistentData").getField("FILE").set(null, emiFile.toFile());
            var load = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks").getMethod("load");
            var favorites = (List<?>) runtime.type("dev.emi.emi.runtime.EmiFavorites").getField("favorites").get(null);
            gson.getField("korean").setBoolean(null, true);
            load.invoke(null);
            assertEquals(1, favorites.size());
            favorites.clear();
            String saved = Files.readString(emiFile);
            var charsetField = java.nio.charset.Charset.class.getDeclaredField("defaultCharset");
            charsetField.setAccessible(true);
            var originalCharset = java.nio.charset.Charset.defaultCharset();
            try {
                var korean = java.nio.charset.Charset.forName("MS949");
                Files.write(emiFile, saved.getBytes(korean));
                charsetField.set(null, korean);
                load.invoke(null);
                assertTrue(favorites.isEmpty());
            } finally {
                charsetField.set(null, originalCharset);
            }
        }
    }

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
            Object firstFavorite = favorites.get(0);

            fail.setBoolean(null, false);
            bookmarks.getMethod("load").invoke(null);
            assertEquals(1, favorites.size());
            assertSame(firstFavorite, favorites.get(0));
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

    @ParameterizedTest
    @CsvSource({"0, false", "1, false", "3, false", "1, true"})
    void retryAfterCompletionWriteFailurePreservesEdits(int removed, boolean preexistingCopy) throws Exception {
        try (IsolatedEmiRuntime runtime = new IsolatedEmiRuntime()) {
            Class<?> json = runtime.type("com.google.gson.JsonObject");
            Class<?> element = runtime.type("com.google.gson.JsonElement");
            Class<?> array = runtime.type("com.google.gson.JsonArray");
            var property = json.getMethod("addProperty", String.class, String.class);
            Object bookmarks = array.getConstructor().newInstance();
            for (String query : List.of("crafting", "furnace", "compass")) {
                Object search = json.getConstructor().newInstance();
                property.invoke(search, "type", "search");
                property.invoke(search, "query", query);
                array.getMethod("add", element).invoke(bookmarks, search);
            }
            Object configuration = json.getConstructor().newInstance();
            json.getMethod("addProperty", String.class, Number.class).invoke(configuration, "schema", 3);
            json.getMethod("add", String.class, element).invoke(configuration, "bookmarks", bookmarks);

            Class<?> gson = runtime.type("com.google.gson.Gson");
            Object codec = gson.getConstructor().newInstance();
            String encoded = (String) gson.getMethod("toJson", Object.class).invoke(codec, configuration);
            Path config = directory.resolve("config/emi_recipeforest.json");
            Path blockedWrite = Files.createDirectories(config.resolveSibling("emi_recipeforest.json.tmp"));
            Files.writeString(config, encoded);
            Class<?> minecraft = runtime.type("net.minecraft.client.Minecraft");
            minecraft.getField("gameDirectory").set(minecraft.getMethod("getInstance").invoke(null), directory.toFile());
            Path emiFile = directory.resolve("emi.json");
            Class<?> persistentData = runtime.type("dev.emi.emi.runtime.EmiPersistentData");
            persistentData.getField("FILE").set(null, emiFile.toFile());
            var load = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks").getMethod("load");
            List<?> favorites = (List<?>) runtime.type("dev.emi.emi.runtime.EmiFavorites").getField("favorites").get(null);

            load.invoke(null);
            assertTrue(Files.isRegularFile(emiFile));
            assertEquals(encoded, Files.readString(config));
            assertEquals(3, favorites.size());
            var migratedFlag = runtime.type("io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks")
                    .getDeclaredField("migrated");
            migratedFlag.setAccessible(true);
            assertEquals(false, migratedFlag.getBoolean(null));
            var decode = gson.getMethod("fromJson", String.class, Class.class);
            var diskFavorites = json.getMethod("getAsJsonArray", String.class);
            if (preexistingCopy) {
                // Simulate a copy written by the previous version, then an EMI write failure on upgrade.
                Object previousEmiRoot = json.getConstructor().newInstance();
                Object previousFavorites = diskFavorites.invoke(decode.invoke(codec, Files.readString(emiFile), json), "favorites");
                json.getMethod("add", String.class, element).invoke(previousEmiRoot, "favorites", previousFavorites);
                Files.writeString(emiFile, (String) gson.getMethod("toJson", Object.class).invoke(codec, previousEmiRoot));
                persistentData.getField("fail").setBoolean(null, true);
                load.invoke(null);
                persistentData.getField("fail").setBoolean(null, false);
            }
            List<?> expectedFavorites = new ArrayList<>(favorites.subList(removed, favorites.size()));
            favorites.subList(0, removed).clear();
            persistentData.getMethod("save").invoke(null);
            Object editedFavorites = diskFavorites.invoke(decode.invoke(codec, Files.readString(emiFile), json), "favorites");

            load.invoke(null);
            assertEquals(expectedFavorites, favorites);
            assertEquals(editedFavorites.toString(),
                    diskFavorites.invoke(decode.invoke(codec, Files.readString(emiFile), json), "favorites").toString());

            Files.delete(blockedWrite);
            load.invoke(null);
            assertEquals(expectedFavorites, favorites);
            assertEquals(editedFavorites.toString(),
                    diskFavorites.invoke(decode.invoke(codec, Files.readString(emiFile), json), "favorites").toString());
            Object saved = gson.getMethod("fromJson", String.class, Class.class)
                    .invoke(codec, Files.readString(config), json);
            Object migrated = json.getMethod("get", String.class).invoke(saved, "favoritesMigrated");
            assertTrue((boolean) element.getMethod("getAsBoolean").invoke(migrated));
        }
    }
}
