package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.core.domain.usecase.ConversationalQueryDetector.ConversationType;

import org.junit.Before;
import org.junit.Test;

import java.util.Random;

public class OfflineCompanionResponderTest {

    private OfflineCompanionResponder responder;

    @Before
    public void setUp() {
        responder = new OfflineCompanionResponder(new PiggyPersonaFormatter(new Random(42L)));
    }

    @Test
    public void extractsAmountVndAcrossColloquialVietnameseAndForeignCurrencies() {
        assertEquals(50_000.0, OfflineCompanionResponder.extractAmountVnd("mua trà sữa 50k không?", 1.0), 0.1);
        assertEquals(1_200_000.0, OfflineCompanionResponder.extractAmountVnd("có nên mua giày 1tr2 không?", 1.0), 0.1);
        assertEquals(1_500_000.0, OfflineCompanionResponder.extractAmountVnd("1.5 triệu có đắt không?", 1.0), 0.1);
        assertEquals(500_000.0, OfflineCompanionResponder.extractAmountVnd("chi 500.000 được không?", 1.0), 0.1);
        assertEquals(500_000.0, OfflineCompanionResponder.extractAmountVnd("mua món $20 ổn không?", 25_000.0), 0.1);
        assertEquals(200_000.0, OfflineCompanionResponder.extractAmountVnd("làm ly 2 xị nha", 1.0), 0.1);
        assertEquals(300_000.0, OfflineCompanionResponder.extractAmountVnd("tốn 3 lít không", 1.0), 0.1);
        assertEquals(2_000_000.0, OfflineCompanionResponder.extractAmountVnd("cái này 2 chai", 1.0), 0.1);
    }

    @Test
    public void whatIfSpendingWhenDailyLimitExhaustedReportsExactOverLimitAndStreakBreak() {
        String reply = responder.respond(
                ConversationType.PURCHASE_DECISION, PiggyTone.GENZ_PLAYFUL, "tui tiêu thêm 10k nha", 20,
                100_000, 100_000, 500_000, "₫", 1.0
        );
        assertTrue(reply.contains("10,000 ₫"));
        assertTrue(reply.contains("110,000 ₫"));
        assertTrue(reply.contains("Streak"));
    }

    @Test
    public void respondsAcrossAllSixCompanionCategoriesWithRealBudgetAndCurrencyConversion() {
        String greeting = responder.respond(
                ConversationType.GREETING, PiggyTone.GENZ_PLAYFUL, "hello", 9,
                20_000, 150_000, 1_000_000, "₫", 1.0
        );
        assertTrue(greeting.contains("Sáng") || greeting.contains("bồ"));

        String emo = responder.respond(
                ConversationType.EMOTIONAL_SUPPORT, PiggyTone.FORMAL, "deadline mệt quá", 21,
                20_000, 150_000, 1_000_000, "₫", 1.0
        );
        assertTrue(emo.length() > 15);

        String buyOkUsd = responder.respond(
                ConversationType.PURCHASE_DECISION, PiggyTone.GENZ_PLAYFUL, "Có nên mua món $2 không?", 14,
                25_000, 200_000, 2_500_000, "$", 25_000.0
        );
        assertNotNull(buyOkUsd);
        assertTrue(buyOkUsd.contains("$"));

        String buyOverWallet = responder.respond(
                ConversationType.PURCHASE_DECISION, PiggyTone.SAVAGE_ROAST, "Có nên chốt đơn 900k không?", 15,
                20_000, 150_000, 1_000_000, "₫", 1.0
        );
        assertTrue(buyOverWallet.contains("900,000 ₫"));

        String food = responder.respond(
                ConversationType.FOOD_LEISURE_SUGGEST, PiggyTone.GENZ_PLAYFUL, "tối nay ăn gì?", 18,
                90_000, 100_000, 500_000, "₫", 1.0
        );
        assertTrue(food.contains("10,000 ₫"));
    }
}
