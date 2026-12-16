"""
Build cleaned, diversified Vietnamese Intent NLU Dataset v2 (`dataset_intent_vi.csv`).

Target size: ~3,300-3,600 unique rows, 16+ template_group_id groups per intent,
zero normalized-text duplicates, zero template leakage across GroupShuffleSplit.

Contracts preserved for `:core:ml` (`VietnameseTextTokenizer.java`):
- Exact 9 `FinancialIntent` labels.
- Output path: `ml/intent_nlu/dataset_intent_vi.csv`
- Columns: `text,intent,style,template_group_id,source`
"""

from __future__ import annotations

import csv
import hashlib
import random
import re
import unicodedata
from pathlib import Path
from typing import Dict, List, Sequence, Tuple

SEED = 42

LABELS: List[str] = [
    "QUERY_TODAY_SUMMARY",
    "QUERY_PERIOD_TOTAL",
    "QUERY_CATEGORY_SPEND",
    "QUERY_TOP_CATEGORY",
    "CHECK_ANOMALY",
    "FORECAST_MONTH_END",
    "WALLET_HEALTH",
    "STREAK_ADVICE",
    "OUT_OF_SCOPE",
]

NORMALIZE_RE = re.compile(r"[^0-9a-zA-Z\u00C0-\u024F\u1E00-\u1EFF\s]")

TYPO_PAIRS: List[Tuple[str, str]] = [
    ("hôm nay", "hom ny"),
    ("bao nhiêu", "bnhieu"),
    ("tháng này", "thang ny"),
    ("tuần này", "tuan ny"),
    ("tiền", "tine"),
    ("danh mục", "dnh muc"),
    ("trà sữa", "tra sua"),
    ("bất thường", "bat thuong"),
    ("dự đoán", "du doan"),
    ("số dư", "so du"),
    ("tiết kiệm", "tiet kiem"),
    ("kiểm tra", "kiem tra"),
    ("cuối tháng", "cuoi thg"),
    ("nhiều nhất", "nhiu nhat"),
    ("giao dịch", "giao dich"),
    ("chi tiêu", "chi tieu"),
    ("ngân sách", "ngan sach"),
    ("ăn uống", "an uong"),
    ("mua sắm", "mua sam"),
]


def strip_accents(text: str) -> str:
    text = text.replace("đ", "d").replace("Đ", "D")
    decomposed = unicodedata.normalize("NFD", text)
    return "".join(ch for ch in decomposed if unicodedata.category(ch) != "Mn")


def normalize_key(text: str) -> str:
    cleaned = NORMALIZE_RE.sub(" ", text.lower())
    return " ".join(cleaned.split())


def inject_realistic_typo(text: str, rng: random.Random) -> str:
    out = text
    applied = False
    for src, dst in TYPO_PAIRS:
        idx = out.lower().find(src)
        if idx != -1 and rng.random() < 0.72:
            out = out[:idx] + dst + out[idx + len(src) :]
            applied = True
            break
    if not applied:
        words = out.split()
        candidates = [i for i, w in enumerate(words) if len(w) >= 4 and w.isalpha()]
        if candidates:
            idx = rng.choice(candidates)
            w = words[idx]
            if len(w) >= 5 and rng.random() < 0.5:
                pos = rng.randint(1, len(w) - 2)
                words[idx] = w[:pos] + w[pos + 1 :]
            else:
                words[idx] = strip_accents(w)
            out = " ".join(words)
    if rng.random() < 0.55:
        out = strip_accents(out)
    return re.sub(r"\s+", " ", out).strip()


def expand_group(
    intent: str,
    group_id: str,
    style: str,
    source: str,
    templates: Sequence[str],
    slots: Dict[str, Sequence[str]],
    rng: random.Random,
    max_items: int,
) -> List[Dict[str, str]]:
    """Expand clean grammatical templates without combinatorial explosion."""
    candidates: List[str] = []
    for tpl in templates:
        local_keys = [k for k in slots.keys() if f"{{{k}}}" in tpl]
        if not local_keys:
            candidates.append(tpl)
            continue

        combos: List[Dict[str, str]] = [{}]
        for k in local_keys:
            next_combos: List[Dict[str, str]] = []
            for base in combos:
                for val in slots[k]:
                    d = dict(base)
                    d[k] = val
                    next_combos.append(d)
            combos = next_combos

        rng.shuffle(combos)
        for mapping in combos:
            s = tpl
            for k, val in mapping.items():
                s = s.replace(f"{{{k}}}", val)
            candidates.append(re.sub(r"\s+", " ", s).strip())

    rng.shuffle(candidates)
    rows: List[Dict[str, str]] = []
    for text in candidates[:max_items]:
        rows.append(
            {
                "text": text,
                "intent": intent,
                "style": style,
                "template_group_id": group_id,
                "source": source,
            }
        )
    return rows


