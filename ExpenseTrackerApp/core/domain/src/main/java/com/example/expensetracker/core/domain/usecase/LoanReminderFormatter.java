package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.PiggyTone;

import javax.inject.Inject;

/**
 * Generates tactful, currency-aware "cosmic signal" reminder messages synchronized with
 * the active PiggyTone (GenZ / Savage / Formal) for lend records.
 */
public class LoanReminderFormatter {

    @Inject
    public LoanReminderFormatter() {
    }

    public String formatReminder(PiggyTone tone,
                                 LoanModel loan,
                                 String currencySymbol,
                                 double vndPerUnit,
                                 long nowMillis) {
        PiggyTone safeTone = tone != null ? tone : PiggyTone.GENZ_PLAYFUL;
        String name = (loan != null && loan.getCounterpartyName() != null && !loan.getCounterpartyName().trim().isEmpty())
                ? loan.getCounterpartyName().trim()
                : "bạn";
        double remainingVnd = loan != null ? loan.getRemainingAmount() : 0.0;
        String amountStr = PiggyPersonaFormatter.formatAmount(remainingVnd, currencySymbol, vndPerUnit);
        int overdueDays = loan != null ? loan.getOverdueDays(nowMillis) : 0;

        if (overdueDays > 0) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Alo " + name + " ơi, khoản " + amountStr
                            + " đi du hành trễ " + overdueDays + " ngày rồi nè! Bắn tín hiệu SOS cho em nó sớm hạ cánh về ví tui nha 🚀💸";
                case FORMAL:
                    return "Chào " + name + ", mình nhắn nhẹ để hỏi thăm sức khỏe bạn. Khoản " + amountStr
                            + " trước đây đã quá hẹn " + overdueDays + " ngày rồi — khi nào thuận tiện bạn chuyển lại giúp mình nhé!";
                case GENZ_PLAYFUL:
                default:
                    return "Ê " + name + " ơi dạo này khỏe không? Khoản " + amountStr
                            + " đang đi lạc trôi quá hẹn " + overdueDays + " ngày rồi á, cho em nó vé bay về với ví tui nha 🛸✨";
            }
        }

        switch (safeTone) {
            case SAVAGE_ROAST:
                return "Hello " + name + ", gửi nhẹ một tín hiệu vũ trụ hỏi thăm bạn! Khoản " + amountStr
                        + " vẫn đang vi vu vui vẻ — khi nào rảnh cho em nó hạ cánh an toàn nha 😎🐷";
            case FORMAL:
                return "Chào " + name + ", dạo này bạn khỏe không? Mình nhắn nhẹ nhắc khoản " + amountStr
                        + " nhé — khi nào thu xếp xong bạn gửi lại giúp mình nha!";
            case GENZ_PLAYFUL:
            default:
                return "Hello " + name + ", hôm nay thế nào rồi nè? Gửi tín hiệu vũ trụ hỏi thăm chút — khoản "
                        + amountStr + " vẫn đang du hành khỏe re á, khi nào tiện cho bé về nhà nhé 🐷✨";
        }
    }
}
