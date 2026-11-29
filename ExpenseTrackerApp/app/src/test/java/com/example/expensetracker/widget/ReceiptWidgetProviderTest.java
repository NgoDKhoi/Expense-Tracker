package com.example.expensetracker.widget;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class ReceiptWidgetProviderTest {

    @Test
    public void sampleSize_bringsLongerSideToWidgetSize() {
        assertEquals(1, ReceiptWidgetProvider.sampleSize(400, 300));
        assertEquals(1, ReceiptWidgetProvider.sampleSize(480, 480));
        assertEquals(2, ReceiptWidgetProvider.sampleSize(960, 720));
        assertEquals(16, ReceiptWidgetProvider.sampleSize(4000, 3000)); // 4000/8 = 500 is still too big
    }
}
