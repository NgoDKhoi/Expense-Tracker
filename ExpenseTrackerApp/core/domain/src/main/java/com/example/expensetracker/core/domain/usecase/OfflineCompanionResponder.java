package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.model.PiggyTone;
import com.example.expensetracker.core.domain.usecase.ConversationalQueryDetector.ConversationType;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.inject.Inject;

/**
 * Pure Java offline companion responder covering 6 small-talk categories across 3 PiggyTones,
 * with real budget/balance awareness for purchase and meal decisions when Gemini is offline or disabled.
 */
public class OfflineCompanionResponder {

    private static final double DEFAULT_FALLBACK_USD_RATE = 25_831.0;

    private static final Pattern PREFIX_CURRENCY = Pattern.compile("(?:[$€]|usd|eur)\\s*(\\d+(?:[.,]\\d+)?)", Pattern.CASE_INSENSITIVE);
    private static final Pattern SUFFIX_CURRENCY = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(?:[$€]|usd|eur)", Pattern.CASE_INSENSITIVE);
    private static final Pattern MILLION_DECIMAL = Pattern.compile("(?:^|\\s)(\\d+[.,]\\d+)\\s*(?:tr|triệu|trieu|cu|củ|chai)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern MILLION_SPLIT = Pattern.compile("(?:^|\\s)(\\d+)\\s*(?:tr|triệu|trieu|cu|củ|chai)\\s*(\\d{1,2})?", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern HUNDRED_K_UNIT = Pattern.compile("(?:^|\\s)(\\d+(?:[.,]\\d+)?)\\s*(?:xị|xi|lít|lit)(?=\\s|$|[?!.,])", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern THOUSAND_UNIT = Pattern.compile("(\\d+(?:[.,]\\d+)?)\\s*(?:k|nghìn|nghin|ngàn|ngan|cành|canh)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private static final Pattern PLAIN_NUMBER = Pattern.compile("\\b(\\d{1,3}(?:[.,]\\d{3})+|\\d{5,9})\\b");

    private final PiggyPersonaFormatter formatter;

    @Inject
    public OfflineCompanionResponder(PiggyPersonaFormatter formatter) {
        this.formatter = formatter != null ? formatter : new PiggyPersonaFormatter();
    }

    public String respond(ConversationType type,
                          PiggyTone tone,
                          String rawQuery,
                          int hourOfDay,
                          double todaySpentVnd,
                          double dailyLimitVnd,
                          double totalWalletBalanceVnd,
                          String currencySymbol,
                          double vndPerUnit) {
        PiggyTone safeTone = tone != null ? tone : PiggyTone.GENZ_PLAYFUL;
        ConversationType safeType = type != null ? type : ConversationType.GENERAL_CHAT;
        switch (safeType) {
            case GREETING:
                return replyGreeting(safeTone, hourOfDay);
            case GRATITUDE_PRAISE:
                return replyGratitude(safeTone);
            case EMOTIONAL_SUPPORT:
                return replyEmotionalSupport(safeTone);
            case PURCHASE_DECISION:
                return replyPurchaseDecision(
                        safeTone, rawQuery, todaySpentVnd, dailyLimitVnd, totalWalletBalanceVnd, currencySymbol, vndPerUnit
                );
            case FOOD_LEISURE_SUGGEST:
                return replyFoodLeisure(safeTone, todaySpentVnd, dailyLimitVnd, currencySymbol, vndPerUnit);
            case GENERAL_CHAT:
            case NONE:
            default:
                return formatter.formatOfflineFallback(safeTone);
        }
    }

    /**
     * Extracts an approximate VND amount from colloquial Vietnamese or foreign-currency expressions
     * (e.g. "50k", "1tr2", "1.5 triệu", "500.000", "$20"). Returns null if no amount is detected.
     */
    public static Double extractAmountVnd(String rawQuery, double vndPerUnit) {
        if (rawQuery == null || rawQuery.trim().isEmpty()) {
            return null;
        }
        String text = rawQuery.trim();
        double rate = vndPerUnit > 1.0 ? vndPerUnit : DEFAULT_FALLBACK_USD_RATE;

        Matcher mPrefixFx = PREFIX_CURRENCY.matcher(text);
        if (mPrefixFx.find()) {
            return parseFlexibleNumber(mPrefixFx.group(1)) * rate;
        }
        Matcher mSuffixFx = SUFFIX_CURRENCY.matcher(text);
        if (mSuffixFx.find()) {
            return parseFlexibleNumber(mSuffixFx.group(1)) * rate;
        }

        Matcher mMilDec = MILLION_DECIMAL.matcher(text);
        if (mMilDec.find()) {
            return parseFlexibleNumber(mMilDec.group(1)) * 1_000_000.0;
        }

        Matcher mMilSplit = MILLION_SPLIT.matcher(text);
        if (mMilSplit.find()) {
            double whole = Double.parseDouble(mMilSplit.group(1)) * 1_000_000.0;
            String fracStr = mMilSplit.group(2);
            if (fracStr != null && !fracStr.isEmpty()) {
                double frac = fracStr.length() == 1
                        ? Double.parseDouble(fracStr) * 100_000.0
                        : Double.parseDouble(fracStr) * 10_000.0;
                whole += frac;
            }
            return whole;
        }

        Matcher mHundredK = HUNDRED_K_UNIT.matcher(text);
        if (mHundredK.find()) {
            return parseFlexibleNumber(mHundredK.group(1)) * 100_000.0;
        }

        Matcher mThousand = THOUSAND_UNIT.matcher(text);
        if (mThousand.find()) {
            return parseFlexibleNumber(mThousand.group(1)) * 1_000.0;
        }

        Matcher mPlain = PLAIN_NUMBER.matcher(text);
        if (mPlain.find()) {
            String digitsOnly = mPlain.group(1).replace(".", "").replace(",", "");
            try {
                return Double.parseDouble(digitsOnly);
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private String replyGreeting(PiggyTone tone, int hourOfDay) {
        String timeTag;
        if (hourOfDay >= 0 && hourOfDay < 5) {
            timeTag = "Khuya";
        } else if (hourOfDay < 11) {
            timeTag = "Sáng";
        } else if (hourOfDay < 14) {
            timeTag = "Trưa";
        } else if (hourOfDay < 18) {
            timeTag = "Chiều";
        } else {
            timeTag = "Tối";
        }

        String key = "comp_greet_" + tone.name();
        switch (tone) {
            case SAVAGE_ROAST:
                return formatter.pickNoRepeat(key,
                        timeTag + " rồi đó chủ tịch! Cần tui soi ví hay đang tính vung tay khoản nào đây?",
                        "Chào đại gia! Đừng nói mở app giờ này để xin phép chốt đơn thêm nha?",
                        "Ủa chào sếp! Nay tâm trạng sao, muốn tui kiểm tra ví hay cà khịa cho tỉnh ngủ nè?"
                );
            case FORMAL:
                return formatter.pickNoRepeat(key,
                        "Chào bạn! Mình là Heo Tiết Kiệm. Hôm nay bạn muốn kiểm tra ngân sách hay trò chuyện về kế hoạch chi tiêu?",
                        "Xin chào! Mình luôn sẵn sàng lắng nghe và hỗ trợ bạn theo dõi chi tiêu trong ngày hôm nay.",
                        "Rất vui được gặp bạn! Bạn cần xem báo cáo nhanh, gợi ý ăn uống hay lời khuyên mua sắm?"
                );
            case GENZ_PLAYFUL:
            default:
                return formatter.pickNoRepeat(key,
                        timeTag + " vui vẻ nha bồ! Nay công việc học hành ổn không, kể Heo nghe với nào?",
                        "Hello bồ yêu! Heo lúc nào cũng trực sẵn ở đây nè — nay muốn soi ví hay tám chuyện chill chill?",
                        "Ủn ỉn chào bồ! Có kèo gì vui hay đang phân vân chốt đơn gì thì tâm sự với Heo liền nha!"
                );
        }
    }

    private String replyGratitude(PiggyTone tone) {
        String key = "comp_thanks_" + tone.name();
        switch (tone) {
            case SAVAGE_ROAST:
                return formatter.pickNoRepeat(key,
                        "Khách sáo hoài chủ tịch ơi! Giữ được tiền trong ví cho chủ tịch là tui vui rồi.",
                        "Khen tui hoài tui phổng mũi nổ luôn đó nha! Đừng quên tối nay vẫn phải giữ hạn mức đấy.",
                        "Không có chi đâu đại gia, công việc của Heo mà — nhớ đều tay ghi chi tiêu giùm tui là được!"
                );
            case FORMAL:
                return formatter.pickNoRepeat(key,
                        "Không có gì đâu bạn! Mình rất vui khi giúp bạn quản lý tài chính hiệu quả hơn.",
                        "Cảm ơn bạn đã tin tưởng đồng hành cùng Heo Tiết Kiệm. Khi nào cần hỗ trợ cứ nhắn mình nhé!",
                        "Rất hân hạnh được đồng hành cùng bạn trong hành trình tiết kiệm mỗi ngày."
                );
            case GENZ_PLAYFUL:
            default:
                return formatter.pickNoRepeat(key,
                        "Hihi ngại quá đi! Bồ giữ ví khỏe là Heo cũng vui lây luôn đó, cần gì cứ gọi tui nha!",
                        "Ái chà được khen kìa! Không có chi đâu bồ ơi, mình cùng nhau cày Streak dài dài nha!",
                        "Thương bồ nhất luôn! Có chuyện gì vui buồn hay phân vân tiêu tiền cứ nhắn Heo tiếp nhé."
                );
        }
    }

    private String replyEmotionalSupport(PiggyTone tone) {
        String key = "comp_emo_" + tone.name();
        switch (tone) {
            case SAVAGE_ROAST:
                return formatter.pickNoRepeat(key,
                        "Thở sâu cái nào chủ tịch! Deadline hay chuyện gì làm sếp mệt thì cứ làm ngụm nước mát rồi xử từng chút một — nay tui tạm tha không khịa ví sếp đâu!",
                        "Ủa ai làm đại gia buồn đấy? Tạm gác việc qua một bên nghỉ tay 15 phút đi nha, sức khỏe quan trọng hơn tiền bạc gấp trăm lần.",
                        "Đừng nản nha sếp ơi, ngày nào rồi cũng qua thôi! Tối nay ăn nhẹ món gì ấm bụng rồi ngủ một giấc cho lại sức."
                );
            case FORMAL:
                return formatter.pickNoRepeat(key,
                        "Nghe bạn chia sẻ mình thấy rất đồng cảm. Những lúc áp lực như vậy, bạn hãy tạm nghỉ ngơi một chút, uống nước và ngủ đủ giấc nhé.",
                        "Không sao đâu bạn, ai cũng có lúc thấy mệt mỏi. Hãy cho bản thân một khoảng lặng thư giãn ngắn trước khi tiếp tục nhé.",
                        "Mình ở đây lắng nghe bạn nè. Bạn cứ bình tĩnh tháo gỡ từng việc nhỏ, sức khỏe tinh thần của bạn luôn là ưu tiên hàng đầu."
                );
            case GENZ_PLAYFUL:
            default:
                return formatter.pickNoRepeat(key,
                        "Ôm bồ một cái thiệt chặt nè! Bữa nay vất vả quá rồi, tạm buông điện thoại xuống hít sâu vài nhịp rồi làm ly nước ấm cho đỡ căng nha.",
                        "Thương bồ quá trời ơi... Mọi chuyện rối cỡ nào rồi cũng gỡ được từng nút thôi. Nay cho phép bản thân lười một chút xíu nha!",
                        "Deadline hay áp lực làm bồ tụt mood hả? Kể tiếp Heo nghe đỡ nè, đừng gồng một mình nha bồ!"
                );
        }
    }

    private String replyPurchaseDecision(PiggyTone tone,
                                         String rawQuery,
                                         double todaySpentVnd,
                                         double dailyLimitVnd,
                                         double totalWalletBalanceVnd,
                                         String symbol,
                                         double vndPerUnit) {
        Double extractedVnd = extractAmountVnd(rawQuery, vndPerUnit);
        double remainingDaily = dailyLimitVnd - todaySpentVnd;
        String remStr = PiggyPersonaFormatter.formatAmount(Math.max(0.0, remainingDaily), symbol, vndPerUnit);
        String walletStr = PiggyPersonaFormatter.formatAmount(Math.max(0.0, totalWalletBalanceVnd), symbol, vndPerUnit);

        if (extractedVnd == null || extractedVnd <= 0) {
            String key = "comp_buy_nodata_" + tone.name();
            switch (tone) {
                case SAVAGE_ROAST:
                    return formatter.pickNoRepeat(key,
                            "Chưa thấy giá nhiêu nên tui hơi rén nha chủ tịch! Hiện hôm nay còn " + remStr + " trong hạn mức và tổng ví còn " + walletStr + " — món đó có thật sự cần trong tuần này không?",
                            "Nói thử giá bao nhiêu tui cân đo cho đại gia! Nhớ hôm nay chỉ còn " + remStr + " hạn mức an toàn thôi đó."
                    );
                case FORMAL:
                    return formatter.pickNoRepeat(key,
                            "Để cân nhắc chính xác hơn, bạn cho mình biết mức giá dự kiến nhé. Hiện hạn mức ngày của bạn còn " + remStr + " (tổng ví: " + walletStr + ").",
                            "Hôm nay bạn còn " + remStr + " trong hạn mức ngày. Nếu món đồ thực sự cần thiết và nằm gọn trong ngưỡng này thì bạn có thể cân nhắc."
                    );
                case GENZ_PLAYFUL:
                default:
                    return formatter.pickNoRepeat(key,
                            "Món này giá nhiêu vậy bồ ơi? Bật mí nhẹ là hôm nay hạn mức còn " + remStr + " (tổng ví " + walletStr + ") — nếu dùng hằng ngày thật thì duyệt, còn bốc đồng thì để mai tính tiếp nha!",
                            "Heo soi giúp nè: hôm nay bồ còn " + remStr + " để giữ Streak. Bồ thử nhắn kèm giá tiền (VD: 150k) để Heo tính chuẩn hơn nha!"
                    );
            }
        }

        String priceStr = PiggyPersonaFormatter.formatAmount(extractedVnd, symbol, vndPerUnit);
        if (remainingDaily <= 0.0) {
            double newTotalVnd = todaySpentVnd + extractedVnd;
            double overVnd = Math.max(0.0, newTotalVnd - dailyLimitVnd);
            String newTotalStr = PiggyPersonaFormatter.formatAmount(newTotalVnd, symbol, vndPerUnit);
            String overStr = PiggyPersonaFormatter.formatAmount(overVnd, symbol, vndPerUnit);
            String limitStr = PiggyPersonaFormatter.formatAmount(dailyLimitVnd, symbol, vndPerUnit);
            switch (tone) {
                case SAVAGE_ROAST:
                    return "Khoan đã chủ tịch ơi! Hạn mức " + limitStr + " hôm nay đã cạn rồi — nếu chi thêm " + priceStr
                            + " thì tổng hôm nay vọt lên " + newTotalStr + " (lố trần " + overStr + ") và bay Streak luôn đó. Nhịn tới mai được không?";
                case FORMAL:
                    return "Hôm nay bạn đã chạm hạn mức " + limitStr + ". Nếu chi thêm " + priceStr
                            + ", tổng chi trong ngày sẽ lên " + newTotalStr + " (vượt trần " + overStr + ") và làm gián đoạn chuỗi Streak.";
                case GENZ_PLAYFUL:
                default:
                    return "Ui phanh nhẹ bồ ơi! Hạn mức " + limitStr + " hôm nay đã chạm vạch rồi — tiêu thêm " + priceStr
                            + " nữa là tổng lên " + newTotalStr + " (lố " + overStr + ") và đứt Streak hôm nay luôn đó. Để sang mai chốt nha!";
            }
        }

        if (extractedVnd <= remainingDaily) {
            switch (tone) {
                case SAVAGE_ROAST:
                    return "Khoản " + priceStr + " này vẫn lọt thỏm trong " + remStr + " hạn mức còn lại hôm nay (tổng ví " + walletStr + "). Thích thì duyệt cho chủ tịch chốt đơn luôn, không sứt mẻ Streak!";
                case FORMAL:
                    return "Khoản chi " + priceStr + " hoàn toàn nằm trong phần hạn mức còn lại hôm nay (" + remStr + "), và tổng ví còn " + walletStr + ". Bạn có thể mua mà vẫn giữ an toàn ngân sách.";
                case GENZ_PLAYFUL:
                default:
                    return "Chốt nhẹ được nha bồ! Giá " + priceStr + " vẫn nằm gọn trong " + remStr + " hạn mức ngày còn lại (ví tổng " + walletStr + "), mua xong vẫn giữ ngon lành chuỗi Streak!";
            }
        }

        if (totalWalletBalanceVnd > 0 && extractedVnd > totalWalletBalanceVnd * 0.5) {
            switch (tone) {
                case SAVAGE_ROAST:
                    return "Khoan đã đại gia ơi!! Món " + priceStr + " này ngốn hơn nửa gia tài trong ví (" + walletStr + ") lại còn lố hẳn " + remStr + " hạn mức hôm nay. Cất giỏ hàng 24 tiếng suy nghĩ giùm tui!";
                case FORMAL:
                    return "Mình khuyên bạn nên hoãn khoản " + priceStr + " này: nó chiếm hơn 50% tổng số dư ví (" + walletStr + ") và sẽ làm vượt hạn mức ngày hiện còn " + remStr + ". Hãy áp dụng quy tắc chờ 24 giờ nhé.";
                case GENZ_PLAYFUL:
                default:
                    return "Ôi phanh gấp bồ ơi! Món " + priceStr + " chiếm hơn nửa số dư ví (" + walletStr + ") rồi, lại vượt xa phần hạn mức " + remStr + " hôm nay nữa. Bỏ giỏ hàng ngủ một giấc mai tính tiếp nha!";
            }
        }

        switch (tone) {
            case SAVAGE_ROAST:
                return "Mua " + priceStr + " là bay luôn Streak hôm nay vì hạn mức chỉ còn " + remStr + " (dù tổng ví vẫn gồng được " + walletStr + "). Để sang đầu ngày mai hoặc bỏ giỏ đợi sale nha chủ tịch!";
            case FORMAL:
                return "Tổng số dư ví (" + walletStr + ") vẫn đủ chi trả " + priceStr + ", tuy nhiên khoản này vượt phần hạn mức ngày còn lại (" + remStr + "). Bạn cân nhắc dời sang ngày mai hoặc chia nhỏ mục tiêu nhé.";
            case GENZ_PLAYFUL:
            default:
                return "Ví tổng (" + walletStr + ") thì vẫn trả nổi " + priceStr + ", nhưng mà hạn mức hôm nay chỉ còn " + remStr + " thôi là đứt Streak đó! Nếu chưa gấp thì đợi sang ngày mới hãy chốt nha bồ.";
        }
    }

    private String replyFoodLeisure(PiggyTone tone,
                                    double todaySpentVnd,
                                    double dailyLimitVnd,
                                    String symbol,
                                    double vndPerUnit) {
        double remaining = dailyLimitVnd - todaySpentVnd;
        String remStr = PiggyPersonaFormatter.formatAmount(Math.max(0.0, remaining), symbol, vndPerUnit);

        if (remaining >= 100_000.0) {
            switch (tone) {
                case SAVAGE_ROAST:
                    return "Hôm nay ví còn rộng tận " + remStr + " luôn kìa chủ tịch! Làm tô bún bò/cơm tấm full topping hoặc rủ hội bạn đi trà sữa nhẹ cũng chẳng xi nhê gì.";
                case FORMAL:
                    return "Bạn vẫn còn " + remStr + " hạn mức ngày khá thoải mái. Bạn có thể chọn một bữa ăn đầy đủ dinh dưỡng hoặc cà phê thư giãn nhẹ nhàng.";
                case GENZ_PLAYFUL:
                default:
                    return "Hôm nay bồ còn rủng rỉnh " + remStr + " trong hạn mức luôn nè! Triển liền dĩa cơm tấm sườn bì chả, bún thịt nướng hoặc đi dạo mát kèm ly trà trái cây quá hợp lý!";
            }
        }
        if (remaining >= 30_000.0) {
            switch (tone) {
                case SAVAGE_ROAST:
                    return "Ngân sách hôm nay còn vừa khít " + remStr + " thôi đại gia. Làm tô hủ tiếu, bánh mì chảo hoặc phần cơm bình dân dưới mức đó là đẹp bài giữ Streak!";
                case FORMAL:
                    return "Phần hạn mức ngày còn lại của bạn là " + remStr + ". Một phần cơm văn phòng, phở hoặc bún trong tầm giá này sẽ giúp cân bằng ngân sách hôm nay.";
                case GENZ_PLAYFUL:
                default:
                    return "Hôm nay còn vừa xinh " + remStr + " nè bồ ơi! Ổ bánh mì đầy đủ, tô bún riêu hay dĩa cơm gà xé vừa ngon vừa giữ trọn Streak luôn nha!";
            }
        }
        switch (tone) {
            case SAVAGE_ROAST:
                return "Hạn mức hôm nay còn đúng " + remStr + " (hoặc lố rồi) đó chủ tịch! Tối nay trổ tài đầu bếp với trứng chiên/mì trộn ở nhà là cứu cánh chuẩn nhất!";
            case FORMAL:
                return "Hạn mức ngày hiện chỉ còn " + remStr + ". Bạn nên ưu tiên nấu ăn đơn giản tại nhà hoặc chọn món tiết kiệm để cân đối lại chi tiêu hôm nay.";
            case GENZ_PLAYFUL:
            default:
                return "Hôm nay hạn mức còn khiêm tốn (" + remStr + ") rồi bồ ơi! Ở nhà tự nấu tô mì trứng thêm xúc xích hoặc cơm nhà là ấm bụng lại bảo toàn được ví nè!";
        }
    }

    private static double parseFlexibleNumber(String raw) {
        if (raw == null) {
            return 0.0;
        }
        try {
            return Double.parseDouble(raw.replace(",", "."));
        } catch (NumberFormatException ignored) {
            return 0.0;
        }
    }
}
