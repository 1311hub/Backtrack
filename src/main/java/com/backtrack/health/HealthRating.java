package com.backtrack.health;

import java.awt.Color;

/**
 * Safety rating band derived from the Commit Health Meter score (0-100).
 */
public enum HealthRating {
    SAFE("Safe", new Color(34, 139, 34)),
    NEEDS_ATTENTION("Needs Attention", new Color(217, 119, 6)),
    RISKY("Risky", new Color(200, 35, 51));

    private final String label;
    private final Color displayColor;

    HealthRating(String label, Color displayColor) {
        this.label = label;
        this.displayColor = displayColor;
    }

    public String getLabel() {
        return label;
    }

    public Color getDisplayColor() {
        return displayColor;
    }

    public static HealthRating fromScore(int score) {
        if (score >= 80) {
            return SAFE;
        }
        if (score >= 50) {
            return NEEDS_ATTENTION;
        }
        return RISKY;
    }
}
