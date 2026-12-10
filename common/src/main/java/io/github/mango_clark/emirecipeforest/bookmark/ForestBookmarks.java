package io.github.mango_clark.emirecipeforest.bookmark;

import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import dev.emi.emi.runtime.EmiFavorite;
import dev.emi.emi.runtime.EmiFavorites;
import dev.emi.emi.runtime.EmiPersistentData;
import dev.emi.emi.api.stack.serializer.EmiIngredientSerializer;
import java.util.function.Consumer;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.screen.tooltip.EmiTooltip;
import dev.emi.emi.screen.tooltip.TagTooltipComponent;
import dev.emi.emi.api.render.EmiTexture;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.bom.MaterialTree;
import dev.emi.emi.bom.FoldState;
import dev.emi.emi.screen.EmiScreenManager;
import io.github.mango_clark.emirecipeforest.Constants;
import io.github.mango_clark.emirecipeforest.forest.ForestManager;
import io.github.mango_clark.emirecipeforest.forest.RootSnapshot;
import io.github.mango_clark.emirecipeforest.input.ForestBind;
import io.github.mango_clark.emirecipeforest.screen.RecipeForestTextures;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Items;

/** Search and forest favorites, addon settings, and the legacy bookmark backup. */
public final class ForestBookmarks {
    private static final int SCHEMA_VERSION = 3;
    private static final int PREVIOUS_SCHEMA_VERSION = 2;
    private static final int LEGACY_SCHEMA_VERSION = 1;
    /** Default maximum number of visible rows in the Forest list. */
    public static final int DEFAULT_LIST_LENGTH = 64;
    /** Upper bound accepted by the list-length setting. */
    public static final int LIST_LENGTH_LIMIT = 256;
    /** Maximum number of persisted inputs for the Forest action. */
    public static final int MAX_FOREST_BINDINGS = 4;
    /** EMI modifier mask used by the default {@code Shift+F} binding. */
    public static final int SHIFT_MODIFIER = 4;
    /** GLFW key code for F, retained for migration and source compatibility. */
    public static final int DEFAULT_FOREST_KEY_CODE = 70;
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static final List<EmiIngredient> CARDS = new ArrayList<>();
    private static final String MIGRATION_RECEIPT_KEY = "emi_recipeforest:migrated_bookmarks";
    private static boolean migrated;
    private static String migrationReceipt;
    private static JsonObject preservedLegacyRoot;
    private static boolean protectConfig;
    private static boolean dirty;
    private static int rootGridColumns = 8;
    private static int rootGridRows = 2;
    private static int listLength = DEFAULT_LIST_LENGTH;
    private static ResolutionScope resolutionScope = ResolutionScope.ALL_ROOTS;
    private static RootLayout rootLayout = RootLayout.LIST;
    private static QuantityMode quantityMode = QuantityMode.ICON;
    private static List<ForestBinding> forestBindings = defaultForestBindings();
    private static boolean boxEnabled = true;
    private static int stacksPerBox = 27;

    /** Controls which roots receive an EMI recipe resolution. */
    public enum ResolutionScope {
        /** Apply to every live root. */
        ALL_ROOTS,
        /** Apply only to roots containing the resolved ingredient. */
        MATCHING_ROOTS,
        /** Apply only to the selected root. */
        SELECTED_ROOT
    }

    /** Available root-panel layouts. */
    public enum RootLayout {
        /** Vertically scrolling detailed root rows. */
        LIST,
        /** Paged compact root cells. */
        GRID
    }

    /** Available quantity presentation modes. */
    public enum QuantityMode {
        /** Box, stack, and item icons. */
        ICON,
        /** Compact textual quantities. */
        TEXT
    }

    /** Persisted input device categories understood by Minecraft. */
    public enum BindingType {
        /** Layout-aware key symbol. */
        KEYSYM,
        /** Physical keyboard scan code. */
        SCANCODE,
        /** Mouse button. */
        MOUSE
    }

    /**
     * Loader-neutral representation accepted by EMI's ModifiedKey adapter.
     *
     * @param type input device category
     * @param name stable input name
     * @param value GLFW or mouse code
     * @param modifiers EMI modifier mask
     */
    public record ForestBinding(BindingType type, String name, int value, int modifiers) {
        /** Validates and normalizes a serialized binding. */
        public ForestBinding {
            Objects.requireNonNull(type, "type");
            name = normalize(name);
            if (name.isEmpty() || value < 0 || (modifiers & ~7) != 0) {
                throw new IllegalArgumentException("Invalid RecipeForest binding");
            }
        }
    }

    private ForestBookmarks() {
    }

    /** Returns all addon-owned cards in sidebar order.
     * @return immutable combined search and tree bookmark cards
     */
    public static List<EmiIngredient> cards() {
        return List.copyOf(CARDS);
    }

    /** Returns persisted search cards.
     * @return immutable search bookmark list
     */
    public static List<SearchBookmark> searches() {
        return EmiFavorites.favorites.stream().map(EmiFavorite::getStack).filter(SearchBookmark.class::isInstance).map(SearchBookmark.class::cast).toList();
    }

    /** Returns persisted tree cards.
     * @return immutable tree bookmark list
     */
    public static List<TreeBookmark> trees() {
        return EmiFavorites.favorites.stream().map(EmiFavorite::getStack).filter(TreeBookmark.class::isInstance).map(TreeBookmark.class::cast).toList();
    }

    /** Returns the root-grid width.
     * @return configured column count
     */
    public static int getRootGridColumns() {
        return rootGridColumns;
    }

    /** Returns the root-grid height.
     * @return configured row count
     */
    public static int getRootGridRows() {
        return rootGridRows;
    }

