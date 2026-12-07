package io.github.mango_clark.emirecipeforest.mixin;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.function.Function;

import dev.emi.emi.EmiPort;
import dev.emi.emi.EmiUtil;
import dev.emi.emi.api.EmiApi;
import dev.emi.emi.api.recipe.EmiPlayerInventory;
import dev.emi.emi.api.recipe.EmiRecipe;
import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.api.stack.EmiStackInteraction;
import dev.emi.emi.config.EmiConfig;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.runtime.EmiDrawContext;
import dev.emi.emi.runtime.EmiFavorites;
import dev.emi.emi.screen.EmiScreenBase;
import dev.emi.emi.screen.EmiScreenManager.SidebarPanel;
import dev.emi.emi.screen.EmiScreenManager.ScreenSpace;
import dev.emi.emi.input.EmiBind;
import dev.emi.emi.input.EmiInput;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.screen.widget.SizedButtonWidget;
import io.github.mango_clark.emirecipeforest.bookmark.BookmarkPreview;
import io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks;
import io.github.mango_clark.emirecipeforest.bookmark.ForestBookmarks.TreeBookmark;
import io.github.mango_clark.emirecipeforest.forest.ForestManager;
import io.github.mango_clark.emirecipeforest.input.ForestBind;
import io.github.mango_clark.emirecipeforest.screen.BookmarkNameScreen;
import io.github.mango_clark.emirecipeforest.screen.ForestScreen;
import io.github.mango_clark.emirecipeforest.screen.ForestSidebar;
import io.github.mango_clark.emirecipeforest.screen.ForestSidebar.RootCard;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.events.ContainerEventHandler;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value = EmiScreenManager.class, remap = false)
public abstract class EmiScreenManagerMixin {
    @Unique
    private static final ResourceLocation RECIPE_FOREST$BUTTONS = EmiPort.id("emi_recipeforest",
            "textures/gui/buttons.png");

    @Shadow
    private static EmiPlayerInventory lastPlayerInventory;


    @Inject(method = "<clinit>", at = @At("TAIL"))
    private static void recipeForest$replaceTreeButtonCallback(CallbackInfo ci) {

        EmiScreenManager.tree = new RecipeForestTreeButton(0, 0, button -> {
            if (ForestManager.isEmpty()) {
                EmiApi.viewRecipeTree();
            } else {
                ForestScreen.open();
            }
        });
    }

    @Inject(method = "render", at = @At("HEAD"))
    private static void recipeForest$advancePreview(EmiDrawContext context, int mouseX, int mouseY,
            float delta, CallbackInfo ci) {
        BookmarkPreview.advanceSearchFrame();
    }

    @Inject(method = "repopulatePanels", at = @At("HEAD"))
    private static void recipeForest$invalidatePreview(SidebarType type, CallbackInfo ci) {
        SidebarPanel searchPanel = EmiScreenManager.getSearchPanel();
        if (searchPanel != null && (type == searchPanel.getType() || type == EmiConfig.searchSidebarFocus)) {
            BookmarkPreview.invalidateSearch();
        }
    }

