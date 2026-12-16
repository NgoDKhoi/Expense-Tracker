package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;

import com.example.expensetracker.core.domain.usecase.ConversationalQueryDetector.ConversationType;

import org.junit.Test;

public class ConversationalQueryDetectorTest {

    @Test
    public void detectsGreetingsEmotionsPurchaseAndFoodCompanionQueries() {
        assertEquals(ConversationType.GREETING, ConversationalQueryDetector.detect("Chào Heo buổi sáng!"));
        assertEquals(ConversationType.GREETING, ConversationalQueryDetector.detect("hello"));
        assertEquals(ConversationType.GRATITUDE_PRAISE, ConversationalQueryDetector.detect("Cảm ơn Heo dễ thương quá!"));
        assertEquals(ConversationType.EMOTIONAL_SUPPORT, ConversationalQueryDetector.detect("Hôm nay chạy deadline mệt quá Heo ơi"));
        assertEquals(ConversationType.PURCHASE_DECISION, ConversationalQueryDetector.detect("Có nên mua đôi giày 500k không?"));
        assertEquals(ConversationType.FOOD_LEISURE_SUGGEST, ConversationalQueryDetector.detect("Tối nay ăn gì cho hợp túi tiền nhỉ?"));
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