def build_template_specs() -> Dict[str, List[Tuple[str, str, str, Sequence[str], Dict[str, Sequence[str]], int]]]:
    specs: Dict[str, List[Tuple[str, str, str, Sequence[str], Dict[str, Sequence[str]], int]]] = {}

    # 1. QUERY_TODAY_SUMMARY (~16 groups)
    specs["QUERY_TODAY_SUMMARY"] = [
        ("today_f_01", "formal", "curated_v2", [
            "Hôm nay {subj} đã chi tiêu bao nhiêu tiền{end}",
            "Tổng số tiền {subj} tiêu trong ngày hôm nay là bao nhiêu{end}",
            "Ngày hôm nay {subj} đã xài hết tổng cộng bao nhiêu tiền{end}",
        ], {"subj": ["tôi", "mình", "em"], "end": ["?", " rồi?", " vậy?"]}, 14),
        ("today_f_02", "formal", "curated_v2", [
            "Cho {subj} xem báo cáo chi tiêu ngày hôm nay{tail}",
            "Thống kê các khoản chi trong hôm nay giúp {subj}{tail}",
            "Tổng hợp chi tiêu hôm nay chi tiết ra sao{tail}",
        ], {"subj": ["tôi", "mình"], "tail": [".", " nhé.", " với ạ."]}, 12),
        ("today_f_03", "formal", "curated_v2", [
            "{part} tới giờ {subj} đã tốn bao nhiêu tiền rồi?",
            "Từ {part} đến bây giờ {subj} chi hết bao nhiêu?",
        ], {"part": ["sáng nay", "đầu ngày", "trưa nay", "chiều nay"], "subj": ["tôi", "mình"]}, 12),
        ("today_f_04", "formal", "curated_v2", [
            "Hôm nay {subj} tiêu có vượt hạn mức ngày không?",
            "Ngân sách ngày hôm nay của {subj} còn dư hay lố rồi?",
            "Kiểm tra giúp {subj} định mức chi hôm nay còn bao nhiêu.",
        ], {"subj": ["tôi", "mình", "em"]}, 12),
        ("today_f_05", "formal", "curated_v2", [
            "Trong ngày hôm nay đã ghi nhận mấy khoản thanh toán rồi?",
            "Liệt kê các hóa đơn hôm nay và tổng tiền giúp {subj}{tail}",
        ], {"subj": ["tôi", "mình"], "tail": [".", " nhé."]}, 8),
        ("today_f_06", "formal", "curated_v2", [
            "So với hôm qua thì hôm nay {subj} tiêu nhiều hay ít hơn?",
            "Tình hình chi tiêu trong ngày hôm nay ổn định không {bot}?",
        ], {"subj": ["tôi", "mình"], "bot": ["trợ lý", "bạn"]}, 8),
        ("today_f_07", "formal", "curated_v2", [
            "Tổng tiền {subj} đã chuyển khoản và trả tiền mặt hôm nay là bao nhiêu?",
            "Mức chi ngày hôm nay tính đến lúc này đạt bao nhiêu đồng rồi?",
        ], {"subj": ["tôi", "mình", "em"]}, 8),
        ("today_f_08", "formal", "curated_v2", [
            "Vui lòng hiển thị số tiền đã chi trong ngày hôm nay.",
            "Hôm nay {subj} còn được phép tiêu thêm bao nhiêu nữa?",
            "Cập nhật giúp {subj} con số tổng chi ngày hôm nay.",
        ], {"subj": ["tôi", "mình"]}, 8),
        ("today_g_01", "genz", "curated_v2", [
            "{bot} ơi hôm nay {subj} đốt ví hết bn rồi?",
            "Nay bay màu hết nhiêu tiền rồi {bot}?",
            "Tính sương sương hôm nay {subj} xài hết bn lúa rồi?",
        ], {"bot": ["Heo", "bot", "trợ lý"], "subj": ["tui", "mình", "tớ"]}, 16),
        ("today_g_02", "genz", "curated_v2", [
            "Check hộ {subj} bill hôm nay hết bao nhiêu rồi{tail}",
            "Tổng thiệt hại ngày hôm nay lên tới bn rồi {bot}?",
        ], {"subj": ["tui", "tớ"], "bot": ["Heo", "bot"], "tail": [".", " nè."]}, 10),
        ("today_g_03", "genz", "curated_v2", [
            "Sáng giờ ăn uống tiêu pha hết mấy loét rồi {bot}?",
            "Cả ngày nay rút ví liên tục, tổng hết bn xèng rồi?",
            "Nay đã lố kpi tiêu tiền trong ngày chưa {bot}?",
        ], {"bot": ["Heo", "bạn ơi", "bot"]}, 10),
        ("today_g_04", "genz", "curated_v2", [
            "Hôm nay tiêu sương sương hay toang rồi báo {subj} biết coi.",
            "Cập nhật tình hình hầu bao hôm nay giúp {subj} với.",
            "Nay tiền bay đi đâu hết bao nhiêu rồi kể nghe xem nào.",
        ], {"subj": ["tui", "mình"]}, 10),
        ("today_g_05", "genz", "curated_v2", [
            "Tối rồi chốt sổ ngày hôm nay tốn bao nhiêu xèng{tail}",
            "Hôm nay đi làm hết nhiêu tiền ăn uống đi lại vậy{tail}",
        ], {"tail": ["?", " nè?", " hả Heo?"]}, 8),
        ("today_g_06", "genz", "curated_v2", [
            "Cho {subj} xin cái tổng kết chi tiêu hôm nay đi {bot}.",
            "Nay xài bao nhiêu rồi, nhắc nhẹ {subj} cái {bot} ơi.",
        ], {"subj": ["tui", "tớ"], "bot": ["Heo", "trợ lý", "bot"]}, 10),
        ("today_g_07", "genz", "curated_v2", [
            "Hôm nay tiêu gì hết nhiêu tiền rồi check lẹ coi.",
            "Báo cáo nhanh hôm nay tốn bn tiền rồi nè {bot}.",
            "{subj} mới nhập thêm bill, hôm nay tổng hết bn rồi?",
        ], {"subj": ["Tui", "Mình"], "bot": ["Heo", "bạn"]}, 10),
        ("today_g_08", "genz", "curated_v2", [
            "Quẹt thẻ từ sáng tới tối hôm nay hết nhiêu rồi?",
            "Hôm nay ví tui hao hụt mất bao nhiêu tiền vậy trời?",
        ], {}, 6),
    ]

    # 2. QUERY_PERIOD_TOTAL (~16 groups)
    specs["QUERY_PERIOD_TOTAL"] = [
        ("period_f_01", "formal", "curated_v2", [
            "{period} {subj} đã chi tiêu tổng cộng bao nhiêu tiền?",
            "Tổng số tiền {subj} tiêu trong {period} là bao nhiêu?",
        ], {"period": ["tuần này", "tháng này", "quý này", "năm nay", "7 ngày qua", "30 ngày gần nhất"], "subj": ["tôi", "mình", "em"]}, 18),
        ("period_f_02", "formal", "curated_v2", [
            "So sánh tổng chi tiêu {p1} với {p2} giúp {subj}.",
            "Mức chi {p1} tăng hay giảm so với {p2} vậy?",
        ], {"p1": ["tháng này", "tuần này"], "p2": ["tháng trước", "tuần trước"], "subj": ["tôi", "mình"]}, 10),
        ("period_f_03", "formal", "curated_v2", [
            "Cho {subj} xem báo cáo tổng chi trong {period}.",
            "Thống kê toàn bộ tiền đã chi suốt {period} đi.",
        ], {"period": ["tuần qua", "tháng trước", "hai tuần gần đây", "đầu tháng tới giờ", "nửa năm nay"], "subj": ["tôi", "mình"]}, 12),
        ("period_f_04", "formal", "curated_v2", [
            "Từ đầu {period} đến nay {subj} đã tiêu hết bao nhiêu?",
            "Lũy kế chi tiêu {period} tới lúc này là mấy triệu rồi?",
        ], {"period": ["tuần", "tháng", "năm"], "subj": ["tôi", "mình"]}, 10),
        ("period_f_05", "formal", "curated_v2", [
            "Tổng số tiền chi trong {period} có vượt ngân sách chưa?",
            "Tình hình chi tiêu cả {period} này của {subj} đang ở mức nào?",
        ], {"period": ["tháng", "tuần", "quý"], "subj": ["tôi", "mình"]}, 10),
        ("period_f_06", "formal", "curated_v2", [
            "Trung bình mỗi ngày trong {period} {subj} tiêu hết bao nhiêu?",
            "Tổng hợp chi tiêu định kỳ {period} giúp {subj} nhé.",
        ], {"period": ["tháng này", "tuần này", "30 ngày qua"], "subj": ["tôi", "mình"]}, 10),
        ("period_f_07", "formal", "curated_v2", [
            "{days} gần đây {subj} đã chi tổng cộng bao nhiêu tiền?",
            "Cho {subj} biết tổng thu chi trong {days} vừa qua.",
        ], {"days": ["5 ngày", "10 ngày", "14 ngày", "20 ngày", "ba tuần"], "subj": ["tôi", "mình"]}, 12),
        ("period_f_08", "formal", "curated_v2", [
            "Từ ngày 1 đầu tháng đến giờ tổng tiền đã tiêu là bao nhiêu?",
            "Tôi cần xem tổng chi phí sinh hoạt cả tháng vừa rồi.",
            "Quý vừa qua tôi đã chi tổng cộng bao nhiêu triệu đồng?",
        ], {}, 6),
        ("period_g_01", "genz", "curated_v2", [
            "{period} {subj} đốt hết bao nhiêu củ rồi {bot}?",
            "Tổng thiệt hại {period} lên tới bn tiền rồi?",
        ], {"period": ["tuần này", "tháng này", "tháng trước", "mấy hôm nay"], "subj": ["tui", "mình"], "bot": ["Heo", "trợ lý"]}, 16),
        ("period_g_02", "genz", "curated_v2", [
            "Tính dùm {subj} {period} bay màu hết nhiêu lúa rồi.",
            "Cả {period} vừa rồi xài hết bn triệu vậy nè?",
        ], {"period": ["tuần vừa rồi", "tháng vừa rồi", "7 ngày qua", "tháng này"], "subj": ["tui", "tớ"]}, 12),
        ("period_g_03", "genz", "curated_v2", [
            "Đầu tháng tới giờ quẹt bay mấy triệu rồi {bot} ơi?",
            "Mới giữa tháng mà sao thấy hụt tiền thế, tháng này tiêu bn rồi?",
            "Chốt sổ {period} xem tốn bao nhiêu xèng nào.",
        ], {"period": ["tuần này", "tháng này"], "bot": ["Heo", "bot"]}, 8),
        ("period_g_04", "genz", "curated_v2", [
            "Tuần này với tuần trước bên nào tốn tiền hơn hả {bot}?",
            "Tháng này tiêu có khiêm tốn hơn tháng trước chút nào hok?",
            "So coi tháng này {subj} xài lố hơn tháng ngoái nhiều không.",
        ], {"bot": ["Heo", "bot"], "subj": ["tui", "mình"]}, 8),
        ("period_g_05", "genz", "curated_v2", [
            "Check tổng chi tiêu {period} coi có choáng váng hok.",
            "Báo số tổng {period} {subj} đã tiêu giúp với.",
        ], {"period": ["tháng này", "tuần này", "14 ngày qua", "năm nay"], "subj": ["tui", "mình"]}, 10),
        ("period_g_06", "genz", "curated_v2", [
            "Tổng kết {period} hết nhiêu tiền rồi {bot}?",
            "Nguyên {period} vừa qua tốn tổng cộng bn tiền vậy?",
        ], {"period": ["cuối tuần qua", "tháng rồi", "tuần này"], "bot": ["Heo", "bạn ơi"]}, 10),
        ("period_g_07", "genz", "curated_v2", [
            "Nửa tháng nay bay mấy củ rồi báo {subj} biết đi.",
            "Mấy tuần gần đây tiêu pha tổng hết bn rồi Heo?",
            "Xem hộ tui cả năm nay xài hết bn triệu rồi.",
        ], {"subj": ["tui", "mình"]}, 8),
        ("period_g_08", "genz", "curated_v2", [
            "Từ hôm lãnh lương tới giờ đã tiêu bay mấy chục phần trăm rồi?",
            "Cuối tuần vừa rồi đi chơi hết tổng cộng bao nhiêu lúa?",
        ], {}, 6),
    ]

    # 3. QUERY_CATEGORY_SPEND (~16 groups)
    specs["QUERY_CATEGORY_SPEND"] = [
        ("cat_f_01", "formal", "curated_v2", [
            "{period} {subj} đã chi cho {cat} bao nhiêu tiền?",
            "Tổng số tiền tiêu vào mục {cat} trong {period} là bao nhiêu?",
        ], {"cat": ["ăn uống", "đi lại", "mua sắm", "giải trí", "hóa đơn điện nước", "cà phê trà sữa"], "period": ["hôm nay", "tuần này", "tháng này"], "subj": ["tôi", "mình"]}, 20),
        ("cat_f_02", "formal", "curated_v2", [
            "Kiểm tra giúp {subj} chi phí {cat} {period} chiếm bao nhiêu.",
            "Khoản tiền dành cho {cat} {period} có vượt định mức không?",
        ], {"cat": ["ăn uống", "mua sắm", "di chuyển", "nhà cửa"], "period": ["tháng này", "tuần này"], "subj": ["tôi", "mình"]}, 12),
        ("cat_f_03", "formal", "curated_v2", [
            "Thống kê riêng nhóm {cat} trong {period} cho {subj} xem.",
            "Số liệu chi tiêu danh mục {cat} {period} cụ thể là bao nhiêu?",
        ], {"cat": ["y tế sức khỏe", "học tập", "du lịch", "tiền nhà", "xăng xe"], "period": ["tháng này", "tháng trước"], "subj": ["tôi", "mình"]}, 14),
        ("cat_f_04", "formal", "curated_v2", [
            "Tháng này tiền {cat} tăng hay giảm so với tháng trước?",
            "Danh mục {cat} của {subj} tuần này tốn bao nhiêu rồi?",
        ], {"cat": ["ăn ngoài", "đồ uống", "shopping", "hóa đơn dịch vụ"], "subj": ["tôi", "mình"]}, 10),
        ("cat_f_05", "formal", "curated_v2", [
            "{subj} đã trả bao nhiêu tiền cho mục {cat} trong quý này?",
            "Cho xem tổng chi phí danh mục {cat} từ đầu tháng đến nay.",
        ], {"cat": ["bảo hiểm", "tiền điện nước", "siêu thị", "giao thông"], "subj": ["Tôi", "Mình"]}, 10),
        ("cat_f_06", "formal", "curated_v2", [
            "Chi tiêu danh mục {cat} bình quân tháng này là bao nhiêu?",
            "Liệt kê tổng tiền cho hạng mục {cat} giúp {subj}.",
        ], {"cat": ["giáo dục", "quà tặng", "sức khỏe", "ăn sáng"], "subj": ["tôi", "mình"]}, 10),
        ("cat_f_07", "formal", "curated_v2", [
            "Tổng cộng mục {cat} tháng này đã tiêu hết bao nhiêu đồng?",
            "Danh mục {cat} hiện tại đang tốn bao nhiêu phần trăm ngân sách?",
        ], {"cat": ["di chuyển", "mua sắm", "tiện ích", "ăn trưa"]}, 8),
        ("cat_f_08", "formal", "curated_v2", [
            "Khoản chi {cat} tuần vừa qua của tôi chính xác là bao nhiêu?",
            "Mức chi cho {cat} tháng trước có cao hơn tháng này không?",
        ], {"cat": ["cà phê", "tiền mạng", "đặt xe", "đồ gia dụng"]}, 8),
        ("cat_g_01", "genz", "curated_v2", [
            "{cat} {period} hết bn rồi {bot} ơi?",
            "Mục {cat} {period} ngốn hết nhiêu tiền rồi?",
        ], {"cat": ["trà sữa", "cà phê", "ăn vặt", "order đồ ăn", "grab đi lại"], "period": ["tháng này", "tuần này", "hôm nay"], "bot": ["Heo", "bot"]}, 20),
        ("cat_g_02", "genz", "curated_v2", [
            "Tháng này đốt vào {cat} hết mấy củ rồi nè?",
            "Tiền {cat} {period} bay hết bn lúa rồi check coi.",
        ], {"cat": ["quần áo", "shopee", "mỹ phẩm", "chơi game", "nhậu nhẹt"], "period": ["tháng này", "tuần này"]}, 14),
        ("cat_g_03", "genz", "curated_v2", [
            "Soi hộ {subj} riêng khoản {cat} tốn bao nhiêu rồi.",
            "Từ đầu tháng tới giờ {cat} ngốn hết nhiêu xèng?",
        ], {"cat": ["xăng xe", "vé xem phim", "ăn trưa", "sinh hoạt phí", "tiền mạng"], "subj": ["tui", "tớ"]}, 12),
        ("cat_g_04", "genz", "curated_v2", [
            "{subj} chi cho {cat} có bị lố tay quá không {bot}?",
            "Coi dùm danh mục {cat} tháng này hết bn rồi.",
        ], {"cat": ["ăn uống", "mua sắm online", "trà sữa bánh ngọt", "giải trí"], "subj": ["Tui", "Mình"], "bot": ["Heo", "trợ lý"]}, 12),
        ("cat_g_05", "genz", "curated_v2", [
            "Đếm xem tháng này {subj} uống hết bn tiền {cat} rồi.",
            "Hội nghiện {cat} như {subj} tuần này tốn bn rồi?",
        ], {"cat": ["trà sữa", "matcha", "bạc xỉu", "cà phê sữa"], "subj": ["tui", "mình"]}, 10),
        ("cat_g_06", "genz", "curated_v2", [
            "Khoản {cat} tuần rồi làm tui bay mấy trăm k vậy?",
            "Check riêng bill {cat} hôm nay hết bn rồi.",
        ], {"cat": ["grab", "coffee", "shopping", "bún bò cơm tấm"]}, 8),
        ("cat_g_07", "genz", "curated_v2", [
            "Tháng này nạp vào {cat} hết nhiêu rồi ta?",
            "Tiền đổ vô {cat} dạo này hết bn rồi {bot}?",
        ], {"cat": ["đồ công nghệ", "mỹ phẩm", "nhà hàng"], "bot": ["Heo", "bot"]}, 8),
        ("cat_g_08", "genz", "curated_v2", [
            "Liệt kê cho {subj} tổng tiền đã xài vào {cat} đi.",
            "Tiền đi {cat} tháng này chắc tốn dữ lắm hả trợ lý?",
        ], {"cat": ["chợ siêu thị", "xe công nghệ", "đặt đồ ăn đêm"], "subj": ["tui", "tớ"]}, 8),
    ]

    # 4. QUERY_TOP_CATEGORY (~16 groups)
    specs["QUERY_TOP_CATEGORY"] = [
        ("top_f_01", "formal", "curated_v2", [
            "{period} danh mục nào tốn nhiều tiền nhất vậy?",
            "Hạng mục nào đang chiếm tỷ trọng chi tiêu cao nhất {period}?",
        ], {"period": ["tháng này", "tuần này", "hôm nay", "quý này", "tháng trước"]}, 12),
        ("top_f_02", "formal", "curated_v2", [
            "Tiền của {subj} chảy nhiều nhất vào khoản nào {period}?",
            "Nhóm chi tiêu nào đứng đầu bảng {period}?",
        ], {"period": ["tuần này", "tháng này", "7 ngày qua", "tháng vừa rồi"], "subj": ["tôi", "mình"]}, 12),
        ("top_f_03", "formal", "curated_v2", [
            "Xếp hạng các danh mục tốn tiền nhất trong {period} giúp {subj}.",
            "Cho {subj} biết top danh mục chi nhiều nhất {period}.",
        ], {"period": ["tháng này", "tuần này", "tháng qua"], "subj": ["tôi", "mình"]}, 10),
        ("top_f_04", "formal", "curated_v2", [
            "Khoản nào đang ngốn ngân sách nhiều nhất của {subj}?",
            "Đâu là danh mục khiến tiền {period} hết nhanh nhất?",
        ], {"subj": ["tôi", "mình"], "period": ["tháng này", "tuần này"]}, 8),
        ("top_f_05", "formal", "curated_v2", [
            "Danh mục đứng top 1 chi tiêu trong {period} là gì?",
            "Top 3 hạng mục tốn kém nhất {period} gồm những mục nào?",
        ], {"period": ["tháng này", "tuần qua", "quý này"]}, 8),
        ("top_f_06", "formal", "curated_v2", [
            "Phân bổ chi tiêu {period} tập trung chủ yếu ở mục nào?",
            "Danh mục nào có tổng chi cao nhất tính đến hôm nay?",
        ], {"period": ["tháng này", "tuần này"]}, 6),
        ("top_f_07", "formal", "curated_v2", [
            "Mục chi nào chiếm phần trăm lớn nhất trong {period}?",
            "Tìm giúp {subj} danh mục chi tiêu cao nhất {period}.",
        ], {"period": ["tháng này", "tuần vừa rồi"], "subj": ["tôi", "mình"]}, 8),
        ("top_f_08", "formal", "curated_v2", [
            "Trong số các khoản đã chi, nhóm nào tốn kém vượt trội nhất?",
            "Hãy cho tôi biết tôi tiêu nhiều nhất vào lĩnh vực nào.",
            "Liệt kê các danh mục xếp theo thứ tự chi tiêu từ cao xuống thấp.",
        ], {}, 6),
        ("top_g_01", "genz", "curated_v2", [
            "Cái gì ngốn tiền của {subj} nhất {period} hả {bot}?",
            "Thủ phạm làm thủng ví {subj} {period} là mục nào vậy?",
        ], {"period": ["tháng này", "tuần này", "hôm nay"], "subj": ["tui", "mình"], "bot": ["Heo", "trợ lý"]}, 16),
        ("top_g_02", "genz", "curated_v2", [
            "Mục nào hút máu {subj} ác nhất {period} thế?",
            "Bóc phốt danh mục tốn xèng nhất {period} coi nào.",
        ], {"period": ["tháng này", "tuần này", "dạo gần đây"], "subj": ["tui", "tớ"]}, 12),
        ("top_g_03", "genz", "curated_v2", [
            "Soi bảng xếp hạng ăn chơi: khoản nào đứng đầu vậy?",
            "Top 1 bào ví {period} gọi tên danh mục nào thế {bot}?",
            "Tiền {subj} bay vô cái hố nào nhiều nhất {period} vậy?",
        ], {"period": ["tháng này", "tuần này"], "subj": ["tui", "mình"], "bot": ["Heo", "bot"]}, 12),
        ("top_g_04", "genz", "curated_v2", [
            "Mở bảng vàng coi món nào ngốn nhiều lúa nhất đi.",
            "Cái nào tiêu đậm nhất {period} chỉ điểm cho {subj} cắt giảm coi.",
        ], {"period": ["tháng này", "tuần này"], "subj": ["tui", "mình"]}, 8),
        ("top_g_05", "genz", "curated_v2", [
            "Ai là trùm cuối đốt tiền trong tháng này của {subj}?",
            "Khoản nào chiếm sóng nhiều nhất trong sao kê tuần này?",
        ], {"subj": ["tui", "tớ"]}, 6),
        ("top_g_06", "genz", "curated_v2", [
            "Ăn uống hay shopping đang dẫn đầu đường đua đốt tiền vậy?",
            "Kể tên hạng mục tiêu lố nhất {period} nghe thử coi.",
        ], {"period": ["tháng này", "tuần này", "7 ngày qua"]}, 8),
        ("top_g_07", "genz", "curated_v2", [
            "Đoán xem khoản nào làm {subj} nghèo nhất tháng này?",
            "Top chi tiêu {period} thuộc về hạng mục nào vậy {bot}?",
        ], {"period": ["tháng này", "tuần này"], "subj": ["tui", "mình"], "bot": ["Heo", "trợ lý"]}, 10),
        ("top_g_08", "genz", "curated_v2", [
            "Bảng tổng sắp chi tiêu tuần này món nào đứng nhất thế?",
            "Coi dùm tui tiền dồn vô mục nào nhiều nhất dạo này đi.",
        ], {}, 6),
    ]

    # 5. CHECK_ANOMALY (~16 groups)
    specs["CHECK_ANOMALY"] = [
        ("anom_f_01", "formal", "curated_v2", [
            "Kiểm tra giúp {subj} {period} có giao dịch nào bất thường không{end}",
            "Hệ thống có phát hiện khoản chi bất thường nào {period} không{end}",
        ], {"period": ["hôm nay", "tuần này", "tháng này", "gần đây"], "subj": ["tôi", "mình"], "end": ["?", " ạ?"]}, 20),
        ("anom_f_02", "formal", "curated_v2", [
            "Có giao dịch nào tăng đột biến hoặc đáng ngờ không {bot}?",
            "Rà soát xem {period} có khoản chi nào vượt ngưỡng bình thường không{tail}",
        ], {"bot": ["trợ lý", "hệ thống", "bạn"], "period": ["tuần này", "tháng này", "hôm nay"], "tail": [" nhé.", " giúp tôi."]}, 14),
        ("anom_f_03", "formal", "curated_v2", [
            "{subj} vừa thấy cảnh báo chi tiêu lạ, kiểm tra chi tiết giúp {subj}{tail}",
            "Tại sao giao dịch {period} vừa rồi bị đánh dấu bất thường vậy?",
            "Có khoản thanh toán nào lúc nửa đêm hay bị trùng lặp không?",
        ], {"subj": ["tôi", "mình"], "period": ["hôm nay", "tối qua"], "tail": [".", " nhé."]}, 14),
        ("anom_f_04", "formal", "curated_v2", [
            "Phát hiện chi tiêu lệch chuẩn nào trong {period} chưa?",
            "Kiểm tra xem ví có bị quẹt nhầm hay phát sinh khoản lạ không{tail}",
            "Cảnh báo chi tiêu bất thường {period} gồm những giao dịch nào?",
        ], {"period": ["hôm nay", "tuần này", "7 ngày qua"], "tail": [".", " vậy?"]}, 14),
        ("anom_f_05", "formal", "curated_v2", [
            "Dạo này có ngày nào {subj} tiêu nhiều giao dịch bất thường liên tiếp không?",
            "Mô hình có gắn cờ bất thường cho hóa đơn nào {period} không?",
            "Vui lòng lọc ra các khoản chi bất thường trong {period} giúp {subj}.",
        ], {"subj": ["tôi", "mình"], "period": ["tháng này", "tuần này", "quý này"]}, 14),
        ("anom_f_06", "formal", "curated_v2", [
            "Hãy rà soát toàn bộ giao dịch {period} để tìm điểm bất thường.",
            "Có khoản chi nào cao bất thường so với thói quen của {subj} không?",
        ], {"period": ["tuần này", "tháng này", "hôm nay"], "subj": ["tôi", "mình"]}, 12),
        ("anom_f_07", "formal", "curated_v2", [
            "Có dấu hiệu bất thường nào về giờ giấc hoặc số tiền chi tiêu không?",
            "Báo cáo kiểm tra rủi ro chi tiêu bất thường {period} thế nào?",
        ], {"period": ["hôm nay", "tuần này", "tháng này"]}, 8),
        ("anom_f_08", "formal", "curated_v2", [
            "Xác minh giúp {subj} xem khoản chi mới nhất có bất thường không nhé.",
            "Trong {period} có lần nào {subj} chi vượt ngưỡng an toàn không?",
        ], {"subj": ["tôi", "mình"], "period": ["tuần qua", "tháng qua"]}, 8),
        ("anom_g_01", "genz", "curated_v2", [
            "{period} có quả bill nào bất thường hay ảo ma không {bot}?",
            "Soi dùm {subj} xem có giao dịch nào lạ hoắc {period} hok?",
        ], {"period": ["hôm nay", "tuần này", "tháng này", "mấy nay"], "subj": ["tui", "tớ"], "bot": ["Heo", "bot"]}, 20),
        ("anom_g_02", "genz", "curated_v2", [
            "Có kèo nào quẹt lố hay bị trừ tiền oan không {bot} ơi?",
            "Check coi {period} {subj} có quả tiêu pha nào vung tay quá trán không.",
            "Hôm nay có giao dịch nào nhìn hơi sai sai bất thường hok {bot}?",
        ], {"bot": ["Heo", "bot"], "subj": ["tui", "mình"], "period": ["dạo này", "tuần này"]}, 14),
        ("anom_g_03", "genz", "curated_v2", [
            "Nửa đêm có ai rút ví {subj} không check cảnh báo gấp {bot} ơi.",
            "Sao nay thấy tiền tụt nhanh quá, có khoản nào bất thường hả {bot}?",
            "Quét anomaly giúp {subj} xem {period} có cú vung tiền nào bất ổn không.",
        ], {"subj": ["tui", "mình"], "bot": ["Heo", "bạn"], "period": ["tháng này", "tuần này"]}, 14),
        ("anom_g_04", "genz", "curated_v2", [
            "Bill nào hôm nay bị hệ thống thổi còi cảnh báo vậy {bot}?",
            "Kiểm tra coi có vụ chi đột biến nào {period} không nha.",
            "Tần suất quẹt ví {period} có bị bất thường quá mức không?",
        ], {"period": ["tuần qua", "hôm nay", "tháng này"], "bot": ["Heo", "trợ lý"]}, 12),
        ("anom_g_05", "genz", "curated_v2", [
            "{bot} ơi nay có giao dịch nào ngáo giá hay dị thường không?",
            "Check thử xem ví có dấu hiệu bị hack hay trừ tiền lạ hok {bot}.",
            "Lọc mấy cái bill bất thường ra cho {subj} xem với.",
        ], {"bot": ["Heo", "Bot", "trợ lý"], "subj": ["tui", "mình"]}, 14),
        ("anom_g_06", "genz", "curated_v2", [
            "Tối qua {subj} có bấm nhầm khoản nào bất thường hok {bot}?",
            "Có cảnh báo chi tiêu nào nổ lên hôm nay không nè {bot}?",
        ], {"subj": ["tui", "tớ"], "bot": ["Heo", "bạn ơi"]}, 10),
        ("anom_g_07", "genz", "curated_v2", [
            "Tự nhiên thấy hụt tiền, soi coi có bill nào vống lên bất thường không.",
            "Hôm qua tới giờ có giao dịch nào vượt hạn mức bất thường hok {bot}?",
        ], {"bot": ["Heo", "bạn", "bot"]}, 8),
        ("anom_g_08", "genz", "curated_v2", [
            "App báo động đỏ chi tiêu lúc mấy giờ và vì giao dịch nào thế {bot}?",
            "Kiểm tra nhanh coi {period} có lần nào {subj} tiêu bất thường chưa.",
        ], {"bot": ["Heo", "bot"], "period": ["tuần này", "tháng này"], "subj": ["tui", "mình"]}, 10),
    ]

    # 6. FORECAST_MONTH_END (~16 groups)
    specs["FORECAST_MONTH_END"] = [
        ("fc_f_01", "formal", "curated_v2", [
            "Dự báo cuối tháng này tổng chi tiêu của {subj} sẽ là bao nhiêu{end}",
            "Ước tính tới cuối tháng {subj} còn đủ tiền chi tiêu không{end}",
        ], {"subj": ["tôi", "mình", "em"], "end": ["?", " vậy?", " ạ?"]}, 14),
        ("fc_f_02", "formal", "curated_v2", [
            "Với tốc độ tiêu hiện tại thì cuối tháng {subj} có bị âm tiền không?",
            "Nếu tiếp tục chi như {days} thì hết tháng sẽ tốn tổng cộng bao nhiêu?",
        ], {"subj": ["tôi", "mình", "em"], "days": ["mấy hôm nay", "tuần qua"]}, 10),
        ("fc_f_03", "formal", "curated_v2", [
            "Dự kiến cuối tháng này {subj} có hoàn thành mục tiêu tiết kiệm không?",
            "Ước lượng số dư còn lại vào cuối tháng giúp {subj} nhé.",
            "Tháng này {subj} có nguy cơ hết tiền trước khi có lương không?",
        ], {"subj": ["tôi", "mình", "em"]}, 12),
        ("fc_f_04", "formal", "curated_v2", [
            "Mỗi ngày còn lại trong tháng {subj} chỉ nên tiêu tối đa bao nhiêu?",
            "Tính tốc độ đốt tiền hiện tại xem {subj} trụ nổi tới ngày nhận lương không.",
            "Dự phóng ngân sách cuối tháng này của {subj} đang dư hay thiếu?",
        ], {"subj": ["tôi", "mình"]}, 10),
        ("fc_f_05", "formal", "curated_v2", [
            "{bot} dự đoán giúp {subj} xu hướng chi tiêu từ nay đến cuối tháng.",
            "Kịch bản cuối tháng của ví {subj} sẽ ra sao nếu giữ nhịp chi này?",
        ], {"bot": ["Trợ lý", "Bạn", "Hệ thống"], "subj": ["tôi", "mình"]}, 12),
        ("fc_f_06", "formal", "curated_v2", [
            "Phân tích dự báo chi tiêu cuối tháng dựa trên {days} qua.",
            "Lượng tiền còn lại có đủ cho {subj} trang trải đến hết tháng này không?",
            "Cảnh báo sớm xem cuối tháng này {subj} có bị thâm hụt ngân sách không.",
        ], {"days": ["7 ngày", "14 ngày", "2 tuần"], "subj": ["tôi", "mình"]}, 14),
        ("fc_f_07", "formal", "curated_v2", [
            "Dự toán mức chi khả dĩ của {subj} từ giờ đến {end_time} là bao nhiêu?",
            "{end_time} khả năng cao {subj} sẽ tiêu hết tổng bao nhiêu tiền?",
        ], {"subj": ["tôi", "mình"], "end_time": ["cuối tháng", "hết tháng này", "ngày 30"]}, 12),
        ("fc_f_08", "formal", "curated_v2", [
            "Tính toán giúp {subj} ngày dự kiến cạn ngân sách nếu không tiết chế{tail}",
            "Liệu cuối tháng {subj} còn dư được đồng nào để bỏ ống heo không{tail}",
        ], {"subj": ["tôi", "mình"], "tail": ["?", " với ạ?", " nhé?"]}, 12),
        ("fc_g_01", "genz", "curated_v2", [
            "Tới cuối tháng {subj} có phải ăn mì tôm không {bot}?",
            "Tháng này sắp phải ăn mì tôm chưa {bot}?",
            "Đà này cuối tháng có ra đê ở hay vẫn sống khỏe hả {bot}?",
        ], {"subj": ["tui", "mình", "tớ"], "bot": ["Heo", "bot", "bạn ơi", "bồ ơi"]}, 20),
        ("fc_g_02", "genz", "curated_v2", [
            "Coi bói dùm cuối tháng này {subj} còn đồng nào dính túi hok.",
            "Tháng này hết tiền sớm không {bot} ơi?",
            "Nhịp tiêu tiền kiểu này liệu có gãy trước ngày lãnh lương không?",
        ], {"subj": ["tui", "tớ"], "bot": ["Heo", "trợ lý", "bot"]}, 14),
        ("fc_g_03", "genz", "curated_v2", [
            "Dự đoán cuối tháng tổng bill lên mấy củ vậy nè {bot}?",
            "Mấy ngày cuối tháng chắc phải hít khí trời quá, dự báo thử coi {bot}.",
            "Còn mấy tuần nữa mới hết tháng, {subj} trụ nổi với số dư này không?",
        ], {"bot": ["Heo", "bot"], "subj": ["tui", "mình"]}, 12),
        ("fc_g_04", "genz", "curated_v2", [
            "Đoán xem ngày 30 tháng này ví {subj} còn bao nhiêu lúa.",
            "Nếu mỗi ngày tiêu đều thế này thì cuối tháng toang tới cỡ nào?",
            "Tới kỳ lương sau {subj} có bị cạn ví giữa đường không vậy?",
        ], {"subj": ["tui", "mình"]}, 10),
        ("fc_g_05", "genz", "curated_v2", [
            "{bot} tiên tri xem cuối tháng này {subj} âm ví hay dương ví nào.",
            "Còn trụ được tới ngày có lương không check nhanh hộ {subj} với.",
            "Tháng này có kèo hết sạch tiền trước cuối tháng hok {bot}?",
        ], {"bot": ["Heo", "Bot"], "subj": ["tui", "tớ"]}, 14),
        ("fc_g_06", "genz", "curated_v2", [
            "Chạy nhẹ mô hình dự báo xem cuối tháng này ổn áp không {bot}.",
            "Tốc độ vung tiền này thì mấy ngày nữa {subj} sạch ví vậy?",
        ], {"subj": ["tui", "mình"], "bot": ["Heo", "bot"]}, 10),
        ("fc_g_07", "genz", "curated_v2", [
            "Hết tháng này liệu có còn dư tiền đóng tiền phòng không trời?",
            "Tính xem tới ngày lĩnh lương {subj} cần bóp mồm bóp miệng cỡ nào.",
        ], {"subj": ["tui", "mình"]}, 8),
        ("fc_g_08", "genz", "curated_v2", [
            "Xu hướng tiêu tiền cuối tháng của {subj} đang báo động chưa {bot}?",
            "Liệu tháng này có phá sản vào tuần cuối không vậy {bot}?",
        ], {"subj": ["tui", "tớ"], "bot": ["Heo", "bot"]}, 10),
    ]

    # 7. WALLET_HEALTH (~16 groups)
    specs["WALLET_HEALTH"] = [
        ("wal_f_01", "formal", "curated_v2", [
            "Tổng số dư hiện tại trong tất cả các ví của {subj} là bao nhiêu{end}",
            "Kiểm tra số dư còn lại trong từng ví giúp {subj} với.",
        ], {"subj": ["tôi", "mình", "em"], "end": ["?", " vậy?"]}, 14),
        ("wal_f_02", "formal", "curated_v2", [
            "Tình trạng sức khỏe tài chính các ví hiện nay thế nào?",
            "Ngân sách trong các ví tiền của {subj} còn an toàn không?",
            "Tỷ lệ phân bổ tiền giữa ví tiền mặt và tài khoản ngân hàng ra sao?",
        ], {"subj": ["tôi", "mình"]}, 10),
        ("wal_f_03", "formal", "curated_v2", [
            "Trong ví {w} hiện còn bao nhiêu tiền vậy?",
            "Số dư của ví {w} còn đủ dùng cho tuần này không?",
        ], {"w": ["tiền mặt", "chính", "tiết kiệm", "ngân hàng", "MoMo", "ZaloPay"]}, 18),
        ("wal_f_04", "formal", "curated_v2", [
            "Có ví nào sắp chạm đáy hoặc dưới mức an toàn không?",
            "Kiểm tra giúp {subj} xem tổng tài sản khả dụng đang có bao nhiêu.",
            "Liệt kê số dư hiện có của từng nguồn tiền giúp {subj}.",
        ], {"subj": ["tôi", "mình"]}, 10),
        ("wal_f_05", "formal", "curated_v2", [
            "Đánh giá mức độ an toàn của hầu bao hiện tại giúp {subj}.",
            "{subj} đang còn tổng cộng bao nhiêu tiền để chi tiêu?",
            "Ví nào hiện đang nhiều tiền nhất và ví nào ít tiền nhất?",
        ], {"subj": ["tôi", "mình"]}, 10),
        ("wal_f_06", "formal", "curated_v2", [
            "Báo cáo tổng số dư ròng trên toàn bộ các ví liên kết giúp {subj}.",
            "Hạn mức khả dụng trong ví chính còn bao nhiêu phần trăm?",
            "{subj} muốn xem tình trạng quỹ dự phòng và ví chi tiêu.",
        ], {"subj": ["Tôi", "Mình"]}, 10),
        ("wal_f_07", "formal", "curated_v2", [
            "Các ví của {subj} hiện tại có đang cân đối không{tail}",
            "Cho {subj} biết số tiền thực tế còn lại trong các tài khoản{tail}",
        ], {"subj": ["tôi", "mình", "em"], "tail": [".", " nhé.", " với ạ."]}, 12),
        ("wal_f_08", "formal", "curated_v2", [
            "Xem nhanh số dư khả dụng của toàn bộ ví hiện tại giúp {subj}{tail}",
            "Quỹ tiêu dùng {period} hiện còn bao nhiêu tiền vậy?",
        ], {"subj": ["tôi", "mình"], "period": ["hàng ngày", "tháng này"], "tail": [".", " nhé."]}, 12),
        ("wal_g_01", "genz", "curated_v2", [
            "Ví còn thở nổi không {bot} ơi?",
            "Check hộ {subj} các ví còn bao nhiêu lúa nè {bot}.",
        ], {"subj": ["tui", "tớ", "mình"], "bot": ["Heo", "bot", "trợ lý"]}, 18),
        ("wal_g_02", "genz", "curated_v2", [
            "Tài khoản với ví tiền mặt giờ còn sót lại mấy đồng hả {bot}?",
            "Sức khỏe con ví hiện giờ đang xanh lá hay báo động đỏ rồi?",
            "{subj} còn tổng cộng bao nhiêu tiền trong người vậy {bot}?",
        ], {"subj": ["Tui", "Mình"], "bot": ["Heo", "bot"]}, 14),
        ("wal_g_03", "genz", "curated_v2", [
            "Mở két coi trong ví đang còn bao nhiêu xèng đi {bot}.",
            "Ví nào đang gồng gánh và ví nào sắp hấp hối rồi?",
            "Số dư hiện tại của {subj} có đủ tự tin đi ăn tối nay không?",
        ], {"bot": ["bot", "Heo"], "subj": ["tui", "mình"]}, 12),
        ("wal_g_04", "genz", "curated_v2", [
            "Check nhịp tim của mấy cái ví giúp {subj} coi nào.",
            "Hầu bao dạo này rủng rỉnh hay đang khô hạn vậy {bot}?",
            "Tổng tiền trong app giờ còn lại mấy củ thế {bot}?",
        ], {"subj": ["tui", "tớ"], "bot": ["Heo", "trợ lý"]}, 14),
        ("wal_g_05", "genz", "curated_v2", [
            "{subj} sắp rỗng túi chưa hay vẫn còn dư xài thế?",
            "Lục hết ví ra xem còn tổng cộng bn tiền nào {bot}.",
            "Ví {w} còn nhiêu tiền vậy {bot} ơi?",
        ], {"subj": ["Tui", "Mình"], "w": ["MoMo", "ngân hàng", "tiền mặt"], "bot": ["bot", "Heo"]}, 14),
        ("wal_g_06", "genz", "curated_v2", [
            "Ví tiền dạo này sống khỏe không hả {bot}?",
            "Còn tổng cộng mấy trăm k trong ví vậy nè {bot}?",
        ], {"bot": ["trợ lý", "Heo", "bạn"]}, 10),
        ("wal_g_07", "genz", "curated_v2", [
            "Quỹ đen với ví chính của {subj} tổng lại được nhiêu rồi?",
            "Ví nào đang báo động số dư thấp nhắc nhẹ {subj} với.",
        ], {"subj": ["tui", "mình"]}, 8),
        ("wal_g_08", "genz", "curated_v2", [
            "Khám sức khỏe tổng quát cho mấy cái ví coi ổn không {bot}?",
            "Trong ví giờ còn nổi năm trăm nghìn không vậy {bot}?",
        ], {"bot": ["Heo", "bot"]}, 8),
    ]

    # 8. STREAK_ADVICE (~16 groups)
    specs["STREAK_ADVICE"] = [
        ("strk_f_01", "formal", "curated_v2", [
            "Làm sao để giữ chuỗi streak tiết kiệm không bị đứt{end}",
            "Cho {subj} lời khuyên để duy trì thói quen ghi chép mỗi ngày.",
        ], {"subj": ["tôi", "mình", "em"], "end": ["?", " ạ?", " vậy?"]}, 14),
        ("strk_f_02", "formal", "curated_v2", [
            "Chuỗi kỷ luật chi tiêu của {subj} hiện tại được bao nhiêu ngày rồi?",
            "Hướng dẫn {subj} cách cải thiện điểm streak và kỷ luật tài chính.",
        ], {"subj": ["tôi", "mình", "em"]}, 10),
        ("strk_f_03", "formal", "curated_v2", [
            "Làm thế nào để tiết kiệm hiệu quả mà vẫn giữ được động lực{tail}",
            "Có mẹo nào giúp {subj} không bị quên ghi chép giao dịch hàng ngày không?",
            "Bí quyết giữ kỷ lục không tiêu vượt hạn mức trong {days} là gì?",
        ], {"subj": ["tôi", "mình"], "days": ["7 ngày", "30 ngày", "90 ngày"], "tail": ["?", " vậy?"]}, 14),
        ("strk_f_04", "formal", "curated_v2", [
            "Gợi ý kế hoạch cắt giảm chi tiêu giúp {subj} nâng hạng streak nhé.",
            "{subj} hay quên nhập hóa đơn {time}, nên làm sao để duy trì chuỗi ngày?",
            "Thành tích streak tiết kiệm cao nhất của {subj} từ trước tới nay là bao nhiêu?",
        ], {"subj": ["tôi", "mình"], "time": ["buổi tối", "cuối tuần"]}, 14),
        ("strk_f_05", "formal", "curated_v2", [
            "Hãy tư vấn phương pháp quản lý chi tiêu {rule} để nuôi streak.",
            "Hôm nay {subj} cần làm gì để không bị mất chuỗi streak?",
            "Cần bao nhiêu ngày ghi chép liên tiếp nữa thì đạt huy hiệu mới?",
        ], {"subj": ["tôi", "mình"], "rule": ["50 30 20", "6 chiếc lọ"]}, 12),
        ("strk_f_06", "formal", "curated_v2", [
            "{subj} muốn xây dựng thói quen tiết kiệm bền vững hơn mỗi tuần{tail}",
            "Cách bảo vệ chuỗi ngày hoàn thành mục tiêu ngân sách là gì?",
            "Hãy đánh giá chuỗi kỷ luật tài chính hiện tại của {subj}.",
        ], {"subj": ["Tôi", "Mình"], "tail": [".", " thì sao ạ?"]}, 12),
        ("strk_f_07", "formal", "curated_v2", [
            "Mất chuỗi streak rồi có cách nào khôi phục thói quen tốt không{tail}",
            "Tư vấn chiến lược tiết kiệm thông minh cho {who}{tail}",
        ], {"who": ["sinh viên", "người mới đi làm", "nhân viên văn phòng"], "tail": ["?", " nhé."]}, 12),
        ("strk_f_08", "formal", "curated_v2", [
            "Làm sao để duy trì phong độ chi tiêu hợp lý suốt cả {period}?",
            "Mẹo nhỏ nào giúp {subj} ghi nhận giao dịch đều đặn hơn mỗi tối?",
        ], {"subj": ["tôi", "mình"], "period": ["tuần", "tháng", "năm"]}, 12),
        ("strk_g_01", "genz", "curated_v2", [
            "Bày {subj} cách giữ lửa streak ghi chép với {bot} ơi.",
            "Làm sao để cày chuỗi tiết kiệm siêu dài không bị toang giữa chừng?",
        ], {"subj": ["tui", "tớ", "mình"], "bot": ["Heo", "bot"]}, 14),
        ("strk_g_02", "genz", "curated_v2", [
            "Streak của {subj} đang được mấy ngày liên tiếp rồi {bot}?",
            "Cứ cuối tuần lại lười ghi chi tiêu làm mất streak hoài, cứu {subj} với.",
            "Xin vài tips cai nghiện mua sắm để giữ chuỗi xanh lét nào.",
        ], {"subj": ["tui", "mình"], "bot": ["Heo", "bot"]}, 14),
        ("strk_g_03", "genz", "curated_v2", [
            "Hôm nay {subj} nhập bill rồi đó, giữ được streak chưa nè?",
            "Chỉ {subj} bí kíp tiết kiệm tiền uống trà sữa mà vẫn vui vẻ coi.",
            "Sao để có động lực kẹp chặt ví giữ chuỗi không tiêu lố vậy?",
        ], {"subj": ["tui", "tớ"]}, 10),
        ("strk_g_04", "genz", "curated_v2", [
            "Cho xin lời khuyên nâng cấp kỷ luật chi tiêu đi {bot}.",
            "Bị đứt streak hôm qua rồi giờ cày lại sao cho ngầu đây?",
            "Mách nước giúp {subj} cách giữ kỷ lục chi tiêu chuẩn chỉnh mỗi ngày.",
        ], {"bot": ["trợ lý", "Heo", "bot"], "subj": ["tui", "mình"]}, 14),
        ("strk_g_05", "genz", "curated_v2", [
            "Nuôi streak thế nào để cuối tháng rủng rỉnh hơn hả {bot}?",
            "Chỉ giáo cách giữ chuỗi kỷ luật thép không tiêu bậy bạ đi.",
            "Mỗi ngày {subj} nên nhắc mình điều gì để không mất streak?",
        ], {"bot": ["Heo", "bot"], "subj": ["tui", "mình"]}, 12),
        ("strk_g_06", "genz", "curated_v2", [
            "Giữ streak khó quá trời, cho {subj} vài mẹo nhỏ đi {bot}.",
            "Làm sao để {bot} lên cấp {tier} và mở khóa huy hiệu nhanh nhất?",
            "{subj} muốn đạt danh hiệu thánh tiết kiệm thì phải giữ chuỗi bao lâu?",
        ], {"subj": ["tui", "tớ"], "bot": ["bot", "Heo"], "tier": ["Hoàng Gia", "Kim Cương", "Bạch Kim"]}, 14),
        ("strk_g_07", "genz", "curated_v2", [
            "Mẹo nào giúp đỡ ngứa tay chốt đơn Shopee lúc khuya để giữ streak?",
            "Cuối tháng vẫn giữ được chuỗi không vượt ngân sách thì đỉnh quá ha.",
        ], {}, 6),
        ("strk_g_08", "genz", "curated_v2", [
            "Cày streak tiết kiệm sao cho không bị nản hả {bot}?",
            "{subj} lỡ tiêu lố một hôm có mất luôn thành tích streak không?",
        ], {"bot": ["Heo", "trợ lý"], "subj": ["Tui", "Mình"]}, 10),
    ]

    # 9. OUT_OF_SCOPE (~20 groups: UIT-VSFC curated + Hard companion traps containing finance keywords!)
    specs["OUT_OF_SCOPE"] = [
        ("oos_uit_01", "formal", "uit_vsfc_curated", [
            "Thầy giảng bài {subj} rất dễ hiểu và nhiệt tình giúp đỡ sinh viên.",
            "Nội dung môn {subj} hơi nặng nhưng giảng viên truyền đạt rất có tâm.",
            "Bài giảng {subj} có nhiều ví dụ minh họa thực tế sinh động.",
        ], {"subj": ["cơ sở dữ liệu", "cấu trúc dữ liệu", "mạng máy tính", "hệ điều hành", "toán rời rạc", "xác suất thống kê"]}, 22),
        ("oos_uit_02", "formal", "uit_vsfc_curated", [
            "Phòng học {room} hôm nay máy chiếu hơi mờ và điều hòa chưa đủ mát.",
            "Thư viện trường mở cửa muộn giúp sinh viên ôn thi thuận tiện hơn nhiều.",
            "Lịch thi {term} xếp hơi sát nhau khiến tụi em ôn bài khá vất vả.",
        ], {"room": ["B1", "C2", "giảng đường"], "term": ["học kỳ này", "giữa kỳ", "cuối kỳ"]}, 12),
        ("oos_uit_03", "formal", "uit_vsfc_curated", [
            "Bài tập thực hành tuần này khá sát với kiến thức lý thuyết trên lớp {subj}.",
            "Em mong nhà trường nâng cấp wifi khu {room} để tra cứu tài liệu mượt hơn.",
            "Cô hướng dẫn đồ án rất tận tình sửa từng lỗi nhỏ cho nhóm chúng em.",
        ], {"subj": ["trực tiếp", "môn này"], "room": ["giảng đường", "thư viện"]}, 12),
        ("oos_uit_04", "genz", "uit_vsfc_curated", [
            "Deadline môn {subj} dí sát nút rồi mà code vẫn chưa chạy nổi luôn á.",
            "Sáng nay chạy vội lên lớp {subj} mém tí nữa bị trễ giờ điểm danh.",
        ], {"subj": ["lập trình hướng đối tượng", "trí tuệ nhân tạo", "phát triển ứng dụng di động", "công nghệ phần mềm", "học máy", "an toàn thông tin"]}, 18),
        ("oos_uit_05", "genz", "uit_vsfc_curated", [
            "Trời ơi thi {term} xong chắc ngủ bù nguyên một ngày cho đã.",
            "Hôm nay giảng đường {room} đông nghẹt luôn, kiếm chỗ ngồi mãi mới thấy.",
            "Nhóm làm slide thuyết trình đỉnh quá trời, thầy khen nức nở luôn.",
        ], {"term": ["cuối kỳ", "giữa kỳ"], "room": ["A1", "B2"]}, 12),
        ("oos_uit_06", "formal", "uit_vsfc_curated", [
            "Đề thi giữa kỳ môn {subj} có vài câu nâng cao giúp phân loại sinh viên rất tốt.",
            "Thời lượng tiết thực hành {subj} hơi ngắn, em hy vọng được tăng thêm giờ lab.",
        ], {"subj": ["giải tích", "nhập môn lập trình", "kiến trúc máy tính", "phân tích thiết kế thuật toán"]}, 12),
        ("oos_uit_07", "formal", "uit_vsfc_curated", [
            "Giảng viên môn {subj} luôn trả lời email thắc mắc của sinh viên rất nhanh chóng.",
            "Tài liệu học tập trên hệ thống môn học được cập nhật đầy đủ trước buổi học.",
            "Chất lượng âm thanh ở hội trường hôm nay nghe rất rõ ràng.",
        ], {"subj": ["này", "chuyên ngành", "cơ sở"]}, 12),
        ("oos_uit_08", "genz", "uit_vsfc_curated", [
            "Kể một câu chuyện cười nghe giải trí chút đi {bot}.",
            "Thời tiết {city} chiều nay bất chợt đổ mưa to quá trời luôn.",
        ], {"bot": ["bạn ơi", "Heo ơi", "trợ lý"], "city": ["Sài Gòn", "Hà Nội", "Đà Nẵng"]}, 14),
        ("oos_uit_09", "genz", "uit_vsfc_curated", [
            "Tối nay rảnh quá nên xem phim gì hay để xả stress bây giờ {bot}?",
            "Viết cho mình một bài thơ ngắn về {topic} đi bạn ơi.",
            "Bạn biết nấu món bò kho hay bún bò Huế không chỉ mình với.",
        ], {"bot": ["bạn", "Heo"], "topic": ["mùa thu Hà Nội", "cà phê sáng", "tuổi trẻ"]}, 14),
        ("oos_uit_10", "genz", "uit_vsfc_curated", [
            "Chào {bot}, hôm nay tâm trạng bạn thế nào có vui không?",
            "Cuối tuần này bạn gợi ý giúp mình vài quán cà phê ở {city} yên tĩnh đọc sách nhé.",
        ], {"bot": ["bạn", "Heo", "trợ lý"], "city": ["Sài Gòn", "Hà Nội"]}, 12),
        # Hard companion traps reusing finance/food/shopping words in non-tracker intents!
        ("oos_trap_01", "genz", "hard_trap_synthetic", [
            "Lương tháng này chưa về nữa ngồi ngóng cổ dài ra luôn {bot}.",
            "Đồng nghiệp kể tháng này đi du lịch {place} tốn công chuẩn bị mà vui lắm.",
            "Tụi bạn cứ rủ đi uống trà sữa mà mình đang bận ôn thi chưa đi được.",
        ], {"place": ["Đà Lạt", "Phú Quốc", "Nha Trang", "Sa Pa"], "bot": ["bạn ơi", "trời ơi"]}, 14),
        ("oos_trap_02", "genz", "hard_trap_synthetic", [
            "Ước gì trúng số độc đắc để mua một căn nhà mặt tiền {city}.",
            "Hôm nay ra đường thấy cái ví da bò ngoài shop {place} đẹp quá trời mà chưa mua.",
            "Sếp vừa khen dự án này giúp công ty tiết kiệm rất nhiều thời gian vận hành.",
        ], {"city": ["quận Nhất", "trung tâm"], "place": ["gần nhà", "trên phố"]}, 12),
        ("oos_trap_03", "formal", "hard_trap_synthetic", [
            "Cuốn sách tâm lý học về tiền bạc này đọc khá cuốn và nhiều góc nhìn mới.",
            "Ngân hàng nhà nước vừa công bố thông tin lãi suất mới trong {period}.",
            "Khóa học quản trị kinh doanh của thầy tập trung nhiều vào bài toán dòng tiền doanh nghiệp.",
        ], {"period": ["quý này", "tháng này", "năm nay"]}, 12),
        ("oos_trap_04", "genz", "hard_trap_synthetic", [
            "Đang thèm ly trà sữa trân châu đường đen quá mà trời lại đổ mưa ở {city}.",
            "Hôm qua đi siêu thị gặp người quen nên đứng tám chuyện cả tiếng đồng hồ.",
            "Tháng này phim chiếu rạp toàn bom tấn hay, cuối tuần đi coi với bạn thân.",
        ], {"city": ["Sài Gòn", "Hà Nội"]}, 10),
        ("oos_trap_05", "formal", "hard_trap_synthetic", [
            "Mẹ dặn cuối tuần nhớ về quê ăn cơm cùng gia đình cho vui.",
            "Chế độ tiết kiệm pin trên {device} giúp máy dùng được lâu hơn hẳn.",
            "Dự báo thời tiết {period} trời nắng đẹp rất hợp để đi cắm trại.",
        ], {"device": ["điện thoại", "máy tính bảng"], "period": ["hôm nay", "tuần này", "cuối tuần này"]}, 12),
        ("oos_trap_06", "formal", "hard_trap_synthetic", [
            "Bạn có cho vay tiền mặt hay hỗ trợ mở thẻ tín dụng online không?",
            "Mua cổ phiếu hay gửi tiết kiệm ngân hàng lợi hơn trong giai đoạn hiện nay?",
            "Cho hỏi giá vàng SJC {period} tăng hay giảm so với hôm qua vậy?",
        ], {"period": ["hôm nay", "tuần này", "sáng nay"]}, 12),
        ("oos_trap_07", "formal", "hard_trap_synthetic", [
            "Đổi mật khẩu tài khoản đăng nhập ở chỗ nào vậy bạn?",
            "Ứng dụng này viết bằng ngôn ngữ lập trình Java hay Kotlin thế?",
            "Làm sao để tắt thông báo âm thanh {device} vào ban đêm?",
        ], {"device": ["điện thoại", "ứng dụng"]}, 10),
        ("oos_trap_08", "formal", "hard_trap_synthetic", [
            "Giá xăng {period} có điều chỉnh tăng không hay vẫn giữ nguyên?",
            "Tỷ giá đô la Mỹ so với tiền Việt {period} đang là bao nhiêu?",
            "Chúc bạn một ngày làm việc thật nhiều năng lượng và niềm vui nhé.",
        ], {"period": ["hôm nay", "tuần này", "hiện tại"]}, 12),
        ("oos_trap_09", "genz", "hard_trap_synthetic", [
            "Hôm nay đi ăn cưới nhỏ bạn thân ở {city} vui banh nóc luôn á.",
            "Tiền không mua được hạnh phúc nhưng có tiền đi ăn lẩu thì vẫn thích hơn.",
            "Chiếc xe máy này tiết kiệm xăng thật sự, chạy cả tuần chưa hết bình.",
        ], {"city": ["quê", "thành phố"]}, 10),
        ("oos_trap_10", "formal", "hard_trap_synthetic", [
            "Bài thuyết trình kinh tế vĩ mô tuần này nhóm bạn chuẩn bị công phu thật.",
            "Thói quen ngủ sớm giúp cải thiện sức khỏe tinh thần rõ rệt sau một tháng.",
            "Hôm nay quán cà phê quen bật toàn nhạc {genre} nghe rất thư giãn.",
        ], {"genre": ["acoustic", "lofi", "jazz"]}, 12),
    ]

    return specs