    /**
     * Persists a clamped root-grid size.
     *
     * @param columns requested columns
     * @param rows requested rows
     */
    public static void setRootGridSize(int columns, int rows) {
        rootGridColumns = clamp(columns, 1, 16);
        rootGridRows = clamp(rows, 1, 8);
        save();
    }

    /** Returns the configured maximum number of visible Forest list rows.
     * @return maximum visible list rows
     */
    public static int getListLength() {
        return listLength;
    }

    /** Persists a bounded maximum number of visible Forest list rows.
     * @param rows requested maximum visible row count
     */
    public static void setListLength(int rows) {
        listLength = clamp(rows, 1, LIST_LENGTH_LIMIT);
        save();
    }

    /** Returns the default resolution scope.
     * @return persisted resolution scope
     */
    public static ResolutionScope getResolutionScope() {
        return resolutionScope;
    }

    /** Persists the default resolution scope.
     * @param scope non-null scope
     */
    public static void setResolutionScope(ResolutionScope scope) {
        resolutionScope = Objects.requireNonNull(scope, "scope");
        save();
    }

    /** Returns the root-panel layout.
     * @return persisted root layout
     */
    public static RootLayout getRootLayout() {
        return rootLayout;
    }

    /** Persists the root-panel layout.
     * @param layout non-null layout
     */
    public static void setRootLayout(RootLayout layout) {
        rootLayout = Objects.requireNonNull(layout, "layout");
        save();
    }

    /** Returns the quantity presentation.
     * @return persisted quantity mode
     */
    public static QuantityMode getQuantityMode() {
        return quantityMode;
    }

    /** Persists the quantity presentation.
     * @param mode non-null mode
     */
    public static void setQuantityMode(QuantityMode mode) {
        quantityMode = Objects.requireNonNull(mode, "mode");
        save();
    }

    /** Returns the Forest action inputs.
     * @return immutable persisted bindings
     */
    public static List<ForestBinding> getForestBindings() {
        return List.copyOf(forestBindings);
    }

    /**
     * Normalizes, limits, and persists Forest input bindings.
     *
     * @param bindings bindings to persist
     */
    public static void setForestBindings(List<ForestBinding> bindings) {
        Objects.requireNonNull(bindings, "bindings");
        List<ForestBinding> validated = new ArrayList<>(Math.min(bindings.size(), MAX_FOREST_BINDINGS));
        for (ForestBinding binding : bindings) {
            if (binding != null && validated.size() < MAX_FOREST_BINDINGS && !validated.contains(binding)) {
                validated.add(binding);
            }
        }
        forestBindings = List.copyOf(validated);
        save();
    }

    /** Restores and persists the default Forest inputs. */
    public static void resetForestBindings() {
        forestBindings = defaultForestBindings();
        save();
    }

    /**
     * Temporary compatibility for callers replaced by the native EMI bind adapter in the next wave.
     *
     * @return first persisted keysym, or the legacy default
     */
    @Deprecated
    public static int getForestKeyCode() {
        return forestBindings.stream().filter(binding -> binding.type == BindingType.KEYSYM)
                .mapToInt(ForestBinding::value).findFirst().orElse(DEFAULT_FOREST_KEY_CODE);
    }

    /**
     * Temporary compatibility for callers replaced by the native EMI bind adapter in the next wave.
     *
     * @param keyCode legacy GLFW key code
     */
    @Deprecated
    public static void setForestKeyCode(int keyCode) {
        forestBindings = migratedBindings(keyCode);
        save();
    }

    /** Reports whether box grouping is enabled.
     * @return whether complete stacks are grouped into boxes
     */
    public static boolean isBoxEnabled() {
        return boxEnabled;
    }

    /** Persists the box-grouping toggle.
     * @param enabled whether box grouping is enabled
     */
    public static void setBoxEnabled(boolean enabled) {
        boxEnabled = enabled;
        save();
    }

    /** Returns the box capacity in stacks.
     * @return configured stacks per box
     */
    public static int getStacksPerBox() {
        return stacksPerBox;
    }

    /** Persists a clamped box capacity.
     * @param stacks requested stacks per box
     */
    public static void setStacksPerBox(int stacks) {
        stacksPerBox = clamp(stacks, 1, 256);
        save();
    }

    /** Captures the settings edited through EMI's configuration screen. */
    public static ConfigState captureConfigState() {
        return new ConfigState(resolutionScope, rootLayout, quantityMode, forestBindings, boxEnabled,
                stacksPerBox, rootGridColumns, rootGridRows, listLength);
    }

    /** Restores a configuration-screen snapshot with a single persistence write. */
    public static void restoreConfigState(ConfigState state) {
        Objects.requireNonNull(state, "state");
        resolutionScope = state.resolutionScope;
        rootLayout = state.rootLayout;
        quantityMode = state.quantityMode;
        forestBindings = List.copyOf(state.forestBindings);
        boxEnabled = state.boxEnabled;
        stacksPerBox = state.stacksPerBox;
        rootGridColumns = state.rootGridColumns;
        rootGridRows = state.rootGridRows;
        listLength = state.listLength;
        save();
    }

    /** Applies the default settings and the actual EMI binding in one reset. */
    public static void resetConfig() {
        restoreConfigState(new ConfigState(ResolutionScope.ALL_ROOTS, RootLayout.LIST, QuantityMode.ICON,
                defaultForestBindings(), true, 27, 8, 2, DEFAULT_LIST_LENGTH));
        ForestBind.INSTANCE.reloadFromBookmarks();
    }

