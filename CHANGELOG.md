# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog 2.0.0](https://keepachangelog.com/en/2.0.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [0.2.0] - 2026-12-16

### Changed

- Require Fabric Loader 0.14.25 or newer for the bundled MixinExtras library.

- Release notes include changes from both supported Minecraft versions.

- GitHub releases use one version tag, with separate source tags and stable pointers for each Minecraft version.

- Normalize archive entry order and timestamps for repeatable builds.

- Require EMI 1.1.24 for Minecraft 1.20.1.

### Security

- Update the Gradle Wrapper to 8.14.9 for plugin accessor and repository filter security fixes.

- Verify the exact tool and library JARs NeoForm uses to prepare Minecraft 1.20.1 and Forge.

- Verify the exact MCP mapping archive used to build for Forge.

- Update NeoForm’s DiffPatch build tool to replace its bundled Commons Compress 1.18.

- Use a patched checkout action with Undici 6.29.2 in release and Snapshot workflows.

- Use local artifact actions with updated HTTP, XML, and archive pattern dependencies in release and Snapshot workflows.

- Use the local Java setup action with updated HTTP, XML, and cache pattern dependencies in release and Snapshot workflows.

- Update build-time Guava to address an unsafe deserialization advisory.

- Update the Java setup action to pick up security fixes in its dependencies.

### Added

- Publish verified release builds for both Minecraft versions to Modrinth and CurseForge.

- Download manually published test builds for Minecraft 1.21.1 and 1.20.1 from GitHub Releases.

### Fixed

- Show recipe tree icons when panning to areas outside the initial view.

- Root sidebar tooltips show the assigned Recipe Forest shortcut when one is set.

- Verify the published JUnit BOM metadata variants used by both build classpaths.

- Keep separate recipe inputs when the same ingredient has different consumption chances.

- Refresh crafting progress and recipe suggestions when the inventory changes with the forest open.

- Keep EMI configuration and recipe buttons compatible with other addons that customize the same screens.

- Show every material still needed when inventory replaces a recipe that would have supplied byproducts.

- Keep bookmark previews consistent while favorites and history change, and retry failed searches.

- Use the same crafting favorites calculation and completion state for single-root and multi-root forests.

- Allow panning to all cost and remainder rows in deep forests.

- Show up to 16 configured root grid columns when the window is wide enough.

- Keep mouse back bindings from activating the central batch and crafting mode controls.

- Save EMI favorites and history on file systems that do not support atomic replacement.

- Keep saved forest goals when a recipe changes the order of its outputs.

- Save all RecipeForest settings together when restoring defaults.

- Keep saved forests with damaged roots and restore the roots that can still be read.

- Recognize the bundled resource pack as compatible with Minecraft 1.20.1.

- Opening the forest screen works with EMI 1.1.13 on Minecraft 1.20.1.

- Reusing a catalyst across forest roots no longer duplicates its returned quantity.

- Recognize Forge EMI method names during early compatibility checks.

- Deleted bookmarks remain deleted when EMI stores migration data using a non-UTF-8 default character set.

- Batch tooltips explain scroll direction, rounding, and modifier combinations.

- A reload finishing during a pending refresh remains queued for the next client tick.

- Crafting favorites reuse their calculated forest costs while preserving overflow recovery.

- Saved search previews scan the full source across frames in order; cards show the first result and tooltips show up to 63.

- Saved fold states follow their ingredients when recipe inputs change order.

- Forest nodes and material amounts outside the screen are skipped while their connections remain visible.

- Configuration files containing malformed saved bookmarks are preserved when settings change.

- Configuration files with malformed settings are preserved when settings change.

- Reloaded sidebars refresh after the EMI worker finishes, even if its completion callback runs early.

- Root sidebar cards are reused between forest changes.

