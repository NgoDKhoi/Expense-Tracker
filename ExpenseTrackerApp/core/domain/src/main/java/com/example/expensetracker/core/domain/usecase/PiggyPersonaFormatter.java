package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.model.AnomalyReason;
import com.example.expensetracker.core.domain.model.AnomalyReport;
import com.example.expensetracker.core.domain.model.LoanModel;
import com.example.expensetracker.core.domain.model.LoanStatus;
import com.example.expensetracker.core.domain.model.LoanType;
import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.core.domain.model.SpendingForecast;
import com.example.expensetracker.core.domain.model.TransactionModel;
import com.example.expensetracker.core.domain.model.WalletModel;

import java.text.NumberFormat;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;

import javax.inject.Inject;

/**
 * Generates multi-variant Vietnamese Piggy responses across 3 selectable personality tones
 * with anti-repeat memory, currency rate conversion, time-aware greetings, and follow-up hooks,
 * while keeping every Room DB financial number, percentage, category, and date exact.
 */
public class PiggyPersonaFormatter {

    private final Random random;
    private final Map<String, Integer> lastPickedByKey = new HashMap<>();

    @Inject
    public PiggyPersonaFormatter() {
        this(new Random());
    }

    PiggyPersonaFormatter(Random random) {
        this.random = random != null ? random : new Random();
    }

    public static String formatAmount(double amount, String currencySymbol) {
        return formatAmount(amount, currencySymbol, 1.0);
    }

    /**
     * Converts a stored VND amount into the active display currency using {@code vndPerUnit}
     * (use {@code 1.0} for VND) and formats it consistently with CurrencyFormatter.
     */
    public static String formatAmount(double vndAmount, String currencySymbol, double vndPerUnit) {
        String safeSymbol = (currencySymbol == null || currencySymbol.trim().isEmpty())
                ? "₫"
                : currencySymbol.trim();
        double safeRate = vndPerUnit > 0.0 ? vndPerUnit : 1.0;
        double displayAmount = vndAmount / safeRate;
        NumberFormat format = NumberFormat.getNumberInstance(Locale.US);
        boolean isWholeVnd = "₫".equals(safeSymbol) && safeRate <= 1.0;
        format.setMinimumFractionDigits(0);
        format.setMaximumFractionDigits(isWholeVnd ? 0 : 2);
        return format.format(displayAmount) + " " + safeSymbol;
    }

    public String formatTodaySummary(PiggyTone tone,
                                     double todaySpent,
                                     double todayIncome,
                                     double dailyLimit,
                                     String symbol) {
        return formatTodaySummary(tone, todaySpent, todayIncome, dailyLimit, symbol, 1.0);
    }

    public String formatTodaySummary(PiggyTone tone,
                                     double todaySpent,
                                     double todayIncome,
                                     double dailyLimit,
                                     String symbol,
                                     double vndPerUnit) {
        PiggyTone safeTone = safeTone(tone);
        String spent = formatAmount(todaySpent, symbol, vndPerUnit);
        String limit = formatAmount(dailyLimit, symbol, vndPerUnit);
        double remaining = dailyLimit - todaySpent;
        String remStr = formatAmount(Math.max(0.0, remaining), symbol, vndPerUnit);
        String overStr = formatAmount(Math.max(0.0, -remaining), symbol, vndPerUnit);
        String income = formatAmount(todayIncome, symbol, vndPerUnit);
        int pct = dailyLimit > 0 ? (int) Math.round((todaySpent / dailyLimit) * 100.0) : 0;

        if (todaySpent > dailyLimit) {
            String key = "today_over_" + safeTone.name();
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return pickNoRepeat(key,
                            "Chủ tịch nay quẹt " + spent + " rồi, lố trần " + limit + " hết " + overStr + " (" + pct + "%). Ví đang thở oxy kìa — nãy kèo gì mà chốt căng vậy?",
                            "Ui dời, mới hôm nay đã bay " + spent + " / " + limit + " — vượt " + overStr + ". Tạm khóa ví lại đi đại gia ơi, hay định mua thêm gì nữa không?",
                            "Hôm nay " + spent + " là chính thức lố hạn mức " + limit + " mất " + overStr + " rồi đó chủ tịch. Có khoản nào bất đắc dĩ không kể tui nghe thử?",
                            "Còi báo động hú inh ỏi nè đại gia: đã chi " + spent + " (" + pct + "% trần " + limit + ", dư hẳn " + overStr + " tiền lố). Tối nay nghỉ chốt đơn nhé!"
                    );
                case FORMAL:
                    return pickNoRepeat(key,
                            "Hôm nay bạn đã chi " + spent + " (" + pct + "% hạn mức " + limit + "), vượt ngưỡng " + overStr + ". Thu nhập hôm nay: " + income + ". Bạn cần mình rà soát lại các khoản vừa chi không?",
                            "Tổng chi hôm nay là " + spent + ", đã vượt hạn mức ngày " + limit + " khoảng " + overStr + ". Bạn nên hạn chế phát sinh thêm trong tối nay.",
                            "Chi tiêu trong ngày đạt " + spent + " trên hạn mức " + limit + " (vượt " + overStr + "). Ngày mai chúng ta có thể cân đối lại ngân sách nhé.",
                            "Lưu ý ngân sách: hôm nay đã ghi nhận " + spent + " chi tiêu và " + income + " thu nhập, vượt trần ngày " + overStr + "."
                    );
                case GENZ_PLAYFUL:
                default:
                    return pickNoRepeat(key,
                            "Ối bồ ơi, hôm nay bay " + spent + " / " + limit + " rồi, lố " + overStr + " (" + pct + "%). Nãy tụ tập kèo nào vui mà cháy ví thế?",
                            "Cảnh báo đỏ nè bồ: hôm nay tiêu " + spent + ", vượt hạn mức " + limit + " mất " + overStr + " rồi đó! Tối nay ở nhà chill đỡ tốn nha.",
                            "Toang nhẹ rồi bồ ơi: ví hôm nay tụt " + spent + " (lố trần " + limit + " hết " + overStr + "). Nay mua gì mà tay ga nhanh thế kể Heo nghe coi?",
                            "Hôm nay tiêu " + spent + " là chạm ngưỡng báo động rồi nè (" + pct + "% trần " + limit + ", vượt " + overStr + "). Đừng chốt đơn khuya thêm nha bồ!"
                    );
            }
        }

