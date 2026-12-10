package io.github.mango_clark.emirecipeforest.test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.github.mango_clark.emirecipeforest.screen.ForestViewport;

class ForestViewportTest {
    @Test
    void visibleBoundsRespectPanZoomAndScreenEdges() {
        assertTrue(ForestViewport.visible(-10, -10, 10, 10, 100, 100, 0, 0, 1, 200, 200));
        assertFalse(ForestViewport.visible(-10, -10, 10, 10, 100, 100, 200, 0, 1, 200, 200));
        assertTrue(ForestViewport.visible(-10, -10, 10, 10, 100, 100, -210, 0, 0.5, 200, 200));
        assertFalse(ForestViewport.visible(-10, -10, 10, 10, 100, 100, -211, 0, 0.5, 200, 200));
        assertFalse(ForestViewport.visible(-10, -10, 10, 10, 100, 100, 0, 300, 1, 200, 200));
    }

    @Test
    void nodePixelWidthIsUsedOnce() {
        ForestViewport bounds = new ForestViewport();
        bounds.include(-21, 21);
        assertEquals(-121, bounds.clampOffset(-10_000, -200, 200));
        assertEquals(121, bounds.clampOffset(10_000, -200, 200));
        assertEquals(0, bounds.clampOffset(0, -200, 200));
    }

    @Test
    void widerCostAndRemainderRowsExtendBothLimits() {
        ForestViewport bounds = new ForestViewport();
        bounds.include(-21, 21); // centered node
        bounds.include(-500, 400); // laid out total costs
        bounds.include(-300, 750); // laid out remainders, including amount labels
        assertEquals(-850, bounds.clampOffset(-10_000, -200, 200));
        assertEquals(600, bounds.clampOffset(10_000, -200, 200));
        // Both extreme edges can be brought into the visible viewport.
        assertEquals(-100, 750 + bounds.clampOffset(-10_000, -200, 200));
        assertEquals(100, -500 + bounds.clampOffset(10_000, -200, 200));
    }

    @Test
    void asymmetricCoordinatesAndZoomUseTheSameCoordinateSystem() {
        ForestViewport bounds = new ForestViewport();
        bounds.include(-120, 480);
        double center = 150;
        double panelLeft = 301;
        double scale = 0.5;
        assertEquals(-680, bounds.clampOffset(-10_000, -center / scale, (panelLeft - center) / scale));
        assertEquals(322, bounds.clampOffset(10_000, -center / scale, (panelLeft - center) / scale));
    }

    @Test
    void narrowAndZeroWidthViewportsNeverInvertTheLimits() {
        ForestViewport bounds = new ForestViewport();
        bounds.include(-16, 48);
        assertEquals(-48, bounds.clampOffset(-10_000, -20, 20));
        assertEquals(16, bounds.clampOffset(10_000, -20, 20));
        assertEquals(0, bounds.clampOffset(0, -20, 20));
        assertTrue(bounds.clampOffset(-10_000, 0, 0) <= bounds.clampOffset(10_000, 0, 0));
    }

    @Test
    void emptyForestAndRebuiltLayoutDoNotRetainOldExtents() {
        ForestViewport oldLayout = new ForestViewport();
        oldLayout.include(-2000, 2000);
        ForestViewport newLayout = new ForestViewport();
        assertEquals(-100, newLayout.clampOffset(-10_000, -200, 200));
        assertEquals(100, newLayout.clampOffset(10_000, -200, 200));
        assertEquals(0, newLayout.clampOffset(0, -20, 20));
    }

    @Test
    void verticalPanKeepsLastCostAndRemainderRowsReachable() {
        for (double scale : new double[] {0.5, 1, 2}) {
            double edge = 90 / scale;
            ForestViewport deepForest = new ForestViewport();
            deepForest.include(-12, 540);
            double costOffset = deepForest.clampOffset(-1000, -edge, edge, 20);
            assertEquals(20 - edge, 540 + costOffset);
            deepForest.include(544, 580);
            double remainderOffset = deepForest.clampOffset(-1000, -edge, edge, 20);
            assertEquals(costOffset - 40, remainderOffset);
            assertTrue(ForestViewport.visible(-8, 560, 8, 580, 90, 90, 0, remainderOffset, scale, 180, 180));
            assertEquals(edge - 8, deepForest.clampOffset(1000, -edge, edge, 20));
        }
        ForestViewport foldedForest = new ForestViewport();
        foldedForest.include(-12, 60);
        assertEquals(-60, foldedForest.clampOffset(-60, -90, 90, 20));
        assertEquals(-130, foldedForest.clampOffset(-1000, -90, 90, 20));
        assertEquals(-85, foldedForest.clampOffset(-1000, -45, 45, 20));
    }
}
