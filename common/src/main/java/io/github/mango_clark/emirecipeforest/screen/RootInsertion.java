package io.github.mango_clark.emirecipeforest.screen;

/** Selects the insertion boundary under a root sidebar slot. */
public final class RootInsertion {
    private RootInsertion() {}

    /** Returns the bounded insertion index for a slot and pointer position. */
    public static int edge(int slot, int left, int mouseX, int fallback, int count) {
        int edge = slot < 0 ? fallback : slot + (mouseX - left >= 9 ? 1 : 0);
        return Math.max(0, Math.min(edge, count));
    }
}