- Partly consumed chance remainders no longer supply the same materials to later roots twice.
- Chance-based demand can use both chance and guaranteed remainders of the same material.
- Resolving a recipe preserves fold states on other branches of the forest.
- Failed settings writes retain the in-memory changes for retry and report the failure in game.
- Unsupported or unreadable RecipeForest configuration files are preserved when settings change.
- Saved search previews run in the background with limits on scanned entries and displayed results.
- Crafting favorites refresh when forest costs or crafting mode change without an inventory change.
- Roots can be dropped after the last card even when their sidebar is full.
- Recipe reloads restore large forests without repeatedly validating every earlier root.
- EMI favorites and other persistent data keep their previous contents if saving fails before an atomic replacement.
- Saved search previews use the sidebar EMI will search when the bookmark is restored and refresh as crafting favorites change.
- Sidebar bookmark and root controls work with the oldest supported EMI versions.
- The EMI favorite binding removes saved searches and forests even when it shares an input with recipe lookup or bookmark actions. Bookmarks only reorder inside Favorites.
- Deleted bookmarks stay deleted after a restart or reload when EMI saved the migration but RecipeForest could not record completion.
- Retrying a favorites migration after restart preserves the IDs of saved forests with folded nodes.
- Opening an EMI recipe screen on Fabric no longer fails while applying the recipe button texture mixin.
- Validate EMI's favorite comparison method so loading favorites in a world no longer aborts Mixin application.
- Matching output and consumption probabilities cancel exactly, preserving partial crafting progress and valid batch counts at the long limit.
- Forest node labels and quantity icons use the same exact probability calculations as material costs, avoiding display failures for valid large batches.
- Forest batch changes and bookmark restoration reject quantities outside the calculation range while preserving the previous forest. Material costs, chance quantities, and recipe rounding retain precision for large counts.
- Crafting favorites preserve prior progress when inventory-dependent quantities overflow, and reject overflowing aggregate input products when checking bulk crafting availability.
- Ctrl+R selects a supported recipe in one pass instead of retrying random recipes up to 100,000 times.
- Forest horizontal panning includes the actual node, material-cost, leftover, and quantity-label extents at the current zoom.
- Fabric metadata links to RecipeForest's source repository instead of Fabric's example project and homepage.
- Fabric release builds use the runtime names of Minecraft classes and methods when checking EMI compatibility and applying mixins.
- Restoring a Saved Forest keeps the selected root when earlier recipes are missing.
- Changing a Forest recipe preserves the previous selections when the new material totals would overflow.
- Reloading recipes preserves saved searches and settings changed while EMI is reloading.
- The Gradle wrapper can be run directly on Linux.
- Refreshing the Roots sidebar scales linearly with the number of forest roots.
- Saved forests and recipe reloads preserve roots that target a secondary recipe output.
- Roots sidebar cards show the current goal and recipe after a recipe resolution changes.

### Changed

- Build with Gradle 8.14.8 to include upstream security fixes.
- Build downloads use a pinned Fabric Loom release and Gradle distribution checksum with dependency verification across workspaces.
- Saved searches and forests show a representative item, a type icon, and an item preview.
- Saved searches and forests appear alongside EMI favorites and share their ordering and favorite binding.
- Current forest roots can be arranged as an EMI sidebar page or subpanel, with the same open, reorder, and remove controls.
- Detailed Recipe Forest settings now use an indented connector to distinguish their subgroup in EMI Config.
- Saved bookmark tooltips explain restoration behavior and controls in English and Korean, using EMI's native multiline tooltips.
- Forest sidebar interactions respect EMI's hidden and resource-reload states.

## [0.1.0] - 2026-08-23

### Added

- Initial Minecraft 1.20.1 development template for Fabric and Forge.
- EMI 1.1.24+1.20.1 compile and development-runtime dependencies.
- Recipe Forest support for multiple duplicate recipe roots, with paging, selection, and deletion.
- A right-side root browser that defaults to a reorderable list with five dedicated controls, modifier-aware movement, wheel batch adjustment, and layout-specific help, and can switch to a configurable grid.
- Combined material costs, leftovers, and crafting progress across every Forest root.
- Configurable recipe-resolution scopes for the selected root, matching roots, or the whole Forest.
- A configurable item-hover shortcut, bound to F by default, for adding recipes directly to the Forest.
- Scrollbar navigation, minimal-leftover right-click, and modifier help for the Forest root list.
- Alt quantity displays using box, stack, and item icons or localized text, with configurable box grouping and capacity.
- Persistent search and named tree bookmarks integrated into EMI's Favorites sidebar.
- Recipe Forest and mod icons, plus English and Korean localization for the new controls and settings.