def main() -> None:
    rng = random.Random(SEED)
    specs = build_template_specs()

    all_rows: List[Dict[str, str]] = []
    seen_keys = set()

    def add_row(row: Dict[str, str]) -> bool:
        key = normalize_key(row["text"])
        if not key or key in seen_keys:
            return False
        seen_keys.add(key)
        all_rows.append(row)
        return True

    base_rows: List[Dict[str, str]] = []
    for intent in LABELS:
        for group_id, style, source, templates, slots, max_items in specs[intent]:
            expanded = expand_group(intent, group_id, style, source, templates, slots, rng, max_items)
            base_rows.extend(expanded)

    base_rows.sort(key=lambda r: (r["intent"], r["template_group_id"], r["text"]))
    for row in base_rows:
        add_row(row)

    # Derive no_accent and typo inside same template_group_id -> GroupShuffleSplit never leaks clones
    derived_candidates = list(base_rows)
    rng.shuffle(derived_candidates)
    for row in derived_candidates:
        add_row(
            {
                "text": strip_accents(row["text"]),
                "intent": row["intent"],
                "style": "no_accent",
                "template_group_id": row["template_group_id"],
                "source": row["source"],
            }
        )
        if rng.random() < 0.80:
            add_row(
                {
                    "text": inject_realistic_typo(row["text"], rng),
                    "intent": row["intent"],
                    "style": "typo",
                    "template_group_id": row["template_group_id"],
                    "source": row["source"],
                }
            )

    all_rows.sort(key=lambda r: hashlib.sha256(f"{r['intent']}|{r['text']}".encode("utf-8")).hexdigest())

    repo_root = Path(__file__).resolve().parents[2]
    out_path = repo_root / "ml" / "intent_nlu" / "dataset_intent_vi.csv"
    out_path.parent.mkdir(parents=True, exist_ok=True)

    with out_path.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(
            f, fieldnames=["text", "intent", "style", "template_group_id", "source"]
        )
        writer.writeheader()
        writer.writerows(all_rows)

    by_intent: Dict[str, int] = {k: 0 for k in LABELS}
    by_style: Dict[str, int] = {}
    groups_by_intent: Dict[str, set] = {k: set() for k in LABELS}
    for r in all_rows:
        by_intent[r["intent"]] += 1
        by_style[r["style"]] = by_style.get(r["style"], 0) + 1
        groups_by_intent[r["intent"]].add(r["template_group_id"])

    print(f"Wrote {len(all_rows)} unique rows to {out_path}")
    print("Unique normalized keys:", len(seen_keys), "(duplicates = 0)")
    print("By intent (rows / distinct template_group_id):")
    for k in LABELS:
        print(f"  {k:<24s}: {by_intent[k]:4d} rows | {len(groups_by_intent[k]):2d} groups")
    print("By style:", by_style)


if __name__ == "__main__":
    main()
