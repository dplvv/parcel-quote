package io.github.dplvv.parcelquote;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.util.Locale;

public final class ParcelQuote {
    private ParcelQuote() {}

    public static void main(String[] args) throws IOException {
        if (args.length == 1 && args[0].equals("serve")) {
            QuoteServer server = new QuoteServer(new InetSocketAddress(8080));
            Runtime.getRuntime().addShutdownHook(new Thread(server::close));
            System.out.println("Parcel Quote listening on port " + server.port());
            return;
        }
        if (args.length == 1 && args[0].equals("--help")) {
            System.out.println("Usage: java -jar parcel-quote.jar <local|regional> <grams>");
            System.out.println("Use 1 to " + Tariff.MAX_GRAMS + " whole grams. Prices are in rubles.");
            System.out.println("Without arguments, the example is regional 1250.");
            System.out.println("Run java -jar parcel-quote.jar serve for the HTTP API on port 8080.");
            return;
        }
        try {
            if (args.length == 0) {
                args = new String[] {"regional", "1250"};
            }
            if (args.length != 2) {
                throw new IllegalArgumentException("Expected <zone> <grams>. Try --help.");
            }
            System.out.println(quoteJson(args[0], args[1]));
        } catch (IllegalArgumentException ex) {
            System.err.println(ex.getMessage());
            System.exit(2);
        }
    }

    static String quoteJson(String zone, String weight) {
        Tariff tariff = Tariff.forZone(zone);
        int grams = parseGrams(weight);
        return String.format(Locale.ROOT, "{\"zone\":\"%s\",\"grams\":%d,\"rubles\":%d}",
                tariff.name().toLowerCase(Locale.ROOT), grams, tariff.priceRubles(grams));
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
