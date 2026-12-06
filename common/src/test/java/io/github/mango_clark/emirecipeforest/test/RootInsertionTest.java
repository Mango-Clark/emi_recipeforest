package io.github.mango_clark.emirecipeforest.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;
import io.github.mango_clark.emirecipeforest.screen.RootInsertion;

class RootInsertionTest {
    @Test
    void usesBothHalvesOfTheLastSlotInAFullPage() {
        assertEquals(3, RootInsertion.edge(3, 100, 108, 3, 4));
        assertEquals(4, RootInsertion.edge(3, 100, 109, 3, 4));
    }

    @Test
    void clampsEmptySlotsAndKeepsFallbackForExcludedCells() {
        assertEquals(2, RootInsertion.edge(3, 100, 109, 3, 2));
        assertEquals(1, RootInsertion.edge(-1, 0, 0, 1, 2));
    }
}
