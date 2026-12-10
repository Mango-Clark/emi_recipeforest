package io.github.mango_clark.emirecipeforest.screen;

/** Extents along one axis in the forest's unscaled, centered render coordinates. */
public final class ForestViewport {
    private double left;
    private double right;

    /** Creates extents containing the forest origin. */
    public ForestViewport() {
    }

    /** Returns whether transformed forest bounds intersect the screen, including its edges. */
    public static boolean visible(double left, double top, double right, double bottom,
            double centerX, double centerY, double offsetX, double offsetY, double scale,
            double screenWidth, double screenHeight) {
        return centerX + (right + offsetX) * scale >= 0
                && centerX + (left + offsetX) * scale <= screenWidth
                && centerY + (bottom + offsetY) * scale >= 0
                && centerY + (top + offsetY) * scale <= screenHeight;
    }

    /**
     * Includes an element's actual render range, after layout offsets.
     * @param elementLeft lower coordinate in forest space
     * @param elementRight upper coordinate in forest space
     */
    public void include(double elementLeft, double elementRight) {
        left = Math.min(left, elementLeft);
        right = Math.max(right, elementRight);
    }

    /** Allows each content edge to reach the corresponding edge of the viewport. */
    public double clampToViewport(double offset, double start, double end) {
        double margin = Math.min(8, (end - start) / 2);
        double minimum = Math.min(0, end - margin - right);
        double maximum = Math.max(0, start + margin - left);
        return Math.max(minimum, Math.min(offset, maximum));
    }

    /**
     * Allows panning to either content edge while retaining EMI's 100-unit inset.
     * Shrinks the inset for narrow viewports so the limits cannot invert.
     * @param offset requested horizontal translation in forest coordinates
     * @param viewportLeft visible left edge before translation
     * @param viewportRight visible right edge before translation
     * @return bounded translation
     */
    public double clampOffset(double offset, double viewportLeft, double viewportRight) {
        double inset = Math.min(100, Math.max(0, viewportRight - viewportLeft) / 2);
        double minimum = Math.min(0, viewportLeft + inset - right);
        double maximum = Math.max(0, viewportRight - inset - left);
        return Math.max(minimum, Math.min(offset, maximum));
    }
}