    /** Immutable configuration-screen state used by EMI's Revert operation. */
    public record ConfigState(ResolutionScope resolutionScope, RootLayout rootLayout, QuantityMode quantityMode,
            List<ForestBinding> forestBindings, boolean boxEnabled, int stacksPerBox, int rootGridColumns,
            int rootGridRows, int listLength) {
        public ConfigState {
            Objects.requireNonNull(resolutionScope, "resolutionScope");
            Objects.requireNonNull(rootLayout, "rootLayout");
            Objects.requireNonNull(quantityMode, "quantityMode");
            forestBindings = List.copyOf(forestBindings);
        }

        /** Counts configuration entries that differ from this snapshot. */
        public int countChanges(ConfigState current) {
            Objects.requireNonNull(current, "current");
            int changes = 0;
            changes += resolutionScope != current.resolutionScope ? 1 : 0;
            changes += rootLayout != current.rootLayout ? 1 : 0;
            changes += quantityMode != current.quantityMode ? 1 : 0;
            changes += !forestBindings.equals(current.forestBindings) ? 1 : 0;
            changes += boxEnabled != current.boxEnabled ? 1 : 0;
            changes += stacksPerBox != current.stacksPerBox ? 1 : 0;
            changes += rootGridColumns != current.rootGridColumns || rootGridRows != current.rootGridRows ? 1 : 0;
            changes += listLength != current.listLength ? 1 : 0;
            return changes;
        }
    }

    /**
     * Adds a normalized search bookmark unless an equivalent one already exists.
     *
     * @param query search text
     * @return new or existing bookmark, or {@code null} for an empty query
     */
    public static SearchBookmark addSearch(String query) {
        String normalized = normalize(query);
        if (normalized.isEmpty()) {
            return null;
        }
        for (SearchBookmark bookmark : searches()) {
            if (bookmark.query.equals(normalized)) {
                return bookmark;
            }
        }
        SearchBookmark bookmark = new SearchBookmark(normalized);
        EmiFavorites.favorites.add(new EmiFavorite(bookmark, null));
        EmiPersistentData.save();
        EmiScreenManager.repopulatePanels(SidebarType.FAVORITES);
        return bookmark;
    }

    /**
     * Captures and persists the current forest.
     *
     * @param name bookmark name
     * @return captured bookmark, or {@code null} when the forest has no serializable roots
     */
    public static TreeBookmark addTree(String name) {
        TreeBookmark bookmark = TreeBookmark.capture(normalizeName(name));
        if (bookmark.roots.isEmpty()) {
            return null;
        }
        EmiFavorites.favorites.add(new EmiFavorite(bookmark, null));
        EmiPersistentData.save();
        EmiScreenManager.repopulatePanels(SidebarType.FAVORITES);
        return bookmark;
    }

    /**
     * Callback target for a screen or mixin that owns the text-entry UI.
     *
     * @return callback that captures the current forest under the supplied name
     */
    public static Consumer<String> saveCurrentTreeCallback() {
        return ForestBookmarks::addTree;
    }

    /**
     * Renames an owned tree bookmark.
     *
     * @param bookmark bookmark to rename
     * @param name replacement name
     * @return whether the bookmark is still owned
     */
    public static boolean rename(TreeBookmark bookmark, String name) {
        if (EmiFavorites.favorites.stream().noneMatch(f -> f.getStack() == bookmark)) {
            return false;
        }
        bookmark.name = normalizeName(name);
        EmiPersistentData.save();
        return true;
    }

    /**
     * Applies a search card or restores a tree card to live state.
     *
     * @param card bookmark card
     * @return whether the card type was supported and restoration succeeded
     */
    public static boolean apply(EmiIngredient card) {
        if (card instanceof SearchBookmark search) {
            search.apply();
            return true;
        }
        return card instanceof TreeBookmark tree && tree.apply();
    }

    /** Loads addon configuration, bookmark cards, and bindings on the client thread. */
    public static void load() {
        Minecraft client = Minecraft.getInstance();
        if (client.isSameThread()) {
            loadOnClientThread();
        } else {
            // EMI's reload worker refreshes the client panels after this hook returns.
            client.submit(ForestBookmarks::loadOnClientThread).join();
        }
    }

    private static void loadOnClientThread() {
        if (dirty && !save()) {
            return;
        }
        loadFromDisk();
        migrate();
        ForestBind.INSTANCE.reloadFromBookmarks();
    }

