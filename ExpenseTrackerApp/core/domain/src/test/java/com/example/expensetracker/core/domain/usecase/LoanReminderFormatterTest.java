package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertTrue;

import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.core.domain.model.PiggyTone;

import org.junit.Test;

public class LoanReminderFormatterTest {

    private final LoanReminderFormatter formatter = new LoanReminderFormatter();

    @Test
    public void formatReminder_distinguishesTravelingVsDriftingAndRespectsCurrency() {
        long now = 1_760_500_000_000L;
        LoanModel loan = new LoanModel();
        loan.setType(LoanType.LEND);
        loan.setStatus(LoanStatus.OPEN);
        loan.setCounterpartyName("Minh");
        loan.setAmount(500_000.0);
        loan.setPaidAmount(250_000.0);
        loan.setDueDateMillis(now + 2 * 86_400_000L);

        String travelingGenZ = formatter.formatReminder(PiggyTone.GENZ_PLAYFUL, loan, "₫", 1.0, now);
        assertTrue(travelingGenZ.contains("Minh"));
        assertTrue(travelingGenZ.contains("250,000 ₫"));
        assertTrue(travelingGenZ.contains("du hành"));

        // Overdue by 3 days -> Drifting
        loan.setDueDateMillis(now - 3 * 86_400_000L);
        String driftingUsd = formatter.formatReminder(PiggyTone.FORMAL, loan, "$", 25_000.0, now);
        assertTrue(driftingUsd.contains("Minh"));
        assertTrue(driftingUsd.contains("10 $"));
        assertTrue(driftingUsd.contains("3 ngày"));

        String driftingSavage = formatter.formatReminder(PiggyTone.SAVAGE_ROAST, loan, "₫", 1.0, now);
        assertTrue(driftingSavage.contains("trễ 3 ngày"));
        assertTrue(driftingSavage.contains("250,000 ₫"));
    }
}
