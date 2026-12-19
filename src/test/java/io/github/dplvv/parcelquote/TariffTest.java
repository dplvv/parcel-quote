package io.github.dplvv.parcelquote;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

class TariffTest {
    @ParameterizedTest
    @CsvSource({
        "1,     180,  260",
        "499,   180,  260",
        "500,   180,  260",
        "501,   220,  325",
        "999,   220,  325",
        "1000,  220,  325",
        "1001,  260,  390",
        "1250,  260,  390",
        "29500, 2500, 4030",
        "29501, 2540, 4095",
        "30000, 2540, 4095"
    })
    void priceChangesOnlyWhenANewStepBegins(int grams, int local, int regional) {
        assertEquals(local, Tariff.LOCAL.priceRubles(grams));
        assertEquals(regional, Tariff.REGIONAL.priceRubles(grams));
    }

    @ParameterizedTest
    @ValueSource(ints = {Integer.MIN_VALUE, -1, 0, 30001, Integer.MAX_VALUE})
    void rejectsWeightsOutsideTheTariff(int grams) {
        for (Tariff tariff : Tariff.values()) {
            assertThrows(IllegalArgumentException.class, () -> tariff.priceRubles(grams));
        }
    }
}