### Changed

- Left-clicking Recipe Tree now adds the recipe to the Forest silently; holding Shift restores EMI's original Recipe Tree button and behavior.
- Recipe Forest uses dedicated RF icon sprites with EMI's native button chrome, and the global Recipe Tree button opens the active Forest first.
- Recipe Forest settings now use EMI's native config index, row tooltips, numeric and binding controls, and reset confirmation between Cheats and Developer; resolution scope opens EMI's separate option picker.
- Root layout and quantity display now use EMI-style option pickers, box grouping uses the native boolean control, and detailed settings provide paired grid dimensions and a persistent maximum list viewport length.
- Recipe Screen controls show a green add-to-Forest icon when the recipe already exists in the active Forest, and Alt expands LIST root quantities into box, stack, and item units.
- EMI's View Tree shortcut opens the current Forest, View Stack Tree adds the hovered recipe and opens the updated Forest, and the Forest shortcut adds recipes silently.
- Forest shortcuts now support up to four key, scan-code, or mouse bindings stored only in RecipeForest's versioned settings. Existing single-key settings migrate automatically, conflicts show an RF override indicator without changing EMI's config, and the original EMI shortcut still runs when no recipe can be added.
- Alt quantity columns expand only while Alt is held; quantity and Recipe Forest icons share a unified atlas, and grid batches use compact, cell-fitting digits.
- EMI compatibility is limited to versions 1.1.13 through 1.1.24 for Minecraft 1.20.1 and validated before mixins apply.
- English and Korean descriptions now use structured, color-highlighted tooltips, with Korean terminology aligned to EMI's official localization.

### Fixed

- RecipeForest-overridden EMI bindings now display the RF marker in EMI Config.
- Forest Screen RF and Alt quantity icons now sample the unified 256x256 atlas with the correct sprite coordinates.
- EMI Config now opens and rebuilds without loading RecipeForest widgets from the reserved Mixin package.
- Fabric and Forge clients now pass EMI 1.1.24 startup compatibility checks.
- RecipeForest settings now participate in EMI's native Revert changes action, count once, and refresh with restored values.
- Hovering EMI Help in the Forest screen no longer crashes when RecipeForest appends its guidance.
- List Length now limits only the visible LIST viewport instead of blocking additional roots in either LIST or GRID.
- EMI's View Tree shortcut now redirects from its actual generic-input call site, preventing inventory-open Mixin crashes on Fabric and Forge.
- Shift resolution actions now preserve whether they originated from a Recipe Tree or the aggregate Forest, and the Forest shortcut works over recipes in EMI's Recipe Screen.
- Grid root right-click now matches the list's minimal-leftover behavior instead of deleting the root, and Alt applies it across every root in either layout.
- Amount labels render after item icons so stack counts and remainders are no longer obscured.
- Forest panel contents, root quantities, and tooltips render in stable front-to-back order.
- Selecting a recipe from an aggregate total-cost item now applies the resolution to the configured Forest scope.
- Forest trees now use EMI's handled Recipe Tree screen, preventing Shift-hover crashes outside container screens.
- Shift-click resolution now applies a preferred tree-capable recipe when possible and opens the recipe picker otherwise; the configurable Forest shortcut no longer conflicts with R and resolves hovered outputs reliably.
- Active Forest roots, batches, selection, crafting mode, resolutions, and fold states are restored after EMI recipe reloads when their recipes remain available.

[Unreleased]: https://github.com/Mango-Clark/emi_recipeforest/compare/v0.2.0...HEAD
[0.2.0]: https://github.com/Mango-Clark/emi_recipeforest/compare/v0.1.0...v0.2.0
[0.1.0]: https://github.com/Mango-Clark/emi_recipeforest/releases/tag/v0.1.0
