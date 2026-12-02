package io.github.mango_clark.emirecipeforest.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class LegacyBookmarkMigrationTest {
    @TempDir Path directory;

    @Test
    void migrationPreservesMalformedLegacySettingsAndDoesNotRestoreDeletedFavorites() throws Exception {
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
            bookmarks.getMethod("load").invoke(null);
            Object saved = gson.getMethod("fromJson", String.class, Class.class)
                    .invoke(codec, Files.readString(config), json);
            Object savedSettings = json.getMethod("getAsJsonObject", String.class).invoke(saved, "settings");
            Object value = json.getMethod("get", String.class).invoke(savedSettings, "forestKeyCode");
            assertEquals("broken", element.getMethod("getAsString").invoke(value));
            value = json.getMethod("get", String.class).invoke(savedSettings, "custom");
            assertEquals("keep", element.getMethod("getAsString").invoke(value));
            assertTrue((boolean) json.getMethod("has", String.class).invoke(saved, "favoritesMigrated"));

            @SuppressWarnings("unchecked")
            List<Object> favorites = (List<Object>) runtime.type("dev.emi.emi.runtime.EmiFavorites")
                    .getField("favorites").get(null);
            assertEquals(1, favorites.size());
            favorites.clear();
            bookmarks.getMethod("load").invoke(null);
            assertTrue(favorites.isEmpty());
        }
    }
}
