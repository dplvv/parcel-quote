package io.github.dplvv.parcelquote;

import java.util.Locale;

public final class ParcelQuote {
    private ParcelQuote() {}

    public static void main(String[] args) {
        if (args.length == 1 && args[0].equals("--help")) {
            System.out.println("Usage: java -jar parcel-quote.jar <local|regional> <grams>");
            System.out.println("Use 1 to " + Tariff.MAX_GRAMS + " whole grams. Prices are in rubles.");
            System.out.println("Without arguments, the example is regional 1250.");
            return;
        }
        try {
            if (args.length == 0) {
                args = new String[] {"regional", "1250"};
            }
            if (args.length != 2) {
                throw new IllegalArgumentException("Expected <zone> <grams>. Try --help.");
            }
            Tariff tariff = Tariff.forZone(args[0]);
            int grams = parseGrams(args[1]);
            System.out.printf(Locale.ROOT, "{\"zone\":\"%s\",\"grams\":%d,\"rubles\":%d}%n",
                    args[0], grams, tariff.priceRubles(grams));
        } catch (IllegalArgumentException ex) {
            System.err.println(ex.getMessage());
            System.exit(2);
        }
    }

    private static int parseGrams(String value) {
        if (!value.matches("[0-9]+")) {
            throw new IllegalArgumentException(Tariff.INVALID_WEIGHT);
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException overflow) {
            throw new IllegalArgumentException(Tariff.INVALID_WEIGHT, overflow);
        }
    }
}