        if (pct >= 80) {
            String key = "today_warn_" + safeTone.name();
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return pickNoRepeat(key,
                            "Đại gia đã tiêu " + spent + " / " + limit + " (" + pct + "%), còn đúng " + remStr + ". Một ly trà sữa nữa là toang chuỗi nhé — ráng nhịn nổi tới mai không?",
                            "Còn mỗi " + remStr + " trong ngưỡng " + limit + " thôi đó chủ tịch (" + spent + " đã bay). Định phá chuỗi hay đang tính tự thưởng gì nữa?",
                            "Sát mép vực rồi kìa đại gia: tiêu " + spent + " (" + pct + "% trần " + limit + "), ví còn thoi thóp đúng " + remStr + " thôi đó!",
                            "Mới " + spent + " trên trần " + limit + " mà tim Heo đập thình thịch rồi nè, còn dư " + remStr + " để giữ thể diện Streak đó chủ tịch!"
                    );
                case FORMAL:
                    return pickNoRepeat(key,
                            "Hôm nay bạn đã chi " + spent + " / " + limit + " (" + pct + "%). Số dư hạn mức còn lại là " + remStr + ". Bạn có dự định chi thêm gì trong ngày không?",
                            "Chi tiêu hôm nay đạt " + spent + ", chỉ còn " + remStr + " trước khi chạm ngưỡng " + limit + ". Hãy cân nhắc kỹ các khoản sắp tới.",
                            "Hạn mức ngày đã dùng " + pct + "% (" + spent + " / " + limit + "). Phần an toàn còn lại là " + remStr + ".",
                            "Bạn đang ở sát ngưỡng hạn mức ngày: đã chi " + spent + ", còn " + remStr + " trong tổng " + limit + " (thu hôm nay: " + income + ")."
                    );
                case GENZ_PLAYFUL:
                default:
                    return pickNoRepeat(key,
                            "Bồ tiêu " + spent + " / " + limit + " rồi (" + pct + "%), còn dư " + remStr + " thôi nha, phanh nhẹ kẻo đứt Streak tối nay nè!",
                            "Hôm nay bay " + spent + " (" + pct + "% hạn mức " + limit + "), ví còn thở được đúng " + remStr + " nữa thôi đó! Tối nay có kèo gì nữa không?",
                            "Mém chạm trần rồi bồ ơi: đã chi " + spent + ", còn đúng " + remStr + " trong ngưỡng " + limit + ". Cố giữ chuỗi tới cuối ngày nha!",
                            "Heo đang nín thở luôn nè: hôm nay hết " + spent + " / " + limit + " rồi, còn " + remStr + " nữa là đụng vạch!"
                    );
            }
        }

        String key = "today_safe_" + safeTone.name();
        switch (safeTone) {
            case SAVAGE_ROAST:
                return pickNoRepeat(key,
                        "Ủa nay chủ tịch mới chi " + spent + " / " + limit + " (" + pct + "%), dư tận " + remStr + ". Quên mang ví ra đường hả hay đang âm mưu chốt đơn khuya?",
                        "Hôm nay ngoan đột xuất nha: mới hết " + spent + " trong trần " + limit + ", còn rộng " + remStr + ". Giữ phong độ này tới tối được không đấy?",
                        "Tín hiệu đáng ngờ: đại gia mới xài " + spent + " (" + pct + "%), vẫn dư " + remStr + " trong hạn mức " + limit + ". Nay ai bao mà tiết kiệm dữ vậy?",
                        "Duyệt 10 điểm kỷ luật! Hôm nay tiêu mới " + spent + " / " + limit + ", dư hẳn " + remStr + " — tối nay định tự thưởng gì nhẹ nhàng không?"
                );
            case FORMAL:
                return pickNoRepeat(key,
                        "Hôm nay bạn đã chi " + spent + " / " + limit + " (" + pct + "%), còn lại " + remStr + ". Thu nhập trong ngày: " + income + ". Bạn muốn xem thêm mục nào khác không?",
                        "Chi tiêu hôm nay đang ở mức an toàn: " + spent + " trên hạn mức " + limit + " (còn " + remStr + ").",
                        "Tiến độ kiểm soát chi tiêu hôm nay rất tốt: mới sử dụng " + pct + "% hạn mức (" + spent + " / " + limit + "), còn dư " + remStr + ".",
                        "Báo cáo nhanh hôm nay: đã chi " + spent + ", thu " + income + ", phần hạn mức ngày còn lại là " + remStr + "."
                );
            case GENZ_PLAYFUL:
            default:
                return pickNoRepeat(key,
                        "Xịn nha bồ! Hôm nay mới chi " + spent + " / " + limit + " (" + pct + "%), vẫn còn dư " + remStr + " nè. Tối nay giữ vững phong độ nha!",
                        "Hôm nay Heo vui lắm: bồ mới tiêu " + spent + ", còn thoải mái " + remStr + " trong hạn mức " + limit + "! Nay ăn gì ngon mà vẫn dư thế?",
                        "Quá kỷ luật luôn bồ ơi: mới bay " + spent + " (" + pct + "% hạn mức " + limit + "), dư tận " + remStr + ". Tiếp tục phát huy nha!",
                        "Ví hôm nay khỏe re nè: tiêu " + spent + " / " + limit + ", còn rộng " + remStr + " để dành cho mấy ngày sau!"
                );
        }
    }

    public String formatPeriodTotal(PiggyTone tone,
                                      String periodLabel,
                                      double spent,
                                      double income,
                                      int txCount,
                                      String symbol) {
        return formatPeriodTotal(tone, periodLabel, spent, income, txCount, symbol, 1.0);
    }

    public String formatPeriodTotal(PiggyTone tone,
                                      String periodLabel,
                                      double spent,
                                      double income,
                                      int txCount,
                                      String symbol,
                                      double vndPerUnit) {
        PiggyTone safeTone = safeTone(tone);
        String spentStr = formatAmount(spent, symbol, vndPerUnit);
        String incStr = formatAmount(income, symbol, vndPerUnit);
        String netStr = formatAmount(income - spent, symbol, vndPerUnit);
        String key = "period_" + safeTone.name();

        switch (safeTone) {
            case SAVAGE_ROAST:
                return pickNoRepeat(key,
                        "Tổng kết " + periodLabel + ": đại gia rải " + spentStr + " qua " + txCount + " giao dịch, thu về " + incStr + " (chênh lệch " + netStr + "). Nhìn con số xong có thấy xót ví không?",
                        "Soi sổ " + periodLabel + " nè chủ tịch: bay " + spentStr + " (" + txCount + " lần móc ví), thu " + incStr + ". Có cần tui chỉ mặt nhóm nào hút tiền nhiều nhất không?",
                        "Bóc tem " + periodLabel + ": chi " + spentStr + ", thu " + incStr + " qua " + txCount + " lượt quẹt thẻ (ròng " + netStr + "). Nhịp này ví còn gồng nổi chứ?",
                        "Thống kê " + periodLabel + ": " + spentStr + " đã ra đi qua " + txCount + " giao dịch, thu vào " + incStr + " (cân đối " + netStr + "). Muốn siết mục nào trước nào?"
                );
            case FORMAL:
                return pickNoRepeat(key,
                        "Trong " + periodLabel + ", bạn có " + txCount + " giao dịch với tổng chi " + spentStr + ", tổng thu " + incStr + " (ròng " + netStr + "). Bạn muốn kiểm tra chi tiết danh mục nào không?",
                        "Báo cáo " + periodLabel + ": Tổng chi tiêu là " + spentStr + " và tổng thu nhập là " + incStr + " (" + txCount + " giao dịch).",
                        "Tổng hợp tài chính " + periodLabel + ": phát sinh " + txCount + " giao dịch, chi " + spentStr + ", thu " + incStr + " (chênh lệch " + netStr + ").",
                        "Số liệu " + periodLabel + " ghi nhận tổng chi " + spentStr + " và thu nhập " + incStr + " qua " + txCount + " giao dịch."
                );
            case GENZ_PLAYFUL:
            default:
                return pickNoRepeat(key,
                        "Trong " + periodLabel + " bồ đã chi " + spentStr + " (" + txCount + " khoản), thu vào " + incStr + " — chênh lệch " + netStr + " nha! Bồ muốn soi xem nhóm nào tốn nhất không?",
                        "Chốt sổ " + periodLabel + ": bay " + spentStr + " và thu về " + incStr + " qua " + txCount + " giao dịch nè bồ (ròng " + netStr + ").",
                        "Gom lại " + periodLabel + " nha: tổng chi " + spentStr + ", tổng thu " + incStr + " sau " + txCount + " lần rút ví. Thấy nhịp chi vừa ý bồ chưa?",
                        "Sổ sách " + periodLabel + " nè bồ: chi " + spentStr + ", thu " + incStr + " (" + txCount + " giao dịch, ròng " + netStr + ")."
                );
        }
    }

    public String formatCategorySpend(PiggyTone tone,
                                        String categoryName,
                                        String periodLabel,
                                        double spent,
                                        int count,
                                        double sharePercent,
                                        String symbol) {
        return formatCategorySpend(tone, categoryName, periodLabel, spent, count, sharePercent, symbol, 1.0);
    }

    public String formatCategorySpend(PiggyTone tone,
                                        String categoryName,
                                        String periodLabel,
                                        double spent,
                                        int count,
                                        double sharePercent,
                                        String symbol,
                                        double vndPerUnit) {
        PiggyTone safeTone = safeTone(tone);
        String spentStr = formatAmount(spent, symbol, vndPerUnit);
        String pctStr = String.format(Locale.US, "%.1f%%", sharePercent);

        if (count == 0 || spent <= 0.0) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Mục " + categoryName + " trong " + periodLabel + " đang tròn 0 (" + spentStr + "). Chắc quên ghi hay cai thành công thật rồi chủ tịch?";
                case FORMAL:
                    return "Trong " + periodLabel + ", bạn chưa có khoản chi nào cho danh mục " + categoryName + " (" + spentStr + ").";
                case GENZ_PLAYFUL:
                default:
                    return "Trong " + periodLabel + ", mục " + categoryName + " chưa tốn đồng nào luôn (" + spentStr + "), quá đỉnh!";
            }
        }

        String key = "cat_" + safeTone.name();
        switch (safeTone) {
            case SAVAGE_ROAST:
                return pickNoRepeat(key,
                        "Mục " + categoryName + " trong " + periodLabel + " ngốn gọn " + spentStr + " qua " + count + " lần chi, chiếm " + pctStr + " tổng chi tiêu của chủ tịch đấy! Có định cắt giảm chút nào không?",
                        "Cưng chiều bản thân cho mục " + categoryName + " " + periodLabel + " hết " + spentStr + " (" + count + " giao dịch, " + pctStr + "). Bớt được khoản nào chưa đại gia?",
                        "Soi riêng " + categoryName + " " + periodLabel + ": bay " + spentStr + " sau " + count + " lần quẹt, gánh luôn " + pctStr + " ngân sách của chủ tịch rồi!",
                        "Tín đồ " + categoryName + " chính hiệu luôn ha: " + periodLabel + " tốn " + spentStr + " (" + count + " khoản, " + pctStr + " tổng chi). Tuần tới bớt lại chút nha!"
                );
            case FORMAL:
                return pickNoRepeat(key,
                        "Chi tiêu cho danh mục " + categoryName + " trong " + periodLabel + " là " + spentStr + " (" + count + " giao dịch, chiếm " + pctStr + " tổng chi).",
                        "Trong " + periodLabel + ", danh mục " + categoryName + " ghi nhận " + count + " khoản chi với tổng số tiền " + spentStr + " (" + pctStr + ").",
                        "Tổng kết danh mục " + categoryName + " (" + periodLabel + "): " + spentStr + " qua " + count + " lần chi, tỷ trọng " + pctStr + ".",
                        "Mục " + categoryName + " chiếm " + pctStr + " tổng chi tiêu " + periodLabel + " với " + spentStr + " (" + count + " giao dịch)."
                );
            case GENZ_PLAYFUL:
            default:
                return pickNoRepeat(key,
                        "Bồ tốn " + spentStr + " cho " + categoryName + " trong " + periodLabel + " rồi nè (" + count + " lần, chiếm " + pctStr + " tổng chi)! Con số này ổn áp với bồ chứ?",
                        "Riêng mục " + categoryName + " " + periodLabel + " đã bay " + spentStr + " qua " + count + " giao dịch (" + pctStr + ") nha bồ.",
                        "Heo đếm được " + count + " lần bồ chi cho " + categoryName + " trong " + periodLabel + ", tổng " + spentStr + " (" + pctStr + " tổng chi) đó!",
                        "Mục " + categoryName + " " + periodLabel + " hết " + spentStr + " (" + pctStr + " qua " + count + " giao dịch). Bồ có muốn xem top mục khác không?"
                );
        }
    }

    public String formatTopCategory(PiggyTone tone,
                                    String periodLabel,
                                    String topCategory,
                                    double topAmount,
                                    double totalExpense,
                                    String symbol) {
        return formatTopCategory(tone, periodLabel, topCategory, topAmount, totalExpense, symbol, 1.0);
    }

    public String formatTopCategory(PiggyTone tone,
                                    String periodLabel,
                                    String topCategory,
                                    double topAmount,
                                    double totalExpense,
                                    String symbol,
                                    double vndPerUnit) {
        PiggyTone safeTone = safeTone(tone);
        if (topCategory == null || totalExpense <= 0.0) {
            return safeTone == PiggyTone.FORMAL
                    ? "Chưa có dữ liệu chi tiêu trong " + periodLabel + " để xếp hạng danh mục."
                    : "Trong " + periodLabel + " chưa thấy khoản chi nào nên chưa tìm được quán quân đốt ví nè!";
        }
        String amtStr = formatAmount(topAmount, symbol, vndPerUnit);
        double pct = (topAmount / totalExpense) * 100.0;
        String pctStr = String.format(Locale.US, "%.1f%%", pct);
        String key = "top_" + safeTone.name();

        switch (safeTone) {
            case SAVAGE_ROAST:
                return pickNoRepeat(key,
                        "Quán quân hút máu ví " + periodLabel + " gọi tên " + topCategory + ": " + amtStr + " (chiếm tận " + pctStr + "). Cắt bớt mục này là giàu ngay chủ tịch ơi!",
                        "Mục " + topCategory + " đang làm chủ tịch bay màu " + amtStr + " (" + pctStr + ") trong " + periodLabel + ". Thủ phạm chính là nó chứ đâu — định siết nó lại chưa?",
                        "Tra bảng xếp hạng " + periodLabel + " thấy ngay " + topCategory + " chễm chệ Top 1 với " + amtStr + " (" + pctStr + "). Đam mê tốn kém quá nha!",
                        "Nếu ví biết khóc thì nó đang réo tên " + topCategory + " đó đại gia: ngốn " + amtStr + " (" + pctStr + " tổng chi " + periodLabel + ")."
                );
            case FORMAL:
                return pickNoRepeat(key,
                        "Danh mục chi tiêu cao nhất trong " + periodLabel + " là " + topCategory + " với " + amtStr + ", chiếm " + pctStr + " tổng chi.",
                        "Đứng đầu chi tiêu " + periodLabel + " là " + topCategory + ": " + amtStr + " (" + pctStr + " tổng chi tiêu). Bạn có muốn đặt mục tiêu giảm nhóm này không?",
                        "Trong " + periodLabel + ", nhóm " + topCategory + " chiếm tỷ trọng lớn nhất (" + pctStr + ") với tổng cộng " + amtStr + ".",
                        "Phân tích theo danh mục " + periodLabel + ": " + topCategory + " dẫn đầu ở mức " + amtStr + " (" + pctStr + ")."
                );
            case GENZ_PLAYFUL:
            default:
                return pickNoRepeat(key,
                        "Top 1 đốt ví " + periodLabel + " là " + topCategory + " nha bồ: " + amtStr + " (chiếm " + pctStr + " tổng chi)! Có bất ngờ với con số này không?",
                        "Trong " + periodLabel + ", mục " + topCategory + " ngốn nhiều nhất với " + amtStr + " (" + pctStr + ") đó bồ ơi.",
                        "Trùm cuối " + periodLabel + " lộ diện rồi nè: " + topCategory + " với " + amtStr + " (" + pctStr + " ngân sách). Tuần sau thử cắt nhẹ 10% xem sao!",
                        "Mục giữ ngôi vương chi tiêu " + periodLabel + " là " + topCategory + ": " + amtStr + " (" + pctStr + "). Bồ có muốn kiểm tra tiếp các khoản bất thường không?"
                );
        }
    }

    public String formatAnomalySummary(PiggyTone tone,
                                       List<AnomalyReport> anomalies,
                                       boolean coldStart,
                                       String symbol) {
        return formatAnomalySummary(tone, anomalies, coldStart, symbol, 1.0);
    }

    public String formatAnomalySummary(PiggyTone tone,
                                       List<AnomalyReport> anomalies,
                                       boolean coldStart,
                                       String symbol,
                                       double vndPerUnit) {
        PiggyTone safeTone = safeTone(tone);
        String baselineNote = coldStart
                ? " (đang đối chiếu theo chuẩn chung vì bạn có dưới 5 giao dịch)"
                : " (đã đối chiếu theo thói quen chi tiêu cá nhân)";

        if (anomalies == null || anomalies.isEmpty()) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Tạm thời chưa bắt được pha quẹt thẻ bất thường nào gần đây" + baselineNote + ". Nay chủ tịch sống chuẩn phết!";
                case FORMAL:
                    return "Không phát hiện giao dịch bất thường nào trong 30 ngày gần đây" + baselineNote + ".";
                case GENZ_PLAYFUL:
                default:
                    return "Ổn áp nha bồ! 30 ngày gần đây không có pha chi tiêu nào bất thường cả" + baselineNote + ".";
            }
        }

        AnomalyReport top = anomalies.get(0);
        String topRoast = formatSingleAnomalyRoast(safeTone, top, symbol, vndPerUnit);
        if (anomalies.size() == 1) {
            return topRoast + baselineNote;
        }
        return topRoast + " (Tổng cộng có " + anomalies.size() + " khoản đáng chú ý" + baselineNote + ")";
    }

    public String formatSingleAnomalyRoast(PiggyTone tone, AnomalyReport report, String symbol) {
        return formatSingleAnomalyRoast(tone, report, symbol, 1.0);
    }

    public String formatSingleAnomalyRoast(PiggyTone tone,
                                           AnomalyReport report,
                                           String symbol,
                                           double vndPerUnit) {
        if (report == null || report.getTransaction() == null) {
            return "";
        }
        PiggyTone safeTone = safeTone(tone);
        TransactionModel tx = report.getTransaction();
        String amt = formatAmount(tx.getAmount(), symbol, vndPerUnit);
        String cat = tx.getCategory() != null ? tx.getCategory() : "Other";
        int score = report.getAnomalyScore();
        AnomalyReason reason = report.getReason();

        switch (reason) {
            case LATE_NIGHT_SPEND:
                switch (safeTone) {
                    case SAVAGE_ROAST:
                        return "Chốt đơn nửa đêm ở mục " + cat + " hết " + amt + " (Điểm bất thường " + score + "/100) — chủ tịch không ngủ mà bận cứu kinh tế thế giới hả?";
                    case FORMAL:
                        return "Cảnh báo giao dịch ban đêm (Điểm " + score + "/100): khoản chi " + amt + " cho danh mục " + cat + " phát sinh ngoài khung giờ sinh hoạt.";
                    case GENZ_PLAYFUL:
                    default:
                        return "Bắt quả tang đi bão đêm chốt đơn " + cat + " hết " + amt + " nha bồ (Điểm " + score + "/100) — cất điện thoại ngủ sớm đỡ tốn tiền!";
                }

            case OVER_DAILY_LIMIT:
                switch (safeTone) {
                    case SAVAGE_ROAST:
                        return "Một cú vung tay mục " + cat + " bay luôn " + amt + ", thổi bay hạn mức ngày (Điểm " + score + "/100). Đại gia tiêu không thèm nhìn trần luôn!";
                    case FORMAL:
                        return "Phát hiện giao dịch vượt trần ngày (Điểm " + score + "/100): khoản chi " + amt + " tại " + cat + " cao hơn đáng kể so với hạn mức ngày.";
                    case GENZ_PLAYFUL:
                    default:
                        return "Úi chà! Khoản " + cat + " tận " + amt + " làm lố luôn hạn mức ngày rồi bồ ơi (Điểm " + score + "/100)!";
                }

            case BURST_FREQUENCY:
                switch (safeTone) {
                    case SAVAGE_ROAST:
                        return "Hôm nay quẹt liên thanh dồn dập (khoản " + cat + " " + amt + ", Điểm " + score + "/100) — ngón tay chủ tịch nay bấm hơi bị dẻo đó!";
                    case FORMAL:
                        return "Cảnh báo tần suất giao dịch dồn dập trong ngày (Điểm " + score + "/100), tiêu biểu là khoản " + amt + " thuộc danh mục " + cat + ".";
                    case GENZ_PLAYFUL:
                    default:
                        return "Nay bồ mua sắm dồn dập quá trời (mới thêm khoản " + cat + " " + amt + ", Điểm " + score + "/100) — chậm lại một nhịp kiểm tra ví nha!";
                }

            case SPIKE_VS_CATEGORY:
            case NORMAL:
            default:
                switch (safeTone) {
                    case SAVAGE_ROAST:
                        return "Khoản " + cat + " " + amt + " này cao vọt gấp nhiều lần bình thường của chủ tịch (Điểm " + score + "/100). Pha này chắc tự thưởng hơi mạnh tay!";
                    case FORMAL:
                        return "Phát hiện chi tiêu tăng đột biến ở danh mục " + cat + " với số tiền " + amt + " (Điểm bất thường " + score + "/100).";
                    case GENZ_PLAYFUL:
                    default:
                        return "Ê bồ, pha chi " + cat + " " + amt + " này vọt hẳn so với mức quen thuộc của bạn luôn đó (Điểm " + score + "/100)!";
                }
        }
    }

    public String formatForecast(PiggyTone tone, SpendingForecast forecast, String symbol) {
        return formatForecast(tone, forecast, symbol, 1.0);
    }

    public String formatForecast(PiggyTone tone,
                                 SpendingForecast forecast,
                                 String symbol,
                                 double vndPerUnit) {
        if (forecast == null) {
            return "";
        }
        PiggyTone safeTone = safeTone(tone);
        String current = formatAmount(forecast.getCurrentMonthSpent(), symbol, vndPerUnit);
        String projected = formatAmount(forecast.getProjectedMonthEndSpent(), symbol, vndPerUnit);
        String budget = formatAmount(forecast.getMonthlyBudget(), symbol, vndPerUnit);
        String burn = formatAmount(forecast.getWeightedDailyBurnRate(), symbol, vndPerUnit);
        String exceedPart = forecast.getEstimatedExceedDay() != null
                ? " (dự kiến chạm trần vào ngày " + forecast.getEstimatedExceedDay() + ")"
                : "";

        switch (forecast.getStatus()) {
            case OVER_BUDGET: {
                String key = "forecast_over_" + safeTone.name();
                switch (safeTone) {
                    case SAVAGE_ROAST:
                        return pickNoRepeat(key,
                                "Tốc độ đốt " + burn + "/ngày thì cuối tháng dự kiến bay " + projected + " — lố ngân sách " + budget + exceedPart + ". Thủ sẵn thùng mì tôm nha chủ tịch!",
                                "Tháng này đã chi " + current + ", cứ đà " + burn + "/ngày sẽ vọt lên " + projected + " / " + budget + exceedPart + ". Ví hết thuốc cứu sớm thôi!",
                                "Đà tiêu " + burn + "/ngày báo hiệu cuối tháng cán mốc " + projected + " trên trần " + budget + exceedPart + ". Có tính phanh lại không đây đại gia?"
                        );
                    case FORMAL:
                        return pickNoRepeat(key,
                                "Cảnh báo vượt ngân sách: Đã chi " + current + ", với tốc độ " + burn + "/ngày dự báo cuối tháng đạt " + projected + " so với ngân sách " + budget + exceedPart + ".",
                                "Dự báo chi tiêu cuối tháng là " + projected + ", vượt mức kế hoạch " + budget + exceedPart + ". Đề xuất giảm tốc độ chi trung bình " + burn + "/ngày.",
                                "Hiện đã chi " + current + "; nếu duy trì nhịp " + burn + "/ngày, tổng chi tháng dự kiến đạt " + projected + " (ngân sách " + budget + ")" + exceedPart + "."
                        );
                    case GENZ_PLAYFUL:
                    default:
                        return pickNoRepeat(key,
                                "Mới chi " + current + " mà tốc độ " + burn + "/ngày thì hết tháng dự kiến bay " + projected + " — vượt trần " + budget + exceedPart + ", coi chừng ăn mì tôm nha bồ!",
                                "Báo động nhẹ nè: cứ đà " + burn + "/ngày sẽ chốt tháng tầm " + projected + " (ngân sách " + budget + ")" + exceedPart + ". Hãm phanh sớm đi bồ ơi!",
                                "Heo tính thử rồi nè: đã tiêu " + current + ", nhịp " + burn + "/ngày sẽ vọt lên " + projected + " / " + budget + exceedPart + ". Mình siết nhẹ vài khoản không?"
                        );
                }
            }

            case WARNING: {
                String key = "forecast_warn_" + safeTone.name();
                switch (safeTone) {
                    case SAVAGE_ROAST:
                        return pickNoRepeat(key,
                                "Đã bay " + current + ", tốc độ " + burn + "/ngày sẽ cán mốc " + projected + " trên trần " + budget + ". Đứng sát mép vực rồi đó đại gia!",
                                "Chi " + current + " với nhịp " + burn + "/ngày là cuối tháng chạm ngưỡng " + projected + " / " + budget + " rồi nha. Thêm một pha chốt đơn nữa là lố trần!"
                        );
                    case FORMAL:
                        return pickNoRepeat(key,
                                "Lưu ý ngân sách: Hiện đã chi " + current + ", dự báo cuối tháng đạt " + projected + " (tiệm cận trần " + budget + "). Tốc độ hiện tại: " + burn + "/ngày.",
                                "Mức chi hiện tại là " + current + " (" + burn + "/ngày); dự báo cuối tháng khoảng " + projected + " trên tổng ngân sách " + budget + "."
                        );
                    case GENZ_PLAYFUL:
                    default:
                        return pickNoRepeat(key,
                                "Nhịp tiêu " + burn + "/ngày sẽ đưa cuối tháng lên tầm " + projected + " — sát nút trần " + budget + " rồi đó (đã chi " + current + "), canh chừng nha!",
                                "Sát vạch rồi nè bồ: đã chi " + current + ", cứ đều " + burn + "/ngày là cuối tháng tầm " + projected + " / " + budget + " đó!"
                        );
                }
            }

            case SAFE:
            default: {
                String key = "forecast_safe_" + safeTone.name();
                switch (safeTone) {
                    case SAVAGE_ROAST:
                        return pickNoRepeat(key,
                                "Tháng này mới tiêu " + current + " (" + burn + "/ngày), dự kiến chốt tháng " + projected + " — vẫn dưới trần " + budget + ". Giữ phong độ nhé, đừng quay xe phút chót!",
                                "Đỉnh nha chủ tịch: chi " + current + ", nhịp " + burn + "/ngày thì hết tháng mới tầm " + projected + " / " + budget + ". Dư tiền để dành rồi!"
                        );
                    case FORMAL:
                        return pickNoRepeat(key,
                                "Tiến độ chi tiêu ổn định: Đã chi " + current + ", tốc độ " + burn + "/ngày, dự báo cuối tháng đạt " + projected + " trên ngân sách " + budget + ".",
                                "Ngân sách tháng đang trong tầm kiểm soát: tổng chi hiện tại " + current + ", dự kiến kết thúc tháng ở mức " + projected + " / " + budget + "."
                        );
                    case GENZ_PLAYFUL:
                    default:
                        return pickNoRepeat(key,
                                "Ngon lành cành đào! Mới chi " + current + " (" + burn + "/ngày), dự báo cuối tháng tầm " + projected + " — nằm gọn trong ngân sách " + budget + " luôn!",
                                "Tháng này bồ kiểm soát ví xịn quá nè: mới tiêu " + current + ", dự kiến chốt tháng " + projected + " dưới trần " + budget + " luôn đó!"
                        );
                }
            }
        }
    }

    public String formatWalletHealth(PiggyTone tone, List<WalletModel> wallets, String symbol) {
        return formatWalletHealth(tone, wallets, symbol, 1.0);
    }

    public String formatWalletHealth(PiggyTone tone,
                                     List<WalletModel> wallets,
                                     String symbol,
                                     double vndPerUnit) {
        PiggyTone safeTone = safeTone(tone);
        if (wallets == null || wallets.isEmpty()) {
            return safeTone == PiggyTone.FORMAL
                    ? "Bạn chưa có ví nào đang hoạt động. Hãy tạo ví mới trong tab Ví tiền."
                    : "Chưa thấy chiếc ví nào luôn á bồ, qua tab Ví tạo một cái liền nha!";
        }

        double total = 0.0;
        WalletModel richest = wallets.get(0);
        for (WalletModel w : wallets) {
            total += w.getBalance();
            if (w.getBalance() > richest.getBalance()) {
                richest = w;
            }
        }
        String totalStr = formatAmount(total, symbol, vndPerUnit);
        String topStr = formatAmount(richest.getBalance(), symbol, vndPerUnit);
        String key = "wallet_" + safeTone.name();

        switch (safeTone) {
            case SAVAGE_ROAST:
                return pickNoRepeat(key,
                        "Tổng tài sản qua " + wallets.size() + " ví còn " + totalStr + "; ví rủng rỉnh nhất là " + richest.getName() + " (" + topStr + "). Tiêu nhẹ tay cho em nó còn thở!",
                        "Soi " + wallets.size() + " cái ví còn tổng cộng " + totalStr + ", gánh team là ví " + richest.getName() + " với " + topStr + ". Tính chia tiền đi chơi cuối tuần chưa?",
                        "Tình hình ngân khố: " + totalStr + " nằm rải qua " + wallets.size() + " ví, dày nhất là " + richest.getName() + " (" + topStr + "). Cấm tiêu hoang nha chủ tịch!"
                );
            case FORMAL:
                return pickNoRepeat(key,
                        "Tổng số dư hiện tại qua " + wallets.size() + " ví là " + totalStr + ". Ví có số dư cao nhất là " + richest.getName() + " (" + topStr + ").",
                        "Bạn đang quản lý " + wallets.size() + " ví với tổng số dư " + totalStr + "; lớn nhất là " + richest.getName() + " (" + topStr + ").",
                        "Số dư hợp nhất của " + wallets.size() + " ví hiện đạt " + totalStr + ", dẫn đầu bởi " + richest.getName() + " (" + topStr + ")."
                );
            case GENZ_PLAYFUL:
            default:
                return pickNoRepeat(key,
                        "Tổng cộng " + wallets.size() + " ví của bồ còn " + totalStr + " nha! Ví căng đét nhất là " + richest.getName() + " (" + topStr + ").",
                        "Các ví vẫn đang thở tốt nè: tổng " + totalStr + " qua " + wallets.size() + " ví, dẫn đầu là " + richest.getName() + " với " + topStr + "! Bồ có định để dành thêm vào đâu không?",
                        "Heo vừa kiểm kho giúp bồ: " + wallets.size() + " ví còn tổng " + totalStr + ", trong đó " + richest.getName() + " giữ " + topStr + " nha!"
                );
        }
    }

    public String formatStreakAdvice(PiggyTone tone,
                                     int streakDays,
                                     int totalSafeDays,
                                     double todaySpent,
                                     double dailyLimit,
                                     String symbol) {
        return formatStreakAdvice(tone, streakDays, totalSafeDays, todaySpent, dailyLimit, symbol, 1.0);
    }

    public String formatStreakAdvice(PiggyTone tone,
                                     int streakDays,
                                     int totalSafeDays,
                                     double todaySpent,
                                     double dailyLimit,
                                     String symbol,
                                     double vndPerUnit) {
        PiggyTone safeTone = safeTone(tone);
        double remaining = Math.max(0.0, dailyLimit - todaySpent);
        String remStr = formatAmount(remaining, symbol, vndPerUnit);
        String spentStr = formatAmount(todaySpent, symbol, vndPerUnit);
        String limitStr = formatAmount(dailyLimit, symbol, vndPerUnit);
        String key = "streak_" + safeTone.name();

        switch (safeTone) {
            case SAVAGE_ROAST:
                return pickNoRepeat(key,
                        "Đang giữ chuỗi " + streakDays + " ngày (tổng " + totalSafeDays + " ngày đạt chuẩn). Hôm nay mới bay " + spentStr + " / " + limitStr + ", còn " + remStr + " — đừng vì ly trà sữa mà bay luôn công sức nha chủ tịch!",
                        "Streak " + streakDays + " ngày rồi đấy (" + totalSafeDays + " ngày an toàn). Nay tiêu " + spentStr + " / " + limitStr + ", còn đúng " + remStr + " để không bị reset về 0!",
                        "Chủ tịch đang có chuỗi " + streakDays + " ngày liên tục — giữ dưới ngưỡng " + limitStr + " (còn " + remStr + ") tới nửa đêm để Heo mau tiến hóa nha!"
                );
            case FORMAL:
                return pickNoRepeat(key,
                        "Bạn đang có chuỗi " + streakDays + " ngày liên tiếp và tổng " + totalSafeDays + " ngày đạt chuẩn. Hôm nay đã chi " + spentStr + " / " + limitStr + " (còn " + remStr + " để giữ vững Streak).",
                        "Thống kê Streak: " + streakDays + " ngày liên tiếp (" + totalSafeDays + " ngày an toàn). Ngân sách còn lại hôm nay là " + remStr + " trong tổng " + limitStr + "."
                );
            case GENZ_PLAYFUL:
            default:
                return pickNoRepeat(key,
                        "Đỉnh chóp! Bồ đang có Streak " + streakDays + " ngày (tổng " + totalSafeDays + " ngày đạt chuẩn). Hôm nay tiêu " + spentStr + " / " + limitStr + ", giữ dưới ngưỡng thêm " + remStr + " để Heo mau tiến hóa nha!",
                        "Chuỗi " + streakDays + " ngày đẹp như mơ luôn bồ ơi (" + totalSafeDays + " ngày đạt chuẩn)! Hôm nay mới hết " + spentStr + ", còn dư " + remStr + " để giữ vững phong độ nè!",
                        "Mẹo nhỏ giữ Streak " + streakDays + " ngày: ráng giữ mức chi hôm nay không vượt " + limitStr + " (hiện còn " + remStr + ") nha bồ!"
                );
        }
    }

    public String formatTimeAwareGreeting(PiggyTone tone,
                                          int hourOfDay,
                                          double todaySpent,
                                          double dailyLimit,
                                          int streakDays,
                                          String symbol,
                                          double vndPerUnit) {
        PiggyTone safeTone = safeTone(tone);
        String spent = formatAmount(todaySpent, symbol, vndPerUnit);
        String limit = formatAmount(dailyLimit, symbol, vndPerUnit);

        if (hourOfDay >= 0 && hourOfDay < 5) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Cú đêm thức khuya làm gì đấy chủ tịch? Hôm nay đang ghi nhận " + spent + " / " + limit + " — đừng lướt app mua đồ giờ này nha!";
                case FORMAL:
                    return "Chào buổi khuya! Hôm nay bạn đã chi " + spent + " / " + limit + " (Streak " + streakDays + " ngày). Bạn cần mình hỗ trợ gì không?";
                case GENZ_PLAYFUL:
                default:
                    return "Ơ kìa cú đêm chưa ngủ hả bồ? Hôm nay mới chi " + spent + " / " + limit + " thôi — tâm sự chút hay kiểm tra ví trước khi ngủ nha! 🌙🐷";
            }
        }
        if (hourOfDay < 11) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Chào buổi sáng chủ tịch! Hôm nay ví mới tiêu " + spent + " / " + limit + " (Streak " + streakDays + " ngày). Cần hỏi gì cứ quăng xuống đây!";
                case FORMAL:
                    return "Chào buổi sáng! Hôm nay bạn đã chi " + spent + " / " + limit + " với chuỗi Streak " + streakDays + " ngày. Bạn muốn xem thông tin tài chính hay trò chuyện gì?";
                case GENZ_PLAYFUL:
                default:
                    return "Chào buổi sáng bồ ơi! Hôm nay mới chi " + spent + " / " + limit + ", Streak " + streakDays + " ngày vẫn cháy lắm. Sáng nay ăn gì hay tám chuyện với Heo nha! ☀️🐷";
            }
        }
        if (hourOfDay < 14) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Giờ cơm trưa rồi đại gia! Mới hết " + spent + " / " + limit + " thôi — trưa nay định tự thưởng món gì sang chảnh không?";
                case FORMAL:
                    return "Chào buổi trưa! Chi tiêu hôm nay hiện là " + spent + " / " + limit + ". Bạn cần gợi ý ăn uống hay kiểm tra ngân sách không?";
                case GENZ_PLAYFUL:
                default:
                    return "Nghỉ trưa thôi bồ ơi! Hôm nay mới tiêu " + spent + " / " + limit + ", Streak " + streakDays + " ngày. Chưa biết trưa nay ăn gì thì hỏi Heo gợi ý cho nè! 🍜";
            }
        }
        if (hourOfDay < 18) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Chiều tà rồi chủ tịch, mới bay " + spent + " / " + limit + ". Coi chừng đồng nghiệp rủ trà sữa chiều nay làm bay Streak nha!";
                case FORMAL:
                    return "Chào buổi chiều! Hôm nay bạn đã chi " + spent + " / " + limit + " (Streak " + streakDays + " ngày). Mình sẵn sàng hỗ trợ bạn.";
                case GENZ_PLAYFUL:
                default:
                    return "Chào buổi chiều nè bồ! Hôm nay tiêu " + spent + " / " + limit + " rồi, chiều nay có thèm trà sữa hay cần xả stress deadline không kể Heo nghe với!";
            }
        }
        switch (safeTone) {
            case SAVAGE_ROAST:
                return "Chào buổi tối chủ tịch! Chốt ngày tới giờ đang ở mức " + spent + " / " + limit + " (Streak " + streakDays + " ngày). Tối nay định nằm im giữ ví hay đi kèo nào?";
            case FORMAL:
                return "Chào buổi tối! Hôm nay bạn đã chi " + spent + " / " + limit + " (Streak " + streakDays + " ngày). Bạn cần tổng kết ngày hay trò chuyện cùng mình?";
            case GENZ_PLAYFUL:
            default:
                return "Buổi tối chill nha bồ! Hôm nay bồ đã chi " + spent + " / " + limit + ", Streak " + streakDays + " ngày. Kể Heo nghe hôm nay thế nào hoặc soi nhanh ví nha! ✨🐷";
        }
    }

    public String formatOfflineFallback(PiggyTone tone) {
        PiggyTone safeTone = safeTone(tone);
        switch (safeTone) {
            case SAVAGE_ROAST:
                return pickNoRepeat("fallback_savage",
                        "Khoản này hơi ngoài sổ sách rồi chủ tịch (hoặc mạng đang dỗi không gọi được Gemini). Hỏi tui về chi hôm nay, dự báo tháng, bất thường, ký gửi hay tâm sự chuyện ăn uống đi!",
                        "Mạng đang tắt hoặc câu này lạ quá Heo chưa bắt sóng kịp, chủ tịch thử hỏi tui 'có nên mua 150k không' hay 'hôm nay tiêu bao nhiêu' nhé!"
                );
            case FORMAL:
                return pickNoRepeat("fallback_formal",
                        "Hiện chưa kết nối được Gemini Cloud. Bạn vẫn có thể hỏi về chi tiêu hôm nay, dự báo cuối tháng, cảnh báo bất thường, số dư ví, ký gửi hoặc xin gợi ý mua sắm, ăn uống.",
                        "Mình chưa nhận được phản hồi từ Gemini Cloud lúc này. Bạn có thể thử kiểm tra lại mạng hoặc hỏi các mục tài chính nhanh."
                );
            case GENZ_PLAYFUL:
            default:
                return pickNoRepeat("fallback_genz",
                        "Câu này đang cần Gemini mà sóng mạng đi vắng mất rồi bồ ơi! Nhưng hỏi 'hôm nay tiêu bao nhiêu', 'ai đang nợ tui', 'có nên mua 150k không' hay 'tối nay ăn gì' thì Heo cân tức thì luôn!",
                        "Heo chưa nối được Gemini để chém sâu câu này vì mạng hơi chập chờn. Hỏi Heo chi hôm nay, dự báo cuối tháng, ký gửi hay tám chuyện ăn uống thì không cần mạng vẫn cân tất nha!"
                );
        }
    }

    public String formatGeminiErrorFallback(PiggyTone tone, String errorCode) {
        PiggyTone safeTone = safeTone(tone);
        if ("GEMINI_NOT_CONFIGURED".equals(errorCode)) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Chủ tịch chưa dán GEMINI_API_KEY vào local.properties nên Heo chưa gọi được Gemini Cloud đâu! Điền key rồi build lại giúp tui, còn hỏi số liệu ví, ký gửi hay 'tiêu thêm 10k' thì tui xử offline cân tất!";
                case FORMAL:
                    return "Ứng dụng chưa được cấu hình GEMINI_API_KEY trong ExpenseTrackerApp/local.properties nên chưa thể gọi Gemini Cloud. Bạn vẫn có thể hỏi chi tiêu hôm nay, dự báo tháng, ký gửi, số dư ví hoặc cân nhắc mua sắm ngay lập tức.";
                case GENZ_PLAYFUL:
                default:
                    return "Á à app này chưa dán GEMINI_API_KEY vào ExpenseTrackerApp/local.properties nè bồ! Dán key xong build lại là Heo tán gẫu không giới hạn; còn soi ví, ký gửi, 'tiêu thêm 10k' hay 'tối nay ăn gì' thì lúc nào cũng chạy ngon lành nha!";
            }
        }
        if ("HTTP_401".equals(errorCode) || "HTTP_403".equals(errorCode)) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "GEMINI_API_KEY đang bị từ chối quyền truy cập (" + errorCode + ") đó chủ tịch! Check lại key trên Google AI Studio giúp tui nha.";
                case FORMAL:
                    return "GEMINI_API_KEY không hợp lệ hoặc bị hạn chế quyền (" + errorCode + "). Bạn vui lòng kiểm tra lại key trong local.properties.";
                case GENZ_PLAYFUL:
                default:
                    return "Hic GEMINI_API_KEY đang bị từ chối (" + errorCode + ") rồi bồ ơi, kiểm tra lại key giúp Heo với! Các câu hỏi số liệu & ví vẫn chạy bình thường nha.";
            }
        }
        if ("HTTP_429".equals(errorCode)) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Gemini Cloud đang báo quá tải lượt gọi miễn phí (429) rồi đại gia, đợi xíu hỏi lại nha! Còn soi số liệu ví hay ký gửi thì hỏi tui luôn không cần chờ.";
                case FORMAL:
                    return "Gemini Cloud đang tạm giới hạn tần suất (HTTP 429). Vui lòng thử lại sau ít phút; các tính năng tra cứu số liệu và ký gửi nội bộ vẫn hoạt động bình thường.";
                case GENZ_PLAYFUL:
                default:
                    return "Úi Gemini đang quá tải nhẹ (HTTP 429), bồ đợi tầm một phút nhắn lại nha! Trong lúc chờ cứ hỏi Heo số liệu hôm nay, ký gửi hoặc ăn gì tối nay nè.";
            }
        }
        if ("HTTP_503".equals(errorCode)) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Server Gemini đang kẹt xe giờ cao điểm (503) rồi chủ tịch ơi, chứ không phải tại Wi-Fi đâu! Đợi vài giây nhắn lại, hoặc hỏi số liệu ví & ký gửi tui trả lời liền.";
                case FORMAL:
                    return "Máy chủ Gemini Cloud đang quá tải tạm thời (HTTP 503). Bạn vui lòng thử gửi lại sau vài giây; các tính năng tra cứu chi tiêu, ký gửi và cân nhắc ngân sách tại máy vẫn sẵn sàng.";
                case GENZ_PLAYFUL:
                default:
                    return "Server Gemini đang hơi nghẽn nhẹ (HTTP 503) chứ không phải mất mạng đâu bồ ơi! Đợi vài giây nhắn lại, hoặc hỏi Heo 'hôm nay tiêu bao nhiêu', 'ai đang nợ tui' là có ngay nha!";
            }
        }
        return formatOfflineFallback(safeTone);
    }

    public String formatLoansSummary(PiggyTone tone,
                                     List<LoanModel> loans,
                                     long nowMillis,
                                     String symbol,
                                     double vndPerUnit) {
        PiggyTone safeTone = safeTone(tone);
        double openLendTotal = 0.0;
        int openLendCount = 0;
        int overdueCount = 0;
        double openBorrowTotal = 0.0;
        int openBorrowCount = 0;
        StringBuilder topNames = new StringBuilder();
        int shownNames = 0;

        if (loans != null) {
            for (LoanModel loan : loans) {
                if (loan == null || loan.isDeleted() || loan.getStatus() != LoanStatus.OPEN) {
                    continue;
                }
                double remaining = loan.getRemainingAmount();
                if (remaining <= 0.0) {
                    continue;
                }
                boolean isLend = loan.getType() == LoanType.LEND;
                if (isLend) {
                    openLendCount++;
                    openLendTotal += remaining;
                    if (loan.isOverdue(nowMillis)) {
                        overdueCount++;
                    }
                } else {
                    openBorrowCount++;
                    openBorrowTotal += remaining;
                }
                if (shownNames < 3) {
                    if (shownNames > 0) {
                        topNames.append(", ");
                    }
                    String name = (loan.getCounterpartyName() != null && !loan.getCounterpartyName().trim().isEmpty())
                            ? loan.getCounterpartyName().trim()
                            : "Bạn";
                    topNames.append(name)
                            .append(" (")
                            .append(isLend ? "nợ bạn " : "bạn mượn ")
                            .append(formatAmount(remaining, symbol, vndPerUnit));
                    if (isLend && loan.isOverdue(nowMillis)) {
                        topNames.append(" - quá hạn ").append(loan.getOverdueDays(nowMillis)).append(" ngày");
                    }
                    topNames.append(")");
                    shownNames++;
                }
            }
        }

        if (openLendCount == 0 && openBorrowCount == 0) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    return "Sổ Ký gửi đang sạch bong kin kít: không ai nợ chủ tịch đồng nào, và chủ tịch cũng chẳng nợ ai! Sống quá thanh thản.";
                case FORMAL:
                    return "Hiện bạn không có khoản Ký gửi (cho mượn hoặc đi mượn) nào đang mở.";
                case GENZ_PLAYFUL:
                default:
                    return "Sổ Ký gửi đang trống trơn luôn bồ ơi: không ai nợ bồ mà bồ cũng chẳng nợ ai hết á!";
            }
        }

        String lendStr = formatAmount(openLendTotal, symbol, vndPerUnit);
        String borrowStr = formatAmount(openBorrowTotal, symbol, vndPerUnit);
        String detailText = topNames.toString();

        switch (safeTone) {
            case SAVAGE_ROAST:
                return "Soi sổ Ký gửi của chủ tịch nè: đang cho mượn " + lendStr + " (" + openLendCount
                        + " khoản, quá hạn " + overdueCount + "), đang đi mượn " + borrowStr + " (" + openBorrowCount
                        + " khoản). Nổi bật: " + detailText + " — lo gửi tín hiệu vũ trụ đòi sớm đi kẻo quên!";
            case FORMAL:
                return "Tổng hợp Ký gửi đang mở: Cho mượn " + lendStr + " (" + openLendCount
                        + " khoản, " + overdueCount + " khoản quá hạn); Đang mượn " + borrowStr + " (" + openBorrowCount
                        + " khoản). Chi tiết: " + detailText + ".";
            case GENZ_PLAYFUL:
            default:
                return "Heo check sổ Ký gửi giúp bồ nè: đang cho mượn " + lendStr + " (" + openLendCount
                        + " khoản, " + overdueCount + " quá hạn) và đang mượn " + borrowStr + " (" + openBorrowCount
                        + " khoản). Cụ thể: " + detailText + "!";
        }
    }

    public String formatMoodSpeech(PiggyTone tone, String moodKey, int variantIndex) {
        PiggyTone safeTone = safeTone(tone);
        String safeMood = moodKey != null ? moodKey.toUpperCase(Locale.ROOT) : "HAPPY";
        String[] choices;
        if ("SAD".equals(safeMood)) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    choices = new String[]{
                            "Vượt hạn mức ngày mất rồi chủ tịch ơi, ví đang thở oxy rồi kìa!",
                            "Quẹt bất chấp trần luôn hả đại gia? Mai làm lại giùm tui nha!"
                    };
                    break;
                case FORMAL:
                    choices = new String[]{
                            "Chi tiêu hôm nay đã vượt hạn mức ngày. Hãy xem lại lịch sử để cân đối cho ngày mai.",
                            "Ngân sách ngày đã bị vượt ngưỡng. Đề xuất tạm dừng các khoản chi chưa cấp thiết."
                    };
                    break;
                case GENZ_PLAYFUL:
                default:
                    choices = new String[]{
                            "Hu hu... Hôm nay lố hạn mức ngày mất rồi, Heo đói meo luôn!",
                            "Vung tay hơi mạnh rồi bồ ơi! Mai mình cùng gỡ lại chuỗi Streak nha!"
                    };
            }
        } else if ("WORRIED".equals(safeMood)) {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    choices = new String[]{
                            "Tiêu hơn 80% hạn mức rồi đó đại gia, tém tém cái tay lại nha!",
                            "Sát nút đứt Streak rồi kìa chủ tịch, đừng để chốt đơn phút cuối!"
                    };
                    break;
                case FORMAL:
                    choices = new String[]{
                            "Bạn đã sử dụng hơn 80% hạn mức ngày. Hãy cân nhắc trước các khoản chi tiếp theo.",
                            "Ngân sách ngày sắp chạm ngưỡng. Chỉ còn một khoảng nhỏ để giữ vững chuỗi Streak."
                    };
                    break;
                case GENZ_PLAYFUL:
                default:
                    choices = new String[]{
                            "Ối! Hôm nay tiêu hơn 80% hạn mức rồi, phanh lại chút bồ ơi!",
                            "Cẩn thận nha! Sắp chạm trần rồi đó, đừng để đứt Streak uổng lắm!"
                    };
            }
        } else {
            switch (safeTone) {
                case SAVAGE_ROAST:
                    choices = new String[]{
                            "Nay đại gia giữ ví chuẩn bài phết! Tiếp tục phát huy nha!",
                            "Hôm nay ngoan ngoãn dưới trần, Heo tui duyệt cho 10 điểm!"
                    };
                    break;
                case FORMAL:
                    choices = new String[]{
                            "Chi tiêu hôm nay đang nằm trong vùng an toàn. Hãy duy trì thói quen tốt này!",
                            "Chuỗi ngày đạt chuẩn của bạn đang tiến triển rất ổn định."
                    };
                    break;
                case GENZ_PLAYFUL:
                default:
                    choices = new String[]{
                            "Tuyệt vời! Bồ vẫn còn dư dả hạn mức ngày, cứ thế phát huy nhé!",
                            "Giữ vững chuỗi Streak này để Heo sớm lên cấp Hoàng Gia nha!"
                    };
            }
        }
        int safeIdx = Math.floorMod(variantIndex, choices.length);
        return choices[safeIdx];
    }

    /**
     * System prompt for multi-turn Gemini companion chats: prioritizes empathy first, weaves
     * real financial figures naturally only when relevant, and replies like a 2-4 sentence Messenger chat.
     */
    public String buildCloudSystemPrompt(PiggyTone tone, String financialContext) {
        PiggyTone safeTone = safeTone(tone);
        String personaRule;
        switch (safeTone) {
            case SAVAGE_ROAST:
                personaRule = "Bạn là Heo Đất bạn thân tính cách 'khẩu xà tâm phật', hài hước cà khịa duyên dáng, xưng 'tui/Heo' và gọi người dùng là 'chủ tịch/đại gia', tuyệt đối KHÔNG tục tĩu hay xúc phạm nặng.";
                break;
            case FORMAL:
                personaRule = "Bạn là Trợ lý tài chính Heo Tiết Kiệm lịch sự, tinh tế và gần gũi, tự xưng 'mình' và gọi người dùng là 'bạn'.";
                break;
            case GENZ_PLAYFUL:
            default:
                personaRule = "Bạn là Heo Tiết Kiệm bạn thân đồng hành kiểu GenZ sinh viên Việt Nam, ấm áp và hóm hỉnh, xưng 'Heo/tui' và gọi người dùng là 'bồ'.";
                break;
        }
        return personaRule
                + "\nQuy tắc trò chuyện bắt buộc:\n"
                + "1. ĐỌC CẢM XÚC TRƯỚC, NHẮC TIỀN SAU: Nếu người dùng than mệt, buồn, áp lực deadline hay tâm sự chuyện đời thường, hãy ưu tiên lắng nghe, đồng cảm và cổ vũ tự nhiên — KHÔNG tự ý xả bảng số liệu chi tiêu khi họ không hỏi.\n"
                + "2. LỒNG SỐ LIỆU THẬT KHI LIÊN QUAN: Chỉ khi người dùng hỏi ý kiến mua sắm, ăn uống, giải trí, than hết tiền hoặc hỏi tài chính, mới khéo léo gắn số liệu thật dưới đây (tuyệt đối không bịa số).\n"
                + "3. NHỊP NHẮN MESSENGER: Trả lời ngắn gọn 2-4 câu tự nhiên bằng tiếng Việt (tránh gạch đầu dòng khô cứng), có thể kết câu bằng 1 câu hỏi gợi mở nhẹ để giữ mạch trò chuyện.\n"
                + "Số liệu thực tế hiện tại của người dùng: "
                + (financialContext != null ? financialContext : "");
    }

    synchronized String pickNoRepeat(String key, String... options) {
        if (options == null || options.length == 0) {
            return "";
        }
        if (options.length == 1) {
            return options[0];
        }
        int chosen = random.nextInt(options.length);
        Integer prev = lastPickedByKey.get(key);
        if (prev != null && prev == chosen) {
            chosen = (chosen + 1) % options.length;
        }
        lastPickedByKey.put(key, chosen);
        return options[chosen];
    }

    private static PiggyTone safeTone(PiggyTone tone) {
        return tone != null ? tone : PiggyTone.GENZ_PLAYFUL;
    }
}