    @Inject(method = "keyPressed", at = @At("HEAD"), cancellable = true)
    private static void recipeForest$addHoveredRecipeToForest(int keyCode, int scanCode, int modifiers,
            CallbackInfoReturnable<Boolean> cir) {
        if (!ForestBind.INSTANCE.matchesKey(keyCode, scanCode) || EmiApi.getHandledScreen() == null
                || recipeForest$hasFocusedTextField()) {
            return;
        }

        if (recipeForest$addHoveredRecipe(EmiScreenManager.lastMouseX, EmiScreenManager.lastMouseY)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private static void recipeForest$addHoveredRecipeToForest(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        if (!ForestBind.INSTANCE.matchesMouse(button) || EmiApi.getHandledScreen() == null
                || recipeForest$hasFocusedTextField()) {
            return;
        }
        if (recipeForest$addHoveredRecipe((int) mouseX, (int) mouseY)) {
            cir.setReturnValue(true);
        }
    }

    @Unique
    private static boolean recipeForest$addHoveredRecipe(int mouseX, int mouseY) {
        if (recipeForest$isInteractionDisabled()) {
            return false;
        }
        EmiStackInteraction hovered = EmiScreenManager.getHoveredStack(
                mouseX, mouseY, true);
        if (hovered == null || hovered.isEmpty() || ForestBookmarks.bookmark(hovered.getStack()) != null) {
            return false;
        }
        if (hovered.getStack() instanceof RootCard root) {
            int index = root.index();
            if (index >= 0) {
                ForestManager.remove(index);
                recipeForest$refreshPanels();
            }
            return true;
        }
        EmiRecipe recipe = recipeForest$resolveRecipe(hovered);
        if (recipe == null || !recipe.supportsRecipeTree()) {
            return false;
        }

        ForestManager.add(recipe);
        recipeForest$refreshPanels();
        return true;
    }

    @Inject(method = "stackInteraction", at = @At("HEAD"), cancellable = true)
    private static void recipeForest$handleViewStackForest(EmiStackInteraction hovered,
            Function<EmiBind, Boolean> input, CallbackInfoReturnable<Boolean> cir) {
        if (ForestBookmarks.bookmark(hovered.getStack()) != null) {
            boolean favorite = input.apply(EmiConfig.favorite);
            if (favorite) {
                EmiFavorites.addFavorite(hovered.getStack(), hovered.getRecipeContext());
                EmiScreenManager.repopulatePanels(SidebarType.FAVORITES);
            }
            cir.setReturnValue(favorite);
            return;
        }
        if (!input.apply(EmiConfig.viewStackTree)) {
            return;
        }
        EmiRecipe recipe = recipeForest$resolveRecipe(hovered);
        if (recipe != null && recipe.supportsRecipeTree()) {
            ForestManager.add(recipe);
            ForestScreen.open();
            cir.setReturnValue(true);
        }
    }

    @Unique
    private static EmiRecipe recipeForest$resolveRecipe(EmiStackInteraction hovered) {
        EmiRecipe recipe = hovered.getRecipeContext();
        if ((recipe == null || !recipe.supportsRecipeTree()) && lastPlayerInventory != null) {
            LinkedHashSet<EmiRecipe> candidates = new LinkedHashSet<>();
            for (EmiStack stack : hovered.getStack().getEmiStacks()) {
                candidates.addAll(EmiApi.getRecipeManager().getRecipesByOutput(stack));
            }
            recipe = EmiUtil.getPreferredRecipe(List.copyOf(candidates), lastPlayerInventory, false);
        }
        return recipe;
    }

    @Redirect(method = "genericInteraction", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/api/EmiApi;viewRecipeTree()V"))
    private static void recipeForest$openForestForViewTreeKey() {
        ForestScreen.open();
    }

    @Redirect(method = "stackInteraction", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/bom/BoM;setGoal(Ldev/emi/emi/api/recipe/EmiRecipe;)V"))
    private static void recipeForest$addViewStackTreeGoal(EmiRecipe recipe) {
        ForestManager.add(recipe);
    }

    @Redirect(method = "stackInteraction", at = @At(value = "INVOKE",
            target = "Ldev/emi/emi/api/EmiApi;viewRecipeTree()V"))
    private static void recipeForest$openViewStackTreeForest() {
        ForestScreen.open();
    }

    @Inject(method = "mouseReleased", at = @At("HEAD"), cancellable = true)
    private static void recipeForest$handleBookmarkCard(double mouseX, double mouseY, int button,
            CallbackInfoReturnable<Boolean> cir) {
        EmiIngredient card = EmiScreenManager.pressedStack;
        EmiIngredient dragged = EmiScreenManager.draggedStack;
        EmiIngredient bookmark = ForestBookmarks.bookmark(card);
        if (bookmark != null) {
            if (recipeForest$isInteractionDisabled()) {
                recipeForest$clearDragState();
                cir.setReturnValue(false);
                return;
            }
            if (!dragged.isEmpty()) {
                ScreenSpace target = EmiScreenManager.getHoveredSpace((int) mouseX, (int) mouseY);
                if (target == null || target.getType() != SidebarType.FAVORITES) {
                    recipeForest$clearDragState();
                    cir.setReturnValue(true);
                }
                return;
            }
            EmiStackInteraction hovered = EmiScreenManager.getHoveredStack((int) mouseX, (int) mouseY, true);
            if (hovered.getStack() != card) {
                recipeForest$clearDragState();
                cir.setReturnValue(true);
                return;
            }
            if (EmiConfig.favorite.matchesMouse(button)) {
                EmiScreenManager.stackInteraction(hovered, bind -> bind.matchesMouse(button));
            } else if (button == 1 && EmiInput.isShiftDown() && bookmark instanceof TreeBookmark tree) {
                BookmarkNameScreen.openForRename(tree);
            } else if (button == 0) {
                boolean applied = ForestBookmarks.apply(bookmark);
                if (bookmark instanceof TreeBookmark) {
                    if (applied) ForestScreen.open();
                    else if (Minecraft.getInstance().player != null) Minecraft.getInstance().player.displayClientMessage(Component.translatable("message.emi_recipeforest.bookmark.invalid"), false);
                }
            } else return;
            recipeForest$clearDragState();
            cir.setReturnValue(true);
            return;
        }
        if (!recipeForest$isOwnedCard(card)) {
            if (recipeForest$isOwnedCard(dragged)) {
                recipeForest$clearDragState();
                cir.setReturnValue(true);
            }
            return;
        }
        if (recipeForest$isInteractionDisabled()) {
            recipeForest$clearDragState();
            cir.setReturnValue(false);
            return;
        }

        try {
            if (!dragged.isEmpty()) {
                int x = (int) mouseX;
                int y = (int) mouseY;
                SidebarPanel panel = EmiScreenManager.getHoveredPanel(x, y);
                ScreenSpace space = recipeForest$hoveredRoots(panel, x, y);
                if (space != null && dragged instanceof RootCard root) {
                    int start = recipeForest$rootPageOffset(panel, space);
                    int edge = start + recipeForest$insertionEdge(space, start, x, y);
                    int from = root.index();
                    if (from >= 0) {
                        int destination = edge > from ? edge - 1 : edge;
                        ForestManager.move(from, Math.max(0, Math.min(destination, ForestManager.size() - 1)));
                    }
                    recipeForest$refreshPanels();
                }
                return;
            }
            if (EmiScreenManager.getHoveredStack((int) mouseX, (int) mouseY, true).getStack() != card) {
                return;
            }
            if (card instanceof RootCard root) {
                int index = root.index();
                if (index >= 0 && button == 1) {
                    ForestManager.remove(index);
                    recipeForest$refreshPanels();
                } else if (index >= 0 && button == 0) {
                    ForestManager.select(index);
                    ForestScreen.open();
                }
                return;
            }
        } finally {
            recipeForest$clearDragState();
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "renderDraggedStack", at = @At("HEAD"))
    private static void recipeForest$drawInsertionEdge(EmiDrawContext context, int mouseX, int mouseY,
            float delta, EmiScreenBase base, CallbackInfo ci) {
        EmiIngredient dragged = EmiScreenManager.draggedStack;
        if (!(dragged instanceof RootCard)) {
            return;
        }
        SidebarPanel panel = EmiScreenManager.getHoveredPanel(mouseX, mouseY);
        ScreenSpace space = recipeForest$hoveredRoots(panel, mouseX, mouseY);
        if (space != null) {
            int start = recipeForest$rootPageOffset(panel, space);
            int edge = recipeForest$insertionEdge(space, start, mouseX, mouseY);
            context.push();
            context.matrices().translate(0, 0, 200);
            context.fill(space.getEdgeX(edge) - 1, space.getEdgeY(edge), 2, 18, 0xFF00FFFF);
            context.pop();
        }
    }

    @Unique
    private static ScreenSpace recipeForest$hoveredRoots(SidebarPanel panel, int x, int y) {
        ScreenSpace space = panel == null ? null : panel.getHoveredSpace(x, y);
        return space != null && space.getType() == ForestSidebar.type() ? space : null;
    }

    @Unique
    private static int recipeForest$rootPageOffset(SidebarPanel panel, ScreenSpace space) {
        return space == panel.space ? panel.page * space.pageSize : 0;
    }

    @Unique
    private static int recipeForest$insertionEdge(ScreenSpace space, int start, int x, int y) {
        int slot = space.getRawOffsetFromMouse(x, y);
        return io.github.mango_clark.emirecipeforest.screen.RootInsertion.edge(slot,
                slot < 0 ? 0 : space.getRawX(slot), x, space.getClosestEdge(x, y),
                Math.max(0, ForestManager.size() - start));
    }

    @Unique
    private static boolean recipeForest$isOwnedCard(EmiIngredient ingredient) {
        return ingredient instanceof RootCard;
    }

    @Unique
    private static boolean recipeForest$isInteractionDisabled() {
        // Older EMI versions return null for an unsupported screen.
        EmiScreenBase base = EmiScreenBase.getCurrent();
        return base == null || base.screen() == null || EmiScreenManager.isDisabled();
    }

    @Unique
    private static void recipeForest$refreshPanels() {
        EmiScreenManager.repopulatePanels(ForestSidebar.type());
    }

    @Unique
    private static boolean recipeForest$hasFocusedTextField() {
        if (EmiScreenManager.search != null && EmiScreenManager.search.canConsumeInput()) {
            return true;
        }
        return Minecraft.getInstance().screen instanceof ContainerEventHandler handler
                && recipeForest$hasFocusedTextField(handler, 10);
    }

    @Unique
    private static boolean recipeForest$hasFocusedTextField(ContainerEventHandler parent, int depthRemaining) {
        if (depthRemaining <= 0) {
            return false;
        }
        for (GuiEventListener child : parent.children()) {
            if (child instanceof EditBox field && field.visible && field.canConsumeInput()) {
                return true;
            }
            if (child instanceof ContainerEventHandler nested
                    && recipeForest$hasFocusedTextField(nested, depthRemaining - 1)) {
                return true;
            }
        }
        return false;
    }

    @Unique
    private static void recipeForest$clearDragState() {
        EmiScreenManager.pressedStack = EmiStack.EMPTY;
        EmiScreenManager.draggedStack = EmiStack.EMPTY;
    }

    @Unique
    private static final class RecipeForestTreeButton extends SizedButtonWidget {
        private RecipeForestTreeButton(int x, int y, net.minecraft.client.gui.components.Button.OnPress action) {
            super(x, y, 20, 20, 184, 0, () -> true, action,
                    List.of(
                            Component.translatable("tooltip.emi_recipeforest.recipe_tree"),
                            Component.translatable("tooltip.emi_recipeforest.recipe_tree.description")));
            texture = RECIPE_FOREST$BUTTONS;
        }
    }
}
