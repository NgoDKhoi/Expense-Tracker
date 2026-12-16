"""
Build diversified Vietnamese Intent NLU Dataset v3 (`dataset_intent_vi.csv`).

Upgrades over v2:
- 10 intents (adds `QUERY_LOANS` for Phase 6.2 Ký gửi / Lend & Borrow).
- Target size: ~6,000-7,500 unique rows, 18+ distinct `template_group_id` per intent, zero duplicates.
- Dedicated 2-5 word Messenger short-form queries for every financial intent.
- Rebalanced `OUT_OF_SCOPE` with real companion hard-negatives (What-if spending like
  "tui tiêu thêm 10k nha", chat-logging requests, meal advice, emotional venting) while
  keeping UIT-VSFC classroom reviews <= 20% of OOS.

Contracts preserved for `:core:ml` (`VietnameseTextTokenizer.java`):
- Output path: `ml/intent_nlu/dataset_intent_vi.csv`
- Columns: `text,intent,style,template_group_id,source`
"""

from __future__ import annotations

import csv
import hashlib
import importlib.util
import random
import re
from pathlib import Path
from typing import Dict, List, Sequence, Tuple

SEED = 2026

LABELS: List[str] = [
    "QUERY_TODAY_SUMMARY",
    "QUERY_PERIOD_TOTAL",
    "QUERY_CATEGORY_SPEND",
    "QUERY_TOP_CATEGORY",
    "CHECK_ANOMALY",
    "FORECAST_MONTH_END",
    "WALLET_HEALTH",
    "STREAK_ADVICE",
    "QUERY_LOANS",
    "OUT_OF_SCOPE",
]


def load_v2_module():
    v2_path = Path(__file__).resolve().parent / "build_intent_dataset_v2.py"
    spec = importlib.util.spec_from_file_location("build_intent_dataset_v2", v2_path)
    assert spec is not None and spec.loader is not None
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


V3_TYPO_PAIRS: List[Tuple[str, str]] = [
    ("hôm nay", "hnay"),
    ("hôm qua", "hqua"),
    ("bao nhiêu", "bn"),
    ("tháng này", "thg nay"),
    ("tuần này", "tuan ny"),
    ("cho mượn", "cho muon"),
    ("đang nợ", "dang no"),
    ("quá hạn", "qua han"),
    ("ký gửi", "ky gui"),
    ("trà sữa", "tsua"),
    ("bất thường", "bat thuong"),
    ("dự báo", "du bao"),
    ("số dư", "so du"),
    ("không", "ko"),
    ("được", "dc"),
]


