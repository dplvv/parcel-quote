package io.github.dplvv.parcelquote;

enum Tariff {
    LOCAL(180, 40),
    REGIONAL(260, 65);

    static final int MAX_GRAMS = 30_000;
    static final String INVALID_WEIGHT = "Weight must be an integer from 1 to "
            + MAX_GRAMS + " grams (ASCII digits only).";
    private static final int STEP_GRAMS = 500;
    private final int baseRubles;
    private final int extraRubles;

    Tariff(int baseRubles, int extraRubles) {
        this.baseRubles = baseRubles;
        this.extraRubles = extraRubles;
    }

    static Tariff forZone(String zone) {
        return switch (zone) {
            case "local" -> LOCAL;
            case "regional" -> REGIONAL;
            default -> throw new IllegalArgumentException("Zone must be local or regional.");
        };
    }

    int priceRubles(int grams) {
        if (grams < 1 || grams > MAX_GRAMS) {
            throw new IllegalArgumentException(INVALID_WEIGHT);
        }
        // The base price includes grams 1 to 500. A new step starts at 501, 1001, ...
        int extraSteps = (grams - 1) / STEP_GRAMS;
        return baseRubles + extraSteps * extraRubles;
    }
}
