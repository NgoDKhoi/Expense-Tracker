package com.example.expensetracker.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class CurrencyFormatterTest {

    @Test
    public void typedAmount_becomesWholeVnd() {
        assertEquals(52_000, CurrencyFormatter.toVndWithRate(2, 26_000), 0);
        assertEquals(51_480, CurrencyFormatter.toVndWithRate(1.98, 26_000), 0);
        assertEquals(26_013, CurrencyFormatter.toVndWithRate(1, 26_012.6), 0); // rounded to whole đồng
        assertEquals(50_000, CurrencyFormatter.toVndWithRate(50_000, 1), 0); // VND stays as typed
    }

    @Test
    public void plainInput_showsAtMostTwoDecimals() {
        assertEquals("50000", CurrencyFormatter.formatPlain(50_000));
        assertEquals("1.92", CurrencyFormatter.formatPlain(50_000 / 26_000.0));
        assertEquals("2.5", CurrencyFormatter.formatPlain(2.5));
        assertEquals("0", CurrencyFormatter.formatPlain(0));
    }

    @Test
    public void withSymbol_formatsWithoutConverting() {
        assertEquals("1.92 $", CurrencyFormatter.formatFullWithSymbol(1.923, "$"));
        assertEquals("1.5K €", CurrencyFormatter.formatCompactWithSymbol(1_500, "€"));
        assertEquals("45,000 ₫", CurrencyFormatter.formatFullWithSymbol(45_000, null));
    }
}