def build_v3_extension_specs() -> Dict[str, List[Tuple[str, str, str, Sequence[str], Dict[str, Sequence[str]], int]]]:
    specs: Dict[str, List[Tuple[str, str, str, Sequence[str], Dict[str, Sequence[str]], int]]] = {k: [] for k in LABELS}

    # Short Messenger queries + Income/Net queries for QUERY_TODAY_SUMMARY (+5 groups => 21 groups total)
    specs["QUERY_TODAY_SUMMARY"].extend([
        ("today_short_01", "genz", "messenger_v3", [
            "{day} hết {q}",
            "{day} tiêu {q}",
            "{day} bay {q}",
            "tổng {day} {q}",
        ], {"day": ["nay", "hôm nay", "hnay"], "q": ["bn", "nhiêu", "mấy k", "bnh"]}, 24),
        ("today_short_02", "genz", "messenger_v3", [
            "{check} {end}",
            "hạn mức nay {stat}",
            "nay chi {amt} rồi",
        ], {"check": ["lố chưa", "vượt trần chưa", "sắp lố chưa", "đạt chuẩn chưa"], "end": ["", " heo", " bot"], "stat": ["còn dư mấy", "còn bn", "ổn ko"], "amt": ["mấy loét", "hết nhiêu"]}, 20),
        ("today_inc_01", "formal", "messenger_v3", [
            "Hôm nay {subj} thu vào bao nhiêu tiền{end}",
            "Hôm nay tiền thu và tiền chi chênh lệch bao nhiêu?",
            "Tổng thu nhập phát sinh trong ngày hôm nay là bao nhiêu?",
        ], {"subj": ["tôi", "mình"], "end": ["?", " vậy?"]}, 14),
        ("today_short_03", "genz", "messenger_v3", [
            "chi tiêu hôm nay",
            "tổng chi hôm nay",
            "còn tiêu được bn nữa",
            "hôm nay còn dư bn trong hạn mức",
            "hnay xài hết mấy xị rồi",
            "hnay tốn mấy lít rồi",
        ], {}, 12),
        ("today_short_04", "formal", "messenger_v3", [
            "Số dư hạn mức {day} còn lại bao nhiêu?",
            "Ngân sách ngày {day} còn bao nhiêu phần trăm?",
            "Kiểm tra nhanh tổng chi {day}.",
        ], {"day": ["hôm nay", "trong ngày"]}, 12),
        ("today_slang_05", "genz", "messenger_v3", [
            "{subj} vừa mới đi chơi về, hôm nay tổng thiệt hại lên {q} rồi {bot}?",
            "Cập nhật hộ {subj} xem bữa giờ hôm nay tiêu hết bn tiền rồi?",
            "Từ {time} tới giờ {subj} quẹt ví bao nhiêu tiền rồi {bot}?",
        ], {"subj": ["tui", "tớ", "mình"], "q": ["nhiêu", "bn", "mấy trăm k"], "time": ["sáng sớm", "lúc 8h", "trưa nay", "chiều giờ"], "bot": ["Heo", "bot"]}, 28),
        ("today_formal_06", "formal", "messenger_v3", [
            "Tổng số tiền {subj} chi tiêu phát sinh trong ngày hiện tại là bao nhiêu?",
            "Hôm nay {subj} còn bao nhiêu hạn mức chi tiêu trước khi vượt ngưỡng?",
            "Cho {subj} xin số liệu thu và chi của riêng ngày hôm nay với ạ.",
        ], {"subj": ["tôi", "mình", "em"]}, 18),
    ])

    # QUERY_PERIOD_TOTAL (+5 groups => 21+ groups)
    specs["QUERY_PERIOD_TOTAL"].extend([
        ("period_short_01", "genz", "messenger_v3", [
            "{p} hết {q}",
            "{p} tốn {q}",
            "tổng {p} {q}",
        ], {"p": ["tháng này", "tuần này", "thg này", "hôm qua", "7 ngày qua", "năm nay"], "q": ["bn", "nhiêu", "mấy củ", "bnh"]}, 30),
        ("period_short_02", "genz", "messenger_v3", [
            "tổng thu chi {p}",
            "sao kê {p}",
            "thống kê {p}",
        ], {"p": ["tuần này", "tháng này", "tháng trước", "tuần trước", "hôm qua", "quý này"]}, 24),
        ("period_inc_01", "formal", "messenger_v3", [
            "{p} {subj} thu nhập tổng cộng bao nhiêu tiền?",
            "{p} mình dư hay hụt so với tiền lương?",
            "Tổng tiền thu vào {p} là bao nhiêu?",
        ], {"p": ["tháng này", "tuần này", "tháng trước", "năm nay"], "subj": ["tôi", "mình"]}, 22),
        ("period_short_03", "genz", "messenger_v3", [
            "hôm qua chi tiêu hết bn rồi?",
            "cuối tuần rồi xài hết mấy chai?",
            "tuần vừa rồi thu vô bao nhiêu lúa?",
            "tháng này xài hết mấy chai rồi bot?",
        ], {}, 14),
        ("period_short_04", "formal", "messenger_v3", [
            "Chi tiêu ròng {p} đang dương hay âm?",
            "Tổng hợp chi phí {p} theo từng ngày giúp {subj}.",
        ], {"p": ["tháng này", "tuần này", "quý này"], "subj": ["tôi", "mình"]}, 14),
        ("period_slang_05", "genz", "messenger_v3", [
            "{p} bay hết bn tiền rồi kể {subj} nghe coi {bot}?",
            "Tính tổng chi phí {p} giúp {subj} đi {bot} ơi.",
            "Xem lại giúp {subj} tổng số tiền đã ra đi {p} là nhiêu.",
        ], {"p": ["tuần trước", "tháng trước", "hai tuần nay", "nửa năm qua", "cuối tuần vừa rồi"], "subj": ["tui", "mình"], "bot": ["Heo", "bot"]}, 28),
    ])

    # QUERY_CATEGORY_SPEND (+4 groups => 20+ groups)
    specs["QUERY_CATEGORY_SPEND"].extend([
        ("cat_short_01", "genz", "messenger_v3", [
            "{cat} {p} {q}",
            "riêng {cat} {q}",
        ], {"cat": ["trà sữa", "ăn uống", "cà phê", "đi lại", "mua sắm", "grab", "shopee"], "p": ["nay", "tuần này", "tháng này"], "q": ["bn", "nhiêu rồi", "hết mấy"]}, 36),
        ("cat_short_02", "formal", "messenger_v3", [
            "Tiền {cat} {p}",
            "Chi phí {cat} {p} bao nhiêu?",
        ], {"cat": ["điện nước", "tiền nhà", "học tập", "giải trí", "siêu thị", "y tế", "tiền trọ"], "p": ["tháng này", "tuần này"]}, 24),
        ("cat_short_03", "genz", "messenger_v3", [
            "mục {cat} hết mấy xị rồi?",
            "{cat} tốn mấy củ tháng này vậy?",
            "tiền {cat} quý này tốn nhiêu?",
        ], {"cat": ["ăn vặt", "nhậu", "mỹ phẩm", "đồ uống", "xe cộ", "bảo hiểm", "xăng"]}, 22),
        ("cat_short_04", "formal", "messenger_v3", [
            "Tỷ trọng chi cho {cat} {p} là bao nhiêu phần trăm?",
            "{p} có tốn nhiều vào {cat} quá không?",
        ], {"cat": ["ăn uống", "mua sắm", "du lịch", "cà phê", "đi lại", "thuê nhà"], "p": ["tháng này", "tuần này"]}, 22),
    ])

    # QUERY_TOP_CATEGORY (+5 groups => 21 groups)
    specs["QUERY_TOP_CATEGORY"].extend([
        ("top_short_01", "genz", "messenger_v3", [
            "top 1 {p}",
            "mục nào {verb} nhất {p}",
            "cái gì {verb} tiền nhất {p}",
        ], {"p": ["", "tháng này", "tuần này", "hôm nay"], "verb": ["tốn", "ngốn", "đốt", "bào"]}, 28),
        ("top_short_02", "formal", "messenger_v3", [
            "Danh mục chi cao nhất {p}",
            "Nhóm nào tốn nhiều tiền nhất {p}",
            "Top danh mục chi tiêu {p}",
        ], {"p": ["hôm nay", "tháng này", "tuần này", "quý này"]}, 22),
        ("top_short_03", "genz", "messenger_v3", [
            "trùm cuối đốt ví {p} là mục nào?",
            "tiền đi đâu nhiều nhất vậy {bot}",
            "tốn nhất mục nào vậy {bot}",
        ], {"p": ["hôm nay", "tuần này", "tháng này"], "bot": ["Heo", "bot"]}, 20),
        ("top_short_04", "formal", "messenger_v3", [
            "Xếp hạng chi tiêu các danh mục {p} giúp tôi.",
            "Khoản nào chiếm tỷ lệ cao nhất {p}?",
            "Danh mục đứng đầu bảng chi tiêu {p} là gì?",
        ], {"p": ["hôm nay", "tuần này", "tháng này"]}, 20),
        ("top_slang_05", "genz", "messenger_v3", [
            "khoản gì làm ví {subj} thủng to nhất {p} vậy {bot}?",
            "liệt kê top 3 nhóm đốt nhiều lúa nhất {p} coi {bot}.",
        ], {"subj": ["tui", "mình"], "p": ["tháng này", "tuần này", "tháng trước"], "bot": ["Heo", "bot"]}, 20),
    ])

    # CHECK_ANOMALY (+5 groups => 21 groups)
    specs["CHECK_ANOMALY"].extend([
        ("anom_short_01", "genz", "messenger_v3", [
            "check bất thường {p}",
            "có bill nào {adj} {p}",
            "quét giao dịch lạ {p}",
        ], {"p": ["", "hôm nay", "tuần này", "tháng này"], "adj": ["bất thường", "lạ", "đáng ngờ", "vọt giá"]}, 28),
        ("anom_short_02", "formal", "messenger_v3", [
            "Kiểm tra giao dịch bất thường {p}",
            "Cảnh báo bất thường {p}",
            "Có khoản chi bất thường nào {p} không?",
        ], {"p": ["hôm nay", "tuần này", "tháng này"]}, 20),
        ("anom_short_03", "genz", "messenger_v3", [
            "{time} có quẹt nhầm khoản nào bất thường ko {bot}",
            "tự dưng mất tiền check giao dịch đáng ngờ gấp {bot}",
            "autoencoder có báo bill nào bất thường hok {bot}",
        ], {"time": ["tối qua", "hôm nay", "đêm qua"], "bot": ["", "heo", "bot"]}, 22),
        ("anom_short_04", "formal", "messenger_v3", [
            "Khoản chi nào có điểm bất thường cao nhất {p}?",
            "Liệt kê giao dịch đột biến {p} giúp {subj}.",
        ], {"p": ["tuần này", "tháng này", "30 ngày qua"], "subj": ["tôi", "mình"]}, 18),
        ("anom_slang_05", "genz", "messenger_v3", [
            "soi thử coi {subj} có pha nào chi {adj} khiến hệ thống hú còi hok?",
            "vừa có thông báo bất thường là giao dịch nào vậy {bot}?",
        ], {"subj": ["tui", "mình"], "adj": ["quá tay", "giữa đêm", "dồn dập"], "bot": ["Heo", "bot"]}, 20),
    ])

    # FORECAST_MONTH_END (+5 groups => 21 groups)
    specs["FORECAST_MONTH_END"].extend([
        ("fc_short_01", "genz", "messenger_v3", [
            "dự báo tháng này",
            "dự báo cuối tháng {end}",
            "{p} hết bn tổng cộng nếu cứ đà này",
            "ăn mì tôm {q}",
        ], {"end": ["", "nha", "đi"], "p": ["cuối tháng", "hết tháng"], "q": ["chưa", "ko heo", "không", "ko bot"]}, 26),
        ("fc_short_02", "formal", "messenger_v3", [
            "Dự báo chi tiêu cuối tháng {m}",
            "Dự phóng ngân sách {m} giúp {subj}",
            "Cuối {m} có bị lố ngân sách không?",
        ], {"m": ["tháng này", "cuối tháng"], "subj": ["tôi", "mình"]}, 22),
        ("fc_short_03", "genz", "messenger_v3", [
            "đà đốt tiền này trụ nổi tới lương ko {bot}?",
            "ngày nào thì cháy túi vậy {bot}",
            "tới cuối tháng chắc bay mấy củ vậy {bot}",
        ], {"bot": ["Heo", "bot"]}, 18),
        ("fc_short_04", "formal", "messenger_v3", [
            "Ước tính tổng chi cuối tháng theo tốc độ {t}.",
            "Tốc độ tiêu trung bình mỗi ngày đang báo trước điều gì?",
        ], {"t": ["hiện tại", "tuần qua", "7 ngày qua"]}, 16),
        ("fc_slang_05", "genz", "messenger_v3", [
            "hết tháng này {subj} còn đồng nào ko hay âm ví luôn rồi {bot}?",
            "với tốc độ quẹt thẻ kiểu này thì ngày mấy vượt trần tháng hả {bot}?",
        ], {"subj": ["tui", "mình"], "bot": ["Heo", "bot", "trợ lý"]}, 22),
    ])

    # WALLET_HEALTH (+5 groups => 21 groups)
    specs["WALLET_HEALTH"].extend([
        ("wal_short_01", "genz", "messenger_v3", [
            "ví còn {q}",
            "số dư ví {q}",
            "tổng các ví {q}",
        ], {"q": ["bn", "nhiêu", "gì", "tiền ko", "thở nổi ko"]}, 26),
        ("wal_short_02", "formal", "messenger_v3", [
            "Kiểm tra số dư các ví giúp {subj}",
            "Sức khỏe ví hiện tại của {subj} thế nào?",
            "Tổng số dư hiện có là bao nhiêu?",
        ], {"subj": ["tôi", "mình"]}, 18),
        ("wal_short_03", "genz", "messenger_v3", [
            "trong két còn mấy củ vậy {bot}",
            "ví {w} còn bn {bot}",
            "mấy cái ví còn sống khỏe ko {bot}",
        ], {"w": ["tiền mặt", "momo", "ngân hàng", "chính", "zalopay"], "bot": ["", "Heo", "bot"]}, 26),
        ("wal_short_04", "formal", "messenger_v3", [
            "Còn lại bao nhiêu tiền khả dụng trong tài khoản {w}?",
            "Ví nào đang có số dư cao nhất của {subj}?",
        ], {"w": ["", "ngân hàng", "chính"], "subj": ["tôi", "mình"]}, 18),
        ("wal_slang_05", "genz", "messenger_v3", [
            "soi tổng tài sản trong tất cả ví hộ {subj} đi {bot}.",
            "hiện tại {subj} đang có bao nhiêu tiền mặt với tiền trong thẻ vậy?",
        ], {"subj": ["tui", "mình"], "bot": ["Heo", "bot"]}, 18),
    ])

    # STREAK_ADVICE (+6 groups => 22 groups)
    specs["STREAK_ADVICE"].extend([
        ("strk_short_01", "genz", "messenger_v3", [
            "streak mấy ngày {q}",
            "giữ streak {q}",
            "lên cấp {tier} sao",
        ], {"q": ["rồi", "vậy heo", "sao cho bền", "nữa lên cấp"], "tier": ["Hoàng Gia", "Kim Cương", "Vàng"]}, 28),
        ("strk_short_02", "formal", "messenger_v3", [
            "Chuỗi streak hiện tại của {subj} là bao nhiêu?",
            "Mẹo giữ streak tiết kiệm hiệu quả",
            "Làm sao duy trì chuỗi ngày đạt chuẩn?",
        ], {"subj": ["tôi", "mình"]}, 20),
        ("strk_short_03", "genz", "messenger_v3", [
            "sắp lên heo {tier} chưa {bot} ơi",
            "đứt streak thì làm sao cứu vãn {bot}",
            "mỗi ngày ghi bill đều giữ chuỗi kiểu gì vậy {bot}",
        ], {"tier": ["hoàng gia", "kim cương"], "bot": ["Heo", "bot"]}, 22),
        ("strk_short_04", "formal", "messenger_v3", [
            "{subj} đã đạt được bao nhiêu ngày an toàn tổng cộng?",
            "Cách nâng cao điểm kỷ luật chi tiêu hàng {p}.",
        ], {"subj": ["Tôi", "Mình"], "p": ["ngày", "tuần", "tháng"]}, 18),
        ("strk_slang_05", "genz", "messenger_v3", [
            "làm thế nào để {subj} cày streak đạt mốc {days} ngày liên tục?",
            "chỉ tui cách kẹp ví không vượt hạn mức để nuôi heo tiến hóa với {bot}!",
        ], {"subj": ["tui", "mình"], "days": ["7", "14", "30", "100"], "bot": ["Heo", "bot"]}, 24),
        ("strk_slang_06", "formal", "messenger_v3", [
            "Tổng số ngày đạt chuẩn tiết kiệm và chuỗi hiện tại của {subj} là bao nhiêu?",
            "Mục tiêu nào giúp {subj} giữ vững chuỗi ngày không vượt trần chi tiêu?",
        ], {"subj": ["tôi", "mình"]}, 18),
    ])

    # QUERY_LOANS (22 distinct groups => ~580+ unique rows)
    specs["QUERY_LOANS"] = [
        ("loan_f_01", "formal", "curated_v3", [
            "Hiện tại có ai đang mượn tiền {subj} không{end}",
            "Danh sách những người đang nợ tiền {subj} gồm ai{end}",
            "Tổng số tiền {subj} đang cho mượn là bao nhiêu{end}",
        ], {"subj": ["tôi", "mình", "em"], "end": ["?", " vậy?", " ạ?"]}, 28),
        ("loan_f_02", "formal", "curated_v3", [
            "{subj} đang mượn tiền của những ai và còn nợ bao nhiêu?",
            "Tổng số tiền {subj} đang đi mượn chưa trả là bao nhiêu?",
            "Kiểm tra các khoản {subj} đang vay hoặc đi mượn lúc này.",
        ], {"subj": ["tôi", "mình", "em"]}, 24),
        ("loan_f_03", "formal", "curated_v3", [
            "Có khoản cho mượn nào đã quá hạn trả chưa{end}",
            "Liệt kê các khoản ký gửi quá hạn giúp {subj}.",
            "Những ai đã trễ hẹn trả tiền cho {subj} rồi?",
        ], {"subj": ["tôi", "mình", "em"], "end": ["?", " trợ lý?"]}, 24),
        ("loan_f_04", "formal", "curated_v3", [
            "Tình hình mục Ký gửi của {subj} hiện nay thế nào?",
            "Thống kê tổng hợp các khoản cho mượn và đi mượn đang mở.",
            "Xem nhanh số dư ròng các khoản ký gửi hiện tại.",
        ], {"subj": ["tôi", "mình", "em"]}, 20),
        ("loan_f_05", "formal", "curated_v3", [
            "Kiểm tra giúp {subj} xem {name} còn nợ bao nhiêu tiền.",
            "{name} đã trả hết tiền mượn hôm trước chưa vậy?",
        ], {"subj": ["tôi", "mình"], "name": ["An", "Lan", "Minh", "Nam", "Huy", "Trang", "Bảo", "Ngọc"]}, 32),
        ("loan_f_06", "formal", "curated_v3", [
            "Bao nhiêu khoản cho mượn vẫn chưa được tất toán?",
            "Còn ai chưa thanh toán xong tiền mượn trong tab Ký gửi không?",
        ], {}, 14),
        ("loan_f_07", "formal", "curated_v3", [
            "Khoản nào tôi cho bạn bè mượn sắp đến hạn trả rồi?",
            "Kiểm tra hạn trả nợ đối với các khoản ký gửi đang mở.",
        ], {}, 14),
        ("loan_f_08", "formal", "curated_v3", [
            "Tôi đã thu hồi được bao nhiêu tiền cho mượn tháng này?",
            "Có phát sinh khoản vay mượn mới nào tuần này không?",
        ], {}, 14),
        ("loan_g_01", "genz", "curated_v3", [
            "Ai đang nợ {subj} chưa trả vậy {bot}?",
            "Điểm danh mấy con nợ đang thiếu lúa {subj} coi {bot}.",
            "Còn ai đang cầm tiền của {subj} mà chưa bank lại ko?",
        ], {"subj": ["tui", "mình", "tớ"], "bot": ["Heo", "bot", "trợ lý"]}, 30),
        ("loan_g_02", "genz", "curated_v3", [
            "Check sổ nợ xem {subj} đang nợ ai bao nhiêu nè {bot}.",
            "{subj} có đang thiếu tiền ai chưa trả hok {bot}?",
            "Mục đi mượn của {subj} tổng cộng hết bn tiền rồi?",
        ], {"subj": ["tui", "mình", "tớ"], "bot": ["Heo", "bot"]}, 24),
        ("loan_g_03", "genz", "curated_v3", [
            "Có khoản nợ nào quá hạn rồi chỉ điểm tui đi đòi coi {bot}.",
            "Ai quá hạn trả nợ rồi báo {subj} gửi tín hiệu vũ trụ cái.",
            "Mấy kèo cho mượn trễ deadline trả hết chưa {bot}?",
        ], {"subj": ["tui", "mình"], "bot": ["Heo", "bot"]}, 22),
        ("loan_g_04", "genz", "curated_v3", [
            "Soi dùm tab ký gửi coi còn tổng bn tiền ngoài đường.",
            "Cho bạn mượn tổng cộng hết mấy củ rồi vậy {bot}?",
            "Tiền cho vay nằm ở ngoài hết bao nhiêu lúa rồi?",
        ], {"bot": ["Heo", "trợ lý", "bot"]}, 18),
        ("loan_g_05", "genz", "curated_v3", [
            "Kiểm tra giúp {subj} xem {name} trả nợ xong chưa nè.",
            "Thằng bạn {name} còn thiếu tui mấy trăm k nữa vậy {bot}?",
        ], {"subj": ["tui", "tớ"], "name": ["Tuấn", "Khang", "Linh", "Vy", "Hoàng", "Phúc", "Duy"], "bot": ["Heo", "bot"]}, 30),
        ("loan_g_06", "genz", "curated_v3", [
            "Gợi ý xem hôm nay nên nhắc nợ ai trước nè {bot}.",
            "Trong mục ký gửi có ai sắp tới ngày trả tiền chưa?",
        ], {"bot": ["Heo", "bot", "bồ"]}, 16),
        ("loan_short_01", "genz", "messenger_v3", [
            "ai đang nợ",
            "ai nợ tui",
            "nợ quá hạn",
            "check ký gửi",
            "xem cho mượn",
            "mượn ai bn",
            "tổng tiền cho mượn",
            "ai chưa trả tiền",
            "sổ nợ còn ai",
            "đòi nợ ai giờ",
        ], {}, 18),
        ("loan_short_02", "genz", "messenger_v3", [
            "ký gửi còn mấy khoản",
            "đang cho vay bn",
            "đang vay ai ko",
            "tất toán hết chưa",
            "con nợ nào trễ hạn",
        ], {}, 16),
        ("loan_f_09", "formal", "curated_v3", [
            "Tổng hợp số tiền người khác còn nợ {subj} hiện tại.",
            "Có bao nhiêu giao dịch ký gửi đang ở trạng thái chờ trả?",
            "Kiểm tra tiến độ trả nợ từng phần của các khoản cho mượn.",
        ], {"subj": ["tôi", "mình"]}, 16),
        ("loan_g_07", "genz", "curated_v3", [
            "Bạn bè mượn tiền {subj} tổng hết mấy triệu rồi?",
            "Tiền đi mượn về tuần này đã trả bớt được đồng nào chưa?",
            "Báo cáo tình hình cho mượn với mượn hộ {subj} cái.",
        ], {"subj": ["tui", "tớ"]}, 18),
        ("loan_g_08", "genz", "curated_v3", [
            "Kèo cho mượn cà phê ăn trưa cộng dồn hết bn rồi?",
            "Sao ví mỏng thế, có phải tiền kẹt bên mục cho mượn hết rồi ko?",
            "Mở tab ký gửi ra đếm giùm tui còn bao nhiêu khoản chưa đóng.",
        ], {}, 16),
        ("loan_f_10", "formal", "curated_v3", [
            "Chi tiết các khoản cho vay và đi vay chưa hoàn thành.",
            "{subj} cần xem lại tất cả khoản nợ đang mở theo đối tác.",
        ], {"subj": ["Tôi", "Mình"]}, 14),
        ("loan_g_09", "genz", "messenger_v3", [
            "cho bạn vay {amt} ghi bên ký gửi giờ tổng cộng đòi được mấy người rồi {bot}?",
            "tiền cho mượn cộng với tiền đi mượn bên ký gửi chênh lệch bao nhiêu?",
        ], {"amt": ["hôm bữa", "tuần trước", "tháng trước"], "bot": ["Heo", "bot"]}, 16),
        ("loan_f_11", "formal", "curated_v3", [
            "Người nào đang nợ {subj} lâu nhất mà vẫn chưa trả đồng nào?",
            "Thống kê số lượng người đang vay tiền {subj} trong năm nay.",
        ], {"subj": ["tôi", "mình"]}, 12),
    ]

    # 10. Real-world Companion & Hard-Negatives for OUT_OF_SCOPE (v3)
    specs["OUT_OF_SCOPE"] = [
        # Hard-negative Group A: Hypothetical What-If Spend proposals -> must route to Companion / Gemini!
        ("oos_whatif_01", "genz", "companion_v3", [
            "{subj} tiêu thêm {amt} nha",
            "{subj} chi thêm {amt} {tail}",
            "{subj} xài thêm {amt} nữa {tail}",
            "mua thêm {item} {amt} {tail}",
            "ăn thêm {food} {amt} nha {bot}",
        ], {
            "subj": ["tui", "mình", "tớ", "em"],
            "amt": ["10k", "20k", "50k", "100k", "150k", "200k", "500k", "1tr2"],
            "tail": ["nha", "được ko?", "ổn ko?", "có sao không?", "nổi ko?"],
            "item": ["cái áo", "ly trà sữa", "cuốn sách", "cặp tai nghe"],
            "food": ["tô bún", "gói snack", "ly cà phê"],
            "bot": ["Heo", "bồ"],
        }, 64),
        ("oos_whatif_02", "formal", "companion_v3", [
            "Nếu {subj} chi thêm {amt} nữa hôm nay có sao không?",
            "Có nên mua {item} giá {amt} vào lúc này không?",
            "{subj} đang phân vân không biết có nên đặt {item} {amt} không.",
            "Chốt đơn {item} khoảng {amt} ngay bây giờ có hợp lý không?",
        ], {
            "subj": ["tôi", "mình"],
            "amt": ["30k", "100k", "300k", "1.5 triệu", "$20"],
            "item": ["đôi giày", "tai nghe", "chiếc áo khoác", "bàn phím cơ"],
        }, 44),
        ("oos_whatif_03", "genz", "companion_v3", [
            "lỡ quẹt thêm {amt} mất tiêu rồi",
            "tính mua {item} mà sợ tốn kém quá",
            "định chốt {item} {amt} trên shopee ổn áp hok heo",
            "tiêu thêm {amt} tối nay có sao ko nhỉ",
        ], {"amt": ["10k", "45k", "120k", "2 xị"], "item": ["cái túi", "ly matcha", "đôi dép"]}, 32),
        # Hard-negative Group B: Chat transaction logging requests (must NOT trigger statistical lookup!)
        ("oos_log_01", "genz", "companion_v3", [
            "ghi giùm {subj} {amt} tiền {cat}",
            "vừa chi {amt} mua {cat} đó",
            "thêm giao dịch {amt} {cat} giúp {subj}",
            "mới trả {amt} cho {cat} nè",
        ], {
            "subj": ["tui", "mình"],
            "amt": ["25k", "35k", "50k", "120k"],
            "cat": ["bún bò", "cà phê", "xăng xe", "trà sữa", "ăn trưa"],
        }, 36),
        # Hard-negative Group C: Food / Leisure suggestions
        ("oos_food_01", "genz", "companion_v3", [
            "tối nay ăn gì cho ngon mà rẻ hả {bot}?",
            "trưa nay ăn món gì vừa bụng vừa nhẹ ví đây {bot}?",
            "cuối tuần đi đâu chơi chill chill đỡ tốn tiền vậy {bot}?",
            "gợi ý cho {subj} mấy món ăn khuya bình dân với.",
            "sáng nay uống gì cho tỉnh táo mà hợp túi tiền nhỉ?",
        ], {"bot": ["Heo", "bồ", "trợ lý"], "subj": ["tui", "mình"]}, 36),
        # Hard-negative Group D: Emotional venting & life chat
        ("oos_emo_01", "genz", "companion_v3", [
            "hôm nay chạy deadline mệt rã rời luôn {bot} ơi",
            "sáng giờ áp lực công việc quá chẳng muốn làm gì",
            "nay tâm trạng tụt mood ghê muốn tâm sự xíu với {bot}",
            "vừa cãi nhau với người yêu buồn quá trời",
            "stress bài tập cuối kỳ quá ngủ không nổi luôn",
            "thấy chán nản quá kể {bot} nghe cho đỡ buồn",
        ], {"bot": ["Heo", "bạn ơi"]}, 28),
        # Hard-negative Group E: Greetings & Gratitude / Praise
        ("oos_greet_01", "genz", "companion_v3", [
            "hello heo ơi",
            "chào buổi sáng nhé trợ lý",
            "chúc heo ngủ ngon nha",
            "cảm ơn heo nhiều lắm luôn á",
            "heo dễ thương với thông minh quá đi",
            "tạm biệt bạn nha mai nói chuyện tiếp",
        ], {}, 20),
        # Hard-negative Group F: General open financial advice & lifestyle rules
        ("oos_advice_01", "formal", "companion_v3", [
            "Quy tắc 50 30 20 chia thu nhập như thế nào cho người mới đi làm?",
            "Nên để quỹ dự phòng khẩn cấp bao nhiêu tháng chi tiêu là hợp lý?",
            "Làm sao phân biệt giữa nhu cầu thiết yếu và mua sắm bốc đồng?",
            "Gửi tiết kiệm ngân hàng hay mua vàng tích lũy an toàn hơn?",
            "Lương 10 triệu ở Sài Gòn nên phân bổ tiền nhà và ăn uống thế nào?",
            "Phương pháp Kakeibo của người Nhật áp dụng ra sao?",
        ], {}, 28),
        # Hard-negative Group G: App usage & non-stats help
        ("oos_app_01", "formal", "companion_v3", [
            "Làm sao để thêm ảnh hóa đơn bằng camera trong app?",
            "Cách ghim widget Heo Đất ra màn hình chính Android là gì?",
            "Muốn đổi đơn vị tiền tệ từ đồng sang USD thì vào đâu?",
            "App có hỗ trợ đồng bộ dữ liệu khi đổi điện thoại mới không?",
            "Chỉnh tính cách của Heo sang Gắt hoặc Chuẩn ở chỗ nào?",
            "Xuất báo cáo chi tiêu ra file CSV để mở Excel như thế nào?",
        ], {}, 24),
        # General small talk & out-of-domain trivia
        ("oos_misc_01", "genz", "companion_v3", [
            "Thời tiết {city} hôm nay nắng hay mưa vậy?",
            "Gợi ý giúp mình vài bộ phim hài hay xem cuối tuần nhé.",
            "Kể một câu chuyện cười ngắn cho đỡ buồn ngủ đi bạn.",
            "Quán cà phê nào ở {city} yên tĩnh để học bài vậy?",
        ], {"city": ["Sài Gòn", "Hà Nội", "Đà Nẵng", "Cần Thơ"]}, 24),
        ("oos_misc_02", "formal", "companion_v3", [
            "Giá vàng SJC hôm nay tăng hay giảm so với hôm qua?",
            "Tỷ giá USD sang VND hiện tại trên thị trường là bao nhiêu?",
            "Lãi suất gửi tiết kiệm kỳ hạn 6 tháng hiện nay khoảng mấy phần trăm?",
            "Ứng dụng này hỗ trợ những tính năng thông minh nào?",
        ], {}, 20),
        ("oos_lifestyle_01", "genz", "companion_v3", [
            "tối nay mình rủ hội bạn đi ăn lẩu liệu có ổn không {bot}?",
            "muốn đổi sang nghề thiết kế đồ họa thì nên chuẩn bị gì trước?",
            "cuối tuần nên ở nhà nấu ăn hay đi xem phim ngoài rạp nhỉ?",
            "làm sao để ngủ sớm hơn vào buổi tối cho đỡ mệt mỏi?",
        ], {"bot": ["Heo", "bạn ơi"]}, 20),
    ]
    return specs


