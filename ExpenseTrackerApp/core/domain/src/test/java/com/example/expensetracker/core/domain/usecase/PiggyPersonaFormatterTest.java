package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import com.example.expensetracker.core.domain.model.AnomalyReason;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.core.domain.model.SpendingForecast;
import com.example.expensetracker.core.domain.model.SpendingForecast.Status;
import com.example.expensetracker.core.domain.model.TransactionModel;

import org.junit.Before;
import org.junit.Test;

import java.util.Random;

public class PiggyPersonaFormatterTest {

    private PiggyPersonaFormatter formatter;

    @Before
    public void setUp() {
        formatter = new PiggyPersonaFormatter(new Random(42L));
    }

    @Test
    public void allThreeTonesKeepExactDbNumbersAcrossIntents() {
        for (PiggyTone tone : PiggyTone.values()) {
            String today = formatter.formatTodaySummary(tone, 140_000, 0, 100_000, "₫");
            assertTrue(today.contains("140,000 ₫"));
            assertTrue(today.contains("100,000 ₫"));
            assertTrue(today.contains("40,000 ₫"));

            String cat = formatter.formatCategorySpend(tone, "Drink", "tháng này", 320_000, 8, 25.0, "₫");
            assertTrue(cat.contains("Drink"));
            assertTrue(cat.contains("320,000 ₫"));
            assertTrue(cat.contains("25.0%"));

            SpendingForecast forecast = new SpendingForecast(2_000_000, 4_200_000, 3_000_000, 140_000, 15, 30, 22, Status.OVER_BUDGET);
            String fText = formatter.formatForecast(tone, forecast, "₫");
            assertTrue(fText.contains("4,200,000 ₫"));
            assertTrue(fText.contains("3,000,000 ₫"));
            assertTrue(fText.contains("22"));
        }
    }

    @Test
    public void singleAnomalyRoastCustomizesMessagePerXaiReason() {
        TransactionModel tx = new TransactionModel.Builder().category("Shopping").amount(450_000).build();

        AnomalyReport lateNight = new AnomalyReport(tx, 95, 2.5, 0.41, true, AnomalyReason.LATE_NIGHT_SPEND, false, 1);
        String lateMsg = formatter.formatSingleAnomalyRoast(PiggyTone.SAVAGE_ROAST, lateNight, "₫");
        assertTrue(lateMsg.contains("450,000 ₫"));
        assertTrue(lateMsg.contains("95/100"));
        assertTrue(lateMsg.contains("nửa đêm"));

        AnomalyReport burst = new AnomalyReport(tx, 82, 1.8, 0.41, true, AnomalyReason.BURST_FREQUENCY, true, 1);
        String burstMsg = formatter.formatSingleAnomalyRoast(PiggyTone.GENZ_PLAYFUL, burst, "₫");
        assertTrue(burstMsg.contains("dồn dập"));
        assertTrue(burstMsg.contains("82/100"));
    }

    @Test
    public void cloudSystemPromptAdaptsPersonaInstructionsToSelectedTone() {
        String savage = formatter.buildCloudSystemPrompt(PiggyTone.SAVAGE_ROAST, "Chi hôm nay=100,000 ₫");
        String formal = formatter.buildCloudSystemPrompt(PiggyTone.FORMAL, "Chi hôm nay=100,000 ₫");
        assertTrue(savage.contains("chủ tịch"));
        assertTrue(savage.contains("ĐỌC CẢM XÚC TRƯỚC"));
        assertTrue(formal.contains("lịch sự"));
        assertTrue(savage.contains("100,000 ₫"));
    }

    @Test
    public void antiRepeatAndCurrencyConversionAndTimeGreetingWorkAccurately() {
        String first = formatter.pickNoRepeat("key_test", "Option A", "Option B");
        String second = formatter.pickNoRepeat("key_test", "Option A", "Option B");
        assertNotEquals(first, second);

        String usdToday = formatter.formatTodaySummary(PiggyTone.GENZ_PLAYFUL, 50_000, 0, 250_000, "$", 25_000.0);
        assertTrue(usdToday.contains("2 $"));
        assertTrue(usdToday.contains("10 $"));

        String lateNight = formatter.formatTimeAwareGreeting(PiggyTone.GENZ_PLAYFUL, 2, 0, 100_000, 3, "₫", 1.0);
        String morning = formatter.formatTimeAwareGreeting(PiggyTone.FORMAL, 8, 50_000, 100_000, 3, "₫", 1.0);
        assertTrue(lateNight.contains("cú đêm"));
        assertTrue(morning.contains("buổi sáng"));
    }
}