    private static void loadFromDisk() {
        CARDS.clear();
        migrated = false;
        migrationReceipt = null;
        preservedLegacyRoot = null;
        protectConfig = false;
        rootGridColumns = 8;
        rootGridRows = 2;
        listLength = DEFAULT_LIST_LENGTH;
        resolutionScope = ResolutionScope.ALL_ROOTS;
        rootLayout = RootLayout.LIST;
        quantityMode = QuantityMode.ICON;
        forestBindings = defaultForestBindings();
        boxEnabled = true;
        stacksPerBox = 27;
        Path path = path();
        if (Files.notExists(path)) {
            return;
        }
        protectConfig = true;
        try {
            JsonObject root = GSON.fromJson(Files.readString(path, StandardCharsets.UTF_8), JsonObject.class);
            int schema = root == null ? -1 : intValue(root, "schema", -1);
            boolean preserveMalformedLegacyBindings = false;
            if (root == null || (schema != LEGACY_SCHEMA_VERSION && schema != PREVIOUS_SCHEMA_VERSION
                    && schema != SCHEMA_VERSION)) {
                Constants.LOG.warn("Ignoring unsupported RecipeForest bookmark schema in {}", path);
                return;
            }
            if (root.has("settings") && root.get("settings").isJsonObject()) {
                JsonObject settings = root.getAsJsonObject("settings");
                rootGridColumns = clamp(intValue(settings, "rootGridColumns", 8), 1, 16);
                rootGridRows = clamp(intValue(settings, "rootGridRows", 2), 1, 8);
                // maxRoots was the pre-fix name for this UI setting. Keep it as a read-only fallback.
                listLength = clamp(intValue(settings, "listLength",
                        intValue(settings, "maxRoots", DEFAULT_LIST_LENGTH)), 1, LIST_LENGTH_LIMIT);
                resolutionScope = enumValue(settings, "resolutionScope", ResolutionScope.class,
                        ResolutionScope.ALL_ROOTS);
                rootLayout = enumValue(settings, "rootLayout", RootLayout.class, RootLayout.LIST);
                quantityMode = enumValue(settings, "quantityMode", QuantityMode.class, QuantityMode.ICON);
                forestBindings = readForestBindings(settings);
                preserveMalformedLegacyBindings = schema == LEGACY_SCHEMA_VERSION
                        && !settings.has("forestBindings") && settings.has("forestKeyCode")
                        && !validLegacyKeyCode(settings);
                boxEnabled = booleanValue(settings, "boxEnabled", true);
                stacksPerBox = clamp(intValue(settings, "stacksPerBox", 27), 1, 256);
            }
            if (preserveMalformedLegacyBindings) {
                preservedLegacyRoot = root;
            }
            migrated = booleanValue(root, "favoritesMigrated", false);
            if (schema == SCHEMA_VERSION) {
                loadOrderedBookmarks(array(root, "bookmarks"));
            } else {
                loadLegacyBookmarks(root);
            }
            protectConfig = hasMalformedSettings(root) || hasMalformedBookmarks(root, schema);
            if (protectConfig) {
                Constants.LOG.warn("Preserving RecipeForest configuration with malformed data in {}", path);
            }
            if (schema != SCHEMA_VERSION && !preserveMalformedLegacyBindings) {
                save();
            }
        } catch (Exception exception) {
            Constants.LOG.error("Could not load RecipeForest bookmarks from {}", path, exception);
        }
    }

    /** Persists addon configuration and bookmarks with an atomic replacement when supported. */
    public static boolean save() {
        JsonObject root = new JsonObject();
        root.addProperty("schema", SCHEMA_VERSION);
        root.addProperty("favoritesMigrated", migrated);
        JsonObject settings = new JsonObject();
        settings.addProperty("rootGridColumns", rootGridColumns);
        settings.addProperty("rootGridRows", rootGridRows);
        settings.addProperty("listLength", listLength);
        settings.addProperty("resolutionScope", resolutionScope.name());
        settings.addProperty("rootLayout", rootLayout.name());
        settings.addProperty("quantityMode", quantityMode.name());
        JsonArray bindings = new JsonArray();
        for (ForestBinding binding : forestBindings) {
            JsonObject object = new JsonObject();
            object.addProperty("type", binding.type.name());
            object.addProperty("name", binding.name);
            object.addProperty("value", binding.value);
            object.addProperty("modifiers", binding.modifiers);
            bindings.add(object);
        }
        settings.add("forestBindings", bindings);
        settings.addProperty("boxEnabled", boxEnabled);
        settings.addProperty("stacksPerBox", stacksPerBox);
        root.add("settings", settings);
        JsonArray bookmarks = new JsonArray();
        for (EmiIngredient card : CARDS) {
            JsonObject object;
            if (card instanceof SearchBookmark search) {
                object = new JsonObject();
                object.addProperty("type", "search");
                object.addProperty("query", search.query);
            } else if (card instanceof TreeBookmark tree) {
                object = tree.toJson();
                object.addProperty("type", "tree");
            } else {
                continue;
            }
            bookmarks.add(object);
        }
        root.add("bookmarks", bookmarks);

        boolean success = writeRoot(root);
        boolean wasDirty = dirty;
        dirty = !success && !protectConfig;
        if (!success && !wasDirty) {
            Minecraft client = Minecraft.getInstance();
            if (client.player != null) {
                client.player.displayClientMessage(Component.translatable("message.emi_recipeforest.save_failed"), false);
            }
        }
        EmiScreenManager.repopulatePanels(SidebarType.FAVORITES);
        return success;
    }