def main() -> None:
    v2 = load_v2_module()
    rng = random.Random(SEED)

    v2_specs = v2.build_template_specs()
    # Keep 100% of v2's 8 statistical intents, but retain only 4 representative UIT-VSFC groups
    # so OUT_OF_SCOPE focuses on realistic companion hard-negatives & What-If queries!
    rebalanced_oos_v2 = [
        g for g in v2_specs["OUT_OF_SCOPE"]
        if g[0] in {"oos_uit_01", "oos_uit_02", "oos_uit_04", "oos_trap_01", "oos_trap_02", "oos_trap_03", "oos_trap_06", "oos_trap_07"}
    ]

    v3_ext = build_v3_extension_specs()
    combined_specs: Dict[str, list] = {}
    for intent in LABELS:
        if intent == "QUERY_LOANS":
            combined_specs[intent] = list(v3_ext["QUERY_LOANS"])
        elif intent == "OUT_OF_SCOPE":
            combined_specs[intent] = rebalanced_oos_v2 + list(v3_ext["OUT_OF_SCOPE"])
        else:
            combined_specs[intent] = list(v2_specs[intent]) + list(v3_ext[intent])

    # Temporarily augment v2 TYPO_PAIRS so typo augmentation includes short-chat abbreviations too
    v2.TYPO_PAIRS.extend(V3_TYPO_PAIRS)

    all_rows: List[Dict[str, str]] = []
    seen_keys = set()

    def add_row(row: Dict[str, str]) -> bool:
        key = v2.normalize_key(row["text"])
        if not key or key in seen_keys:
            return False
        seen_keys.add(key)
        all_rows.append(row)
        return True

    base_rows: List[Dict[str, str]] = []
    for intent in LABELS:
        for group_id, style, source, templates, slots, max_items in combined_specs[intent]:
            expanded = v2.expand_group(intent, group_id, style, source, templates, slots, rng, max_items)
            base_rows.extend(expanded)

    base_rows.sort(key=lambda r: (r["intent"], r["template_group_id"], r["text"]))
    for row in base_rows:
        add_row(row)

    derived_candidates = list(base_rows)
    rng.shuffle(derived_candidates)
    for row in derived_candidates:
        add_row(
            {
                "text": v2.strip_accents(row["text"]),
                "intent": row["intent"],
                "style": "no_accent",
                "template_group_id": row["template_group_id"],
                "source": row["source"],
            }
        )
        if rng.random() < 0.92:
            add_row(
                {
                    "text": v2.inject_realistic_typo(row["text"], rng),
                    "intent": row["intent"],
                    "style": "typo",
                    "template_group_id": row["template_group_id"],
                    "source": row["source"],
                }
            )
        if rng.random() < 0.45:
            slang_text = row["text"]
            for src, dst in V3_TYPO_PAIRS[:8]:
                if src in slang_text.lower():
                    slang_text = re.sub(re.escape(src), dst, slang_text, count=1, flags=re.IGNORECASE)
                    break
            add_row(
                {
                    "text": v2.strip_accents(slang_text),
                    "intent": row["intent"],
                    "style": "slang_short",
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
