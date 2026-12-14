package io.github.mango_clark.emirecipeforest.screen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import dev.emi.emi.api.stack.EmiIngredient;
import dev.emi.emi.api.stack.EmiStack;
import dev.emi.emi.bom.MaterialTree;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.runtime.EmiFavorite;
import dev.emi.emi.screen.tooltip.EmiTooltip;
import io.github.mango_clark.emirecipeforest.forest.ForestManager;
import io.github.mango_clark.emirecipeforest.input.ForestBind;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.network.chat.Component;

/** Supplies live roots to EMI's sidebar. */
public final class ForestSidebar {
    private static final Map<MaterialTree, RootCard> rootCards = new IdentityHashMap<>();
    private static List<RootCard> cachedCards = List.of();

    private ForestSidebar() {
    }

    public static SidebarType type() {
        return SidebarType.fromName("recipeforest-roots");
    }

    public static List<? extends EmiIngredient> rootCards() {
        List<MaterialTree> trees = ForestManager.getTrees();
        if (trees.size() == cachedCards.size()) {
            boolean unchanged = true;
            for (int i = 0; i < trees.size(); i++) {
                MaterialTree tree = trees.get(i);
                RootCard card = cachedCards.get(i);
                if (card.tree != tree || card.getRecipe() != tree.goal.recipe
                        || !card.getStack().equals(tree.goal.ingredient)) {
                    unchanged = false;
                    break;
                }
            }
            if (unchanged) {
                return cachedCards;
            }
        }
        Set<MaterialTree> liveTrees = Collections.newSetFromMap(new IdentityHashMap<>(trees.size()));
        liveTrees.addAll(trees);
        rootCards.keySet().removeIf(tree -> !liveTrees.contains(tree));
        List<RootCard> cards = new ArrayList<>(trees.size());
        for (MaterialTree tree : trees) {
            RootCard card = rootCards.get(tree);
            if (card == null || card.getRecipe() != tree.goal.recipe || !card.getStack().equals(tree.goal.ingredient)) {
                card = new RootCard(tree);
                rootCards.put(tree, card);
            }
            cards.add(card);
        }
        cachedCards = List.copyOf(cards);
        return cachedCards;
    }

    /** A native recipe favorite retaining the identity of a live forest root. */
    public static final class RootCard extends EmiFavorite {
        private final MaterialTree tree;

        private RootCard(MaterialTree tree) {
            super(cardStack(tree), tree.goal.recipe);
            this.tree = tree;
        }

        private static EmiIngredient cardStack(MaterialTree tree) {
            for (EmiStack output : tree.goal.recipe.getOutputs()) {
                if (output.equals(tree.goal.ingredient)) {
                    return output;
                }
            }
            return tree.goal.ingredient;
        }

        /** @return current canonical index, or -1 after this root was removed */
        public int index() {
            List<MaterialTree> trees = ForestManager.getTrees();
            for (int i = 0; i < trees.size(); i++) {
                if (trees.get(i) == tree) {
                    return i;
                }
            }
            return -1;
        }

        @Override
        public EmiIngredient copy() {
            return new EmiFavorite(getStack().copy(), getRecipe());
        }

        @Override
        public List<ClientTooltipComponent> getTooltip() {
            List<ClientTooltipComponent> tooltip = new ArrayList<>(super.getTooltip());
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.root.select"));
            ForestBind bind = ForestBind.INSTANCE;
            Component remove = bind.isBound()
                    ? Component.translatable("tooltip.emi_recipeforest.root.remove_bound", bind.getBindText())
                    : Component.translatable("tooltip.emi_recipeforest.root.remove");
            tooltip.add(ClientTooltipComponent.create(remove.getVisualOrderText()));
            tooltip.addAll(EmiTooltip.splitTranslate("tooltip.emi_recipeforest.root.reorder"));
            return tooltip;
        }
    }
}