    private static boolean writeRoot(JsonObject root) {
        Path target = path();
        if (protectConfig) {
            Constants.LOG.warn("Not overwriting unreadable RecipeForest configuration {}; back it up or repair it before restarting", target);
            return false;
        }
        Path temporary = target.resolveSibling(target.getFileName() + ".tmp");
        try {
            Files.createDirectories(target.getParent());
            Files.writeString(temporary, GSON.toJson(root), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            return true;
        } catch (IOException exception) {
            Constants.LOG.error("Could not save RecipeForest bookmarks to {}", target, exception);
            return false;
        }
    }

    public static EmiIngredient bookmark(EmiIngredient ingredient) {
        if (ingredient instanceof EmiFavorite favorite) ingredient = favorite.getStack();
        return ingredient instanceof SearchBookmark || ingredient instanceof TreeBookmark ? ingredient : null;
    }

    public static String bookmarkId(EmiIngredient ingredient) {
        EmiIngredient item = bookmark(ingredient);
        if (item instanceof SearchBookmark search) return search.id;
        if (item instanceof TreeBookmark tree) return tree.id;
        return null;
    }

    public static void registerSerializers(dev.emi.emi.api.EmiInitRegistry registry) {
        registry.addIngredientSerializer(SearchBookmark.class, new EmiIngredientSerializer<SearchBookmark>() {
            public String getType() { return "emi_recipeforest:search"; }
            public EmiIngredient deserialize(JsonElement element) {
                JsonObject object = element.getAsJsonObject();
                SearchBookmark item = new SearchBookmark(object.get("query").getAsString());
                item.id = object.get("id").getAsString();
                return item;
            }
            public JsonElement serialize(SearchBookmark item) {
                JsonObject object = new JsonObject();
                object.addProperty("type", getType());
                object.addProperty("id", item.id);
                object.addProperty("query", item.query);
                return object;
            }
        });
        registry.addIngredientSerializer(TreeBookmark.class, new EmiIngredientSerializer<TreeBookmark>() {
            public String getType() { return "emi_recipeforest:forest"; }
            public EmiIngredient deserialize(JsonElement element) {
                JsonObject object = element.getAsJsonObject();
                TreeBookmark item = TreeBookmark.fromJson(object, true);
                item.id = object.get("id").getAsString();
                return item;
            }
            public JsonElement serialize(TreeBookmark item) {
                JsonObject object = item.toJson();
                object.addProperty("type", getType());
                object.addProperty("id", item.id);
                return object;
            }
        });
    }

    private static void migrate() {
        if (migrated || CARDS.isEmpty()) return;
        List<String> ids = new ArrayList<>(CARDS.size());
        for (int i = 0; i < CARDS.size(); i++) {
            EmiIngredient card = CARDS.get(i);
            String payload = card instanceof SearchBookmark search ? "search:" + search.query
                    : "forest:" + ((TreeBookmark) card).toJson().toString();
            String id = UUID.nameUUIDFromBytes(("recipeforest-migration:" + i + ":" + payload)
                    .getBytes(StandardCharsets.UTF_8)).toString();
            if (card instanceof SearchBookmark search) search.id = id;
            if (card instanceof TreeBookmark tree) tree.id = id;
            ids.add(id);
        }
        migrationReceipt = UUID.nameUUIDFromBytes(String.join(",", ids).getBytes(StandardCharsets.UTF_8)).toString();
        if (hasSavedMigration()) {
            completeMigration();
            return;
        }
        for (EmiIngredient card : CARDS) {
            String id = bookmarkId(card);
            if (EmiFavorites.favorites.stream().noneMatch(f -> id.equals(bookmarkId(f)))) {
                EmiFavorites.favorites.add(new EmiFavorite(card, null));
            }
        }
        EmiPersistentData.save();
        if (hasSavedMigration()) completeMigration();
    }

    /** Saves proof of the copy alongside EMI favorites so later deletions can be kept on retry. */
    public static void addMigrationReceipt(JsonObject root) {
        if (migrationReceipt == null) return;
        if (migrated || containsLegacyCards(root) || hasSavedMigration()) {
            root.addProperty(MIGRATION_RECEIPT_KEY, migrationReceipt);
        }
    }

    private static boolean containsLegacyCards(JsonObject root) {
        Set<String> remaining = new HashSet<>();
        for (EmiIngredient card : CARDS) remaining.add(bookmarkId(card));
        for (JsonElement favorite : array(root, "favorites")) {
            if (favorite.isJsonObject()) {
                JsonElement stack = favorite.getAsJsonObject().get("stack");
                if (stack != null && stack.isJsonObject()) {
                    remaining.remove(stringValue(stack.getAsJsonObject(), "id", ""));
                }
            }
        }
        return remaining.isEmpty();
    }

    private static boolean hasSavedMigration() {
        Path file = EmiPersistentData.FILE.toPath();
        if (!Files.isRegularFile(file)) return false;
        try {
            JsonObject root = GSON.fromJson(Files.readString(file, Charset.defaultCharset()), JsonObject.class);
            // An older version could have saved the full copy before receipts were added.
            return root != null && (migrationReceipt.equals(stringValue(root, MIGRATION_RECEIPT_KEY, ""))
                    || containsLegacyCards(root));
        } catch (Exception exception) {
            Constants.LOG.error("Could not verify migrated RecipeForest favorites", exception);
            return false;
        }
    }

    private static void completeMigration() {
        migrated = true;
        if (preservedLegacyRoot != null) {
            preservedLegacyRoot.addProperty("favoritesMigrated", true);
            if (!writeRoot(preservedLegacyRoot)) {
                migrated = false;
                preservedLegacyRoot.addProperty("favoritesMigrated", false);
            }
        } else {
            if (!save()) migrated = false;
        }
    }

    private static Path path() {
        return Minecraft.getInstance().gameDirectory.toPath().resolve("config").resolve("emi_recipeforest.json");
    }

    private static String normalize(String value) {
        return value == null ? "" : value.strip();
    }

    private static String normalizeName(String value) {
        String normalized = normalize(value);
        return normalized.isEmpty() ? "Recipe Forest" : normalized;
    }

    private static JsonArray array(JsonObject object, String key) {
        return object.has(key) && object.get(key).isJsonArray() ? object.getAsJsonArray(key) : new JsonArray();
    }

    private static String stringValue(JsonObject object, String key, String fallback) {
        return object.has(key) && object.get(key).isJsonPrimitive() ? object.get(key).getAsString() : fallback;
    }

    private static void loadOrderedBookmarks(JsonArray bookmarks) {
        for (JsonElement element : bookmarks) {
            try {
                if (!element.isJsonObject()) {
                    continue;
                }
                JsonObject object = element.getAsJsonObject();
                String type = stringValue(object, "type", "");
                if ("search".equals(type)) {
                    loadSearch(object.get("query"));
                } else if ("tree".equals(type)) {
                    loadTree(object);
                }
            } catch (RuntimeException exception) {
                Constants.LOG.warn("Skipping malformed RecipeForest bookmark", exception);
            }
        }
    }

    private static void loadLegacyBookmarks(JsonObject root) {
        for (JsonElement element : array(root, "searches")) {
            loadSearch(element);
        }
        for (JsonElement element : array(root, "trees")) {
            if (element.isJsonObject()) {
                loadTree(element.getAsJsonObject());
            }
        }
    }

    private static void loadSearch(JsonElement element) {
        try {
            if (element == null || !element.isJsonPrimitive()) {
                return;
            }
            String query = normalize(element.getAsString());
            if (!query.isEmpty() && CARDS.stream().noneMatch(card -> card instanceof SearchBookmark search && search.query.equals(query))) {
                CARDS.add(new SearchBookmark(query));
            }
        } catch (RuntimeException exception) {
            Constants.LOG.warn("Skipping malformed RecipeForest search bookmark", exception);
        }
    }

    private static void loadTree(JsonObject object) {
        try {
            TreeBookmark bookmark = TreeBookmark.fromJson(object, false);
            if (!bookmark.roots.isEmpty()) {
                CARDS.add(bookmark);
            }
        } catch (Exception exception) {
            Constants.LOG.warn("Skipping invalid RecipeForest bookmark", exception);
        }
    }

    private static boolean hasMalformedBookmarks(JsonObject root, int schema) {
        try {
            if (schema == SCHEMA_VERSION) {
                if (root.has("bookmarks")) {
                    for (JsonElement entry : root.getAsJsonArray("bookmarks")) {
                        JsonObject bookmark = entry.getAsJsonObject();
                        String type = bookmark.get("type").getAsString();
                        if ("search".equals(type)) {
                            if (bookmark.get("query").getAsString().isBlank()) return true;
                        } else if ("tree".equals(type)) {
                            if (malformedTreeBookmark(bookmark)) return true;
                        } else {
                            return true;
                        }
                    }
                }
            } else {
                if (root.has("searches")) {
                    for (JsonElement search : root.getAsJsonArray("searches")) {
                        if (search.getAsString().isBlank()) return true;
                    }
                }
                if (root.has("trees")) {
                    for (JsonElement tree : root.getAsJsonArray("trees")) {
                        if (malformedTreeBookmark(tree.getAsJsonObject())) return true;
                    }
                }
            }
            return false;
        } catch (RuntimeException exception) {
            return true;
        }
    }

    private static boolean malformedTreeBookmark(JsonObject tree) {
        if (tree.has("name")) tree.get("name").getAsString();
        if (tree.has("selected")) tree.get("selected").getAsInt();
        if (tree.has("crafting")) {
            String value = tree.get("crafting").getAsString();
            if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) return true;
        }
        if (!tree.has("roots")) return true;
        JsonArray roots = tree.getAsJsonArray("roots");
        if (roots.size() == 0) return true;
        for (JsonElement entry : roots) {
            JsonObject root = entry.getAsJsonObject();
            if (root.get("recipe").getAsString().isBlank()) return true;
            if (root.has("batches") && root.get("batches").getAsLong() < 1) return true;
            if (root.has("folds")) {
                JsonObject folds = root.getAsJsonObject("folds");
                for (String path : folds.keySet()) FoldState.valueOf(folds.get(path).getAsString());
            }
            if (root.has("foldKeys")) {
                JsonObject keys = root.getAsJsonObject("foldKeys");
                for (String path : keys.keySet()) {
                    JsonObject key = keys.getAsJsonObject(path);
                    JsonElement ingredient = key.get("ingredient");
                    if (ingredient == null || !(ingredient.isJsonObject() || ingredient.isJsonArray()
                            || ingredient.isJsonPrimitive()) || key.get("occurrence").getAsInt() < 0) return true;
                }
            }
            if (root.has("resolutions")) {
                for (JsonElement resolution : root.getAsJsonArray("resolutions")) {
                    JsonObject object = resolution.getAsJsonObject();
                    if (!object.has("ingredient") || object.get("ingredient") == null) return true;
                    if (object.has("recipe")) object.get("recipe").getAsString();
                }
            }
        }
        return false;
    }

