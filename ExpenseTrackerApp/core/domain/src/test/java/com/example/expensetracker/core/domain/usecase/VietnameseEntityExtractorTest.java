package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.usecase.VietnameseEntityExtractor.TimeRange;

import org.junit.Test;

import java.util.Arrays;
import java.util.Calendar;
import java.util.List;

public class VietnameseEntityExtractorTest {

    @Test
    public void extractTimeRangeHandlesAccentedAndNoAccentPhrasesCorrectly() {
        assertEquals(TimeRange.TODAY, VietnameseEntityExtractor.extractTimeRange("Hôm nay tiêu bao nhiêu rồi?", TimeRange.THIS_MONTH));
        assertEquals(TimeRange.YESTERDAY, VietnameseEntityExtractor.extractTimeRange("hom qua chi gi vay", TimeRange.THIS_MONTH));
        assertEquals(TimeRange.LAST_WEEK, VietnameseEntityExtractor.extractTimeRange("Tuần trước đốt ví nhiêu tiền", TimeRange.THIS_MONTH));
        assertEquals(TimeRange.THIS_WEEK, VietnameseEntityExtractor.extractTimeRange("tuan nay tieu het bn r", TimeRange.THIS_MONTH));
        assertEquals(TimeRange.LAST_MONTH, VietnameseEntityExtractor.extractTimeRange("Tháng trước nhận lương nhiêu?", TimeRange.TODAY));
        assertEquals(TimeRange.THIS_MONTH, VietnameseEntityExtractor.extractTimeRange("tháng này ăn uống hết bao nhiêu", TimeRange.TODAY));
        assertEquals(TimeRange.ALL_TIME, VietnameseEntityExtractor.extractTimeRange("tổng chi tất cả từ trước đến nay", TimeRange.TODAY));
    }

    @Test
    public void extractCategoryMatchesDynamicCategoriesAndVietnameseColloquialAliases() {
        List<CategoryModel> categories = Arrays.asList(
                new CategoryModel(1, "Food", "EXPENSE", "#4CAF50", "restaurant"),
                new CategoryModel(2, "Drink", "EXPENSE", "#FF9800", "local_cafe"),
                new CategoryModel(3, "Transport", "EXPENSE", "#2196F3", "directions_car"),
                new CategoryModel(4, "Shopping", "EXPENSE", "#9C27B0", "shopping_bag"),
                new CategoryModel(5, "Cà phê Chill", "EXPENSE", "#795548", "coffee")
        );

        assertEquals("Drink", VietnameseEntityExtractor.extractCategory("tra sua thang nay het bn roi", categories));
        assertEquals("Food", VietnameseEntityExtractor.extractCategory("Tháng này ăn uống tốn nhiêu bồ?", categories));
        assertEquals("Transport", VietnameseEntityExtractor.extractCategory("tiền xăng xe tuần này hết bao nhiêu", categories));
        assertEquals("Shopping", VietnameseEntityExtractor.extractCategory("chốt đơn shopee tháng này bao nhiêu", categories));
        assertEquals("Cà phê Chill", VietnameseEntityExtractor.extractCategory("tháng này Cà phê Chill bao nhiêu", categories));
        assertNull(VietnameseEntityExtractor.extractCategory("tổng chi tháng này là bao nhiêu", categories));
    }

    @Test
    public void resolveRangeBoundsMillisProducesValidCalendarBounds() {
        Calendar cal = Calendar.getInstance();
        cal.set(2026, Calendar.DECEMBER, 1, 14, 30, 0);
        long now = cal.getTimeInMillis();

        long[] today = VietnameseEntityExtractor.resolveRangeBoundsMillis(TimeRange.TODAY, now);
        assertTrue(today[0] <= now && now <= today[1]);

        long[] month = VietnameseEntityExtractor.resolveRangeBoundsMillis(TimeRange.THIS_MONTH, now);
        assertTrue(month[0] <= today[0] && today[1] <= month[1]);
    }
}
