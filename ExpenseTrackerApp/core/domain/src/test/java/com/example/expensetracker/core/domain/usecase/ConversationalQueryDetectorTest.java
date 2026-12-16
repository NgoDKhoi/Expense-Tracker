package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.expensetracker.core.domain.model.FinancialIntent;
import com.example.expensetracker.core.domain.usecase.ConversationalQueryDetector.ConversationType;

import org.junit.Test;

public class ConversationalQueryDetectorTest {

    @Test
    public void detectsGreetingsEmotionsPurchaseWhatIfAndFoodCompanionQueries() {
        assertEquals(ConversationType.GREETING, ConversationalQueryDetector.detect("Chào Heo buổi sáng!"));
        assertEquals(ConversationType.GREETING, ConversationalQueryDetector.detect("hello"));
        assertEquals(ConversationType.GRATITUDE_PRAISE, ConversationalQueryDetector.detect("Cảm ơn Heo dễ thương quá!"));
        assertEquals(ConversationType.EMOTIONAL_SUPPORT, ConversationalQueryDetector.detect("Hôm nay chạy deadline mệt quá Heo ơi"));
        assertEquals(ConversationType.PURCHASE_DECISION, ConversationalQueryDetector.detect("Có nên mua đôi giày 500k không?"));
        assertEquals(ConversationType.PURCHASE_DECISION, ConversationalQueryDetector.detect("tui tiêu thêm 10k nha"));
        assertEquals(ConversationType.PURCHASE_DECISION, ConversationalQueryDetector.detect("chi thêm 50k được ko"));
        assertEquals(ConversationType.PURCHASE_DECISION, ConversationalQueryDetector.detect("Mỳ đặt shoppee food giá 60k thì sao 🙄"));
        assertEquals(ConversationType.FOOD_LEISURE_SUGGEST, ConversationalQueryDetector.detect("Tối nay ăn gì cho hợp túi tiền nhỉ?"));
    }

    @Test
    public void detectsLoansFastPathAndShortMessengerMetricFallbacks() {
        assertTrue(ConversationalQueryDetector.isLoansQuery("ai đang nợ tui chưa trả?"));
        assertTrue(ConversationalQueryDetector.isLoansQuery("Tổng ký gửi đang mở"));
        assertFalse(ConversationalQueryDetector.isLoansQuery("Hôm nay tiêu bao nhiêu rồi?"));

        assertEquals(FinancialIntent.QUERY_TODAY_SUMMARY, ConversationalQueryDetector.detectShortMetricFallback("nay hết bn"));
        assertEquals(FinancialIntent.QUERY_TODAY_SUMMARY, ConversationalQueryDetector.detectShortMetricFallback("lố chưa"));
        assertEquals(FinancialIntent.WALLET_HEALTH, ConversationalQueryDetector.detectShortMetricFallback("ví còn gì hok"));
        assertEquals(FinancialIntent.QUERY_LOANS, ConversationalQueryDetector.detectShortMetricFallback("ai đang nợ"));
        assertNull(ConversationalQueryDetector.detectShortMetricFallback("Hôm nay thời tiết đẹp quá trời ơi"));
    }

    @Test
    public void preservesAllStatisticalFinancialQueriesForLocalTflite() {
        assertEquals(ConversationType.NONE, ConversationalQueryDetector.detect("Hôm nay tôi đã chi bao nhiêu rồi?"));
        assertEquals(ConversationType.NONE, ConversationalQueryDetector.detect("Tháng này sắp ăn mì tôm chưa bồ ơi?"));
        assertEquals(ConversationType.NONE, ConversationalQueryDetector.detect("tra sua thang nay het bn roi"));
        assertEquals(ConversationType.NONE, ConversationalQueryDetector.detect("Ví còn thở nổi không Heo ơi?"));
        assertEquals(ConversationType.NONE, ConversationalQueryDetector.detect("Có giao dịch nào chốt đơn nửa đêm đáng ngờ không?"));
        assertEquals(ConversationType.NONE, ConversationalQueryDetector.detect("Làm sao để Heo lên cấp Hoàng Gia vậy?"));
        assertEquals(ConversationType.NONE, ConversationalQueryDetector.detect("Tổng chi tiêu tháng này là bao nhiêu?"));
        assertEquals(ConversationType.NONE, ConversationalQueryDetector.detect("Tháng này danh mục nào tốn nhiều tiền nhất?"));
    }
}