    private static boolean hasMalformedSettings(JsonObject root) {
        if (!root.has("settings")) {
            return false;
        }
        if (!root.get("settings").isJsonObject()) {
            return true;
        }
        JsonObject settings = root.getAsJsonObject("settings");
        try {
            for (String key : List.of("rootGridColumns", "rootGridRows", "listLength", "maxRoots",
                    "forestKeyCode", "stacksPerBox")) {
                if (settings.has(key)) {
                    settings.get(key).getAsInt();
                }
            }
            if (settings.has("resolutionScope")) {
                ResolutionScope.valueOf(settings.get("resolutionScope").getAsString());
            }
            if (settings.has("rootLayout")) {
                RootLayout.valueOf(settings.get("rootLayout").getAsString());
            }
            if (settings.has("quantityMode")) {
                QuantityMode.valueOf(settings.get("quantityMode").getAsString());
            }
            if (settings.has("boxEnabled")) {
                String value = settings.get("boxEnabled").getAsString();
                if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
                    return true;
                }
            }
            if (settings.has("forestBindings")) {
                if (!settings.get("forestBindings").isJsonArray()) {
                    return true;
                }
                JsonArray bindings = settings.getAsJsonArray("forestBindings");
                if (bindings.size() > MAX_FOREST_BINDINGS) {
                    return true;
                }
                for (JsonElement element : bindings) {
                    JsonObject binding = element.getAsJsonObject();
                    new ForestBinding(BindingType.valueOf(binding.get("type").getAsString()),
                            binding.get("name").getAsString(), binding.get("value").getAsInt(),
                            binding.get("modifiers").getAsInt());
                }
            }
            return false;
        } catch (RuntimeException exception) {
            return true;
        }
    }

    private static List<ForestBinding> readForestBindings(JsonObject settings) {
        if (!settings.has("forestBindings")) {
            return validLegacyKeyCode(settings)
                    ? migratedBindings(intValue(settings, "forestKeyCode", DEFAULT_FOREST_KEY_CODE))
                    : defaultForestBindings();
        }
        if (!settings.get("forestBindings").isJsonArray()) {
            return defaultForestBindings();
        }
        JsonArray serialized = settings.getAsJsonArray("forestBindings");
        List<ForestBinding> bindings = new ArrayList<>(Math.min(serialized.size(), MAX_FOREST_BINDINGS));
        for (JsonElement element : serialized) {
            if (bindings.size() >= MAX_FOREST_BINDINGS) {
                break;
            }
            try {
                if (element.isJsonObject()) {
                    JsonObject object = element.getAsJsonObject();
                    ForestBinding binding = new ForestBinding(
                            enumValue(object, "type", BindingType.class, null),
                            object.has("name") ? object.get("name").getAsString() : "",
                            intValue(object, "value", -1), intValue(object, "modifiers", -1));
                    if (!bindings.contains(binding)) {
                        bindings.add(binding);
                    }
                }
            } catch (RuntimeException exception) {
                Constants.LOG.warn("Skipping malformed RecipeForest binding", exception);
            }
        }
        return serialized.size() == 0 || !bindings.isEmpty() ? List.copyOf(bindings) : defaultForestBindings();
    }

    private static boolean validLegacyKeyCode(JsonObject settings) {
        try {
            return settings.has("forestKeyCode") && settings.get("forestKeyCode").isJsonPrimitive()
                    && settings.get("forestKeyCode").getAsInt() >= 0;
        } catch (RuntimeException exception) {
            return false;
        }
    }

    private static List<ForestBinding> defaultForestBindings() {
        return List.of(new ForestBinding(BindingType.KEYSYM, "key.keyboard.f", DEFAULT_FOREST_KEY_CODE, 0));
    }

    private static List<ForestBinding> migratedBindings(int keyCode) {
        if (keyCode < 0) {
            return defaultForestBindings();
        }
        String name = keyCode == DEFAULT_FOREST_KEY_CODE ? "key.keyboard.f" : "key.keyboard." + keyCode;
        return List.of(new ForestBinding(BindingType.KEYSYM, name, keyCode, 0),
                new ForestBinding(BindingType.KEYSYM, name, keyCode, SHIFT_MODIFIER));
    }

    private static int intValue(JsonObject object, String key, int fallback) {
        try {
            return object.has(key) ? object.get(key).getAsInt() : fallback;
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private static boolean booleanValue(JsonObject object, String key, boolean fallback) {
        try {
            JsonElement element = object.get(key);
            if (element == null || !element.isJsonPrimitive()) {
                return fallback;
            }
            String value = element.getAsString();
            if ("true".equalsIgnoreCase(value)) {
                return true;
            }
            if ("false".equalsIgnoreCase(value)) {
                return false;
            }
            return fallback;
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private static <T extends Enum<T>> T enumValue(JsonObject object, String key, Class<T> type, T fallback) {
        try {
            return object.has(key) ? Enum.valueOf(type, object.get(key).getAsString()) : fallback;
        } catch (RuntimeException exception) {
            return fallback;
        }
    }

    private static int clamp(int value, int minimum, int maximum) {
        return Math.max(minimum, Math.min(maximum, value));
    }

    private static void renderPreview(GuiGraphics draw, int x, int y, float delta, int flags,
            List<EmiStack> stacks, EmiTexture badge) {
        if ((flags & EmiIngredient.RENDER_ICON) == 0) {
            return;
        }
        if (stacks.isEmpty()) {
            badge.render(draw, x, y, delta);
            return;
        }
        stacks.getFirst().render(draw, x, y, delta, flags);
        draw.pose().pushPose();
        draw.pose().translate(x + 8, y + 8, 200);
        draw.pose().scale(0.5f, 0.5f, 1);
        badge.render(draw, 0, 0, delta);
        draw.pose().popPose();
    }

    /** EMI ingredient card that restores a saved search query. */
    public static final class SearchBookmark implements EmiIngredient {
        private static final EmiStack ICON = EmiStack.of(Items.COMPASS);
        private String id = UUID.randomUUID().toString();
        private final String query;

        private SearchBookmark(String query) {
            this.query = query;
        }

        /** @return saved search text */
        public String query() {
            return query;
        }

        /** Replaces EMI's current search text with this bookmark. */
        public void apply() {
            EmiScreenManager.search.setValue(query);
        }

        @Override
        public List<EmiStack> getEmiStacks() {
            return ICON.getEmiStacks();
        }

        @Override
        public EmiIngredient copy() {
            return this;
        }

        @Override
        public long getAmount() {
            return 1;
        }

        @Override
        public EmiIngredient setAmount(long amount) {
            return this;
        }

        @Override
        public float getChance() {
            return 1;
        }

        @Override
        public EmiIngredient setChance(float chance) {
            return this;
        }

        @Override
        public void render(GuiGraphics draw, int x, int y, float delta, int flags) {
            renderPreview(draw, x, y, delta, flags, BookmarkPreview.search(query),
                    RecipeForestTextures.SAVED_SEARCH_ICON);
        }

        @Override
        public List<ClientTooltipComponent> getTooltip() {
            List<ClientTooltipComponent> tooltip = new ArrayList<>(
                    EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.search", query));
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.search.description"));
            List<EmiStack> preview = BookmarkPreview.searchTooltip(query);
            if (!preview.isEmpty()) {
                tooltip.add(new TagTooltipComponent(preview));
            }
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.search.apply"));
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.delete"));
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.reorder"));
            return tooltip;
        }
    }

    /** EMI ingredient card containing a reload-safe serialized forest snapshot. */
    public static final class TreeBookmark implements EmiIngredient {
        private static final EmiStack ICON = EmiStack.of(Items.OAK_SAPLING);
        private String id = UUID.randomUUID().toString();
        private String name;
        private final int selectedIndex;
        private final boolean craftingMode;
        private final List<RootSnapshot> roots;
        private final JsonObject recoveryData;

        private TreeBookmark(String name, int selectedIndex, boolean craftingMode, List<RootSnapshot> roots,
                JsonObject recoveryData) {
            this.name = name;
            this.selectedIndex = selectedIndex;
            this.craftingMode = craftingMode;
            this.roots = List.copyOf(roots);
            this.recoveryData = recoveryData;
        }

        /** @return current bookmark name */
        public String name() {
            return name;
        }

        /**
         * Restores every still-valid root from current EMI recipe objects.
         *
         * @return whether at least one root was restored
         */
        public boolean apply() {
            List<MaterialTree> prepared = new ArrayList<>();
            int preparedSelection = selectedIndex;
            try {
                for (int i = 0; i < roots.size(); i++) {
                    RootSnapshot snapshot = roots.get(i);
                    try {
                        MaterialTree tree = snapshot.restore();
                        if (tree == null) {
                            continue;
                        }
                        if (i == selectedIndex) {
                            preparedSelection = prepared.size();
                        }
                        prepared.add(tree);
                    } catch (RuntimeException exception) {
                        Constants.LOG.warn("Skipping invalid root '{}' in RecipeForest bookmark '{}'",
                            snapshot.recipeId(), name, exception);
                    }
                }
            } catch (RuntimeException exception) {
                Constants.LOG.warn("Could not prepare RecipeForest bookmark '{}'", name, exception);
                return false;
            }
            if (prepared.isEmpty()) {
                return false;
            }

            // No live state is touched until every recoverable root has been fully prepared.
            return ForestManager.replaceTrees(prepared, preparedSelection, craftingMode);
        }

        private static TreeBookmark capture(String name) {
            List<RootSnapshot> roots = new ArrayList<>();
            List<MaterialTree> trees = ForestManager.getTrees();
            int selected = ForestManager.getSelectedIndex();
            int capturedSelection = selected;
            for (int i = 0; i < trees.size(); i++) {
                RootSnapshot snapshot = RootSnapshot.capture(trees.get(i));
                if (snapshot != null) {
                    if (i == selected) {
                        capturedSelection = roots.size();
                    }
                    roots.add(snapshot);
                }
            }
            return new TreeBookmark(name, capturedSelection, ForestManager.isCraftingMode(), roots, null);
        }

        private static TreeBookmark fromJson(JsonObject object, boolean recoverMalformedRoots) {
            String name = object.has("name") ? normalizeName(object.get("name").getAsString()) : "Recipe Forest";
            List<RootSnapshot> roots = new ArrayList<>();
            JsonArray savedRoots = array(object, "roots");
            int selected = intValue(object, "selected", 0);
            int loadedSelection = selected;
            for (int i = 0; i < savedRoots.size(); i++) {
                JsonElement element = savedRoots.get(i);
                if (!element.isJsonObject()) {
                    continue;
                }
                try {
                    RootSnapshot snapshot = RootSnapshot.fromJson(element.getAsJsonObject());
                    if (snapshot != null) {
                        if (i == selected) {
                            loadedSelection = roots.size();
                        }
                        roots.add(snapshot);
                    }
                } catch (RuntimeException exception) {
                    if (!recoverMalformedRoots) {
                        throw exception;
                    }
                    Constants.LOG.warn("Could not read root {} of RecipeForest bookmark '{}'", i, name, exception);
                }
            }
            boolean malformedRoots = roots.size() != savedRoots.size()
                || (object.has("roots") && !object.get("roots").isJsonArray());
            JsonObject recoveryData = recoverMalformedRoots && malformedRoots ? object.deepCopy() : null;
            return new TreeBookmark(name, loadedSelection,
                object.has("crafting") && object.get("crafting").getAsBoolean(), roots, recoveryData);
        }

        private JsonObject toJson() {
            // Keep the original root order and selection so damaged entries remain repairable.
            if (recoveryData != null) {
                JsonObject object = recoveryData.deepCopy();
                object.addProperty("name", name);
                return object;
            }
            JsonObject object = new JsonObject();
            object.addProperty("name", name);
            object.addProperty("selected", selectedIndex);
            object.addProperty("crafting", craftingMode);
            JsonArray rootsJson = new JsonArray();
            for (RootSnapshot root : roots) {
                rootsJson.add(root.toJson());
            }
            object.add("roots", rootsJson);
            return object;
        }

        @Override
        public List<EmiStack> getEmiStacks() {
            return ICON.getEmiStacks();
        }

        @Override
        public EmiIngredient copy() {
            return this;
        }

        @Override
        public long getAmount() {
            return 1;
        }

        @Override
        public EmiIngredient setAmount(long amount) {
            return this;
        }

        @Override
        public float getChance() {
            return 1;
        }

        @Override
        public EmiIngredient setChance(float chance) {
            return this;
        }

        @Override
        public void render(GuiGraphics draw, int x, int y, float delta, int flags) {
            renderPreview(draw, x, y, delta, flags, BookmarkPreview.forest(roots),
                    RecipeForestTextures.SAVED_FOREST_ICON);
        }

        @Override
        public List<ClientTooltipComponent> getTooltip() {
            List<ClientTooltipComponent> tooltip = new ArrayList<>(
                    EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.tree", name, roots.size()));
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.tree.description"));
            List<EmiStack> preview = BookmarkPreview.forest(roots);
            if (!preview.isEmpty()) {
                tooltip.add(new TagTooltipComponent(preview));
            }
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.tree.apply"));
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.delete"));
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.rename"));
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.bookmark.reorder"));
            return tooltip;
        }
    }
}
