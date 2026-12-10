# EMI RecipeForest

EMI addon for managing multiple recipe roots and viewing their combined material costs.

## EMI sidebars

- Press `Ctrl+Enter` in the EMI search field or save a named snapshot from the Forest screen. Both appear in EMI Favorites alongside items and recipes. Click to restore, Shift-right-click a forest to rename it, or use your EMI favorite binding to remove a bookmark.
- Add **Current Recipe Forest roots** to a sidebar's **Pages** or **Subpanels** in EMI Config. Click a root to open it, drag to reorder it, or right-click to remove it from the current Forest.
- Existing bookmarks migrate into `emi.json`. RecipeForest keeps the legacy entries in `config/emi_recipeforest.json` as a backup. EMI can discard RecipeForest entries if it saves favorites while the addon is absent.
- If `config/emi_recipeforest.json` is damaged or uses an unsupported schema, RecipeForest leaves it untouched. Close the game and copy the file to a safe backup before editing. For damaged JSON, repair only invalid entries and keep the valid settings and legacy bookmarks. For an unsupported schema, use a RecipeForest version that supports it; do not change its schema number. Alternatively, move the original aside and restart to create fresh settings; retain the backup for later recovery. Modern favorites in `emi.json` are separate.
- If a settings write fails, check the game log and fix the filesystem problem. Changes stay in memory and are retried on the next settings change or EMI reload; they are not guaranteed to survive closing the game. When an unreadable file is protected, back it up and restart instead.
- On file systems without atomic moves, EMI saves replace `emi.json` with a completed temporary copy using the file system’s normal move operation. After an interruption during that replacement, recover favorites and history from an `emi.json` backup.

## Compatibility

| Minecraft | Loaders | EMI |
| --- | --- | --- |
| 1.21.1 (`1.21` branch) | Fabric, NeoForge | 1.1.24 |
| 1.20.1 (`1.20` branch) | Fabric, Forge | 1.1.24 |

Build with the JDK for the selected branch using `./gradlew build`.

Inspired by [EMI PR #1100](https://github.com/emilyploszaj/emi/pull/1100).
