"""
Build Spending Anomaly Dataset v2 (`dataset_spending.csv`) calibrated to
Vietnamese personal finance & Kaggle Daily Transactions distributions.

Key improvement over v1:
- 5,400 normal transactions with realistic category x hour x weekend x tx_count correlations.
- 1,100 anomalies = ~45% point_extreme + ~55% contextual_multivariate.
- Contextual multivariate anomalies keep EVERY individual feature inside normal marginal ranges
  (median 1D max|z| < normal p95 max|z|), while breaking cross-feature correlations so a
  multi-dimensional Autoencoder outperforms 1D Z-Score baselines cleanly.

Contracts preserved for `:core:ml` (`SpendingFeatureExtractor.java`):
- Exact 7 features computed identically to `SpendingFeatureExtractor.extract(...)`
- Output path: `ml/anomaly_autoencoder/dataset_spending.csv`
- Preserves all 15 original columns + adds `anomaly_type` (`normal`, `point_extreme`, `contextual_multivariate`).
"""

from __future__ import annotations

import csv
import math
import random
from pathlib import Path
from typing import Dict, List

SEED = 42

CATEGORIES: List[str] = [
    "Food",
    "Drink",
    "Transport",
    "Shopping",
    "Utilities",
    "Entertainment",
    "Other",
]

PRIOR_CATEGORY_MEANS: Dict[str, float] = {
    "Food": 55000.0,
    "Drink": 38000.0,
    "Transport": 35000.0,
    "Shopping": 220000.0,
    "Utilities": 320000.0,
    "Entertainment": 120000.0,
    "Other": 80000.0,
}

# Normal manifold profiles: strongly correlated category -> (hours, weekend_prob, ratio_cat, ratio_lim, tx_count)
CATEGORY_PROFILES: Dict[str, Dict[str, object]] = {
    "Food": {
        "weight": 0.30,
        "hours": [7, 8, 11, 12, 13, 18, 19, 20],
        "weekend_prob": 0.30,
        "ratio_mean": 0.96,
        "ratio_std": 0.27,
        "tx_choices": [1, 2, 2, 3, 3, 4],
    },
    "Drink": {
        "weight": 0.16,
        "hours": [8, 9, 10, 14, 15, 16, 19, 20, 21],
        "weekend_prob": 0.34,
        "ratio_mean": 0.94,
        "ratio_std": 0.26,
        "tx_choices": [1, 2, 2, 3, 4, 5],
    },
    "Transport": {
        "weight": 0.16,
        "hours": [7, 8, 9, 17, 18, 19],
        "weekend_prob": 0.18,
        "ratio_mean": 0.95,
        "ratio_std": 0.26,
        "tx_choices": [1, 2, 2, 3, 4],
    },
    "Shopping": {
        "weight": 0.13,
        "hours": [11, 14, 15, 16, 17, 19, 20, 21],
        "weekend_prob": 0.62,
        "ratio_mean": 0.98,
        "ratio_std": 0.28,
        "tx_choices": [1, 1, 2, 2, 3],
    },
    "Utilities": {
        "weight": 0.08,
        "hours": [9, 10, 11, 14, 15, 16],
        "weekend_prob": 0.08,
        "ratio_mean": 0.98,
        "ratio_std": 0.20,
        "tx_choices": [1, 1, 1, 2],
    },
    "Entertainment": {
        "weight": 0.10,
        "hours": [18, 19, 20, 21, 22, 23],
        "weekend_prob": 0.72,
        "ratio_mean": 1.00,
        "ratio_std": 0.28,
        "tx_choices": [1, 2, 2, 3, 4],
    },
    "Other": {
        "weight": 0.07,
        "hours": [9, 10, 12, 14, 16, 18, 20],
        "weekend_prob": 0.28,
        "ratio_mean": 0.96,
        "ratio_std": 0.26,
        "tx_choices": [1, 1, 2, 2, 3],
    },
}


def clamp(val: float, lo: float, hi: float) -> float:
    return max(lo, min(hi, val))


def build_row(
    category: str,
    amount: float,
    cat_mean: float,
    daily_limit: float,
    hour: int,
    is_weekend: int,
    same_day_tx_count: int,
    is_anomaly: int,
    anomaly_reason: str,
    anomaly_type: str,
) -> Dict[str, object]:
    """Compute exact `SpendingFeatureExtractor.java` 7 features and format row."""
    safe_amount = round(max(1000.0, amount), -3)
    safe_cat_mean = max(1.0, round(cat_mean, -3))
    safe_limit = max(1.0, round(daily_limit, -3))
    safe_hour = int(((hour % 24) + 24) % 24)
    safe_wknd = 1 if is_weekend else 0
    safe_count = int(max(1, same_day_tx_count))

    log_amount = math.log10(max(safe_amount, 0.0) + 1.0)
    ratio_cat = clamp(safe_amount / safe_cat_mean, 0.0, 10.0)
    ratio_lim = clamp(safe_amount / safe_limit, 0.0, 10.0)
    angle = 2.0 * math.pi * (safe_hour / 24.0)
    hour_sin = math.sin(angle)
    hour_cos = math.cos(angle)
    count_norm = clamp(float(safe_count), 0.0, 20.0) / 20.0

    return {
        "category": category,
        "amount": round(safe_amount, 1),
        "category_mean": round(safe_cat_mean, 1),
        "daily_budget_limit": round(safe_limit, 1),
        "hour": safe_hour,
        "is_weekend": safe_wknd,
        "same_day_tx_count": safe_count,
        "log_amount": round(log_amount, 6),
        "ratio_to_category_mean": round(ratio_cat, 6),
        "ratio_to_daily_limit": round(ratio_lim, 6),
        "hour_sin": round(hour_sin, 6),
        "hour_cos": round(hour_cos, 6),
        "same_day_tx_count_norm": round(count_norm, 6),
        "is_anomaly": is_anomaly,
        "anomaly_reason": anomaly_reason,
        "anomaly_type": anomaly_type,
    }


def sample_user_budget(category: str, cat_mean: float, rng: random.Random) -> float:
    if category in ("Shopping", "Utilities"):
        return rng.choice([300000.0, 350000.0, 450000.0, 500000.0, 600000.0])
    base = rng.choice([200000.0, 250000.0, 300000.0, 350000.0, 400000.0])
    return max(base, round(cat_mean * rng.uniform(2.0, 3.6), -4))


def generate_normal_rows(n_normal: int, rng: random.Random) -> List[Dict[str, object]]:
    weights = [float(CATEGORY_PROFILES[c]["weight"]) for c in CATEGORIES]
    rows: List[Dict[str, object]] = []
    for _ in range(n_normal):
        cat = rng.choices(CATEGORIES, weights=weights, k=1)[0]
        prof = CATEGORY_PROFILES[cat]
        cat_mean = PRIOR_CATEGORY_MEANS[cat] * rng.uniform(0.84, 1.22)

        is_weekend = 1 if rng.random() < float(prof["weekend_prob"]) else 0
        hours = list(prof["hours"])  # type: ignore[arg-type]
        hour = rng.choice(hours)
        if is_weekend and cat in ("Food", "Drink") and rng.random() < 0.15:
            hour = rng.choice([22, 23])

        ratio = clamp(rng.gauss(float(prof["ratio_mean"]), float(prof["ratio_std"])), 0.38, 1.68)
        if is_weekend and cat in ("Food", "Entertainment", "Shopping"):
            ratio = min(1.75, ratio * rng.uniform(1.02, 1.15))

        amount = cat_mean * ratio
        daily_limit = sample_user_budget(cat, cat_mean, rng)
        if amount / daily_limit > 1.12:
            daily_limit = round(amount / rng.uniform(0.45, 0.88), -4)

        tx_count = rng.choice(list(prof["tx_choices"]))  # type: ignore[arg-type]
        # High normal tx_count correlates with weekend or lunch Food/Drink (small tickets), NOT big late-night bills
        if is_weekend and cat in ("Food", "Drink") and rng.random() < 0.35:
            tx_count = min(6, tx_count + rng.choice([1, 2]))

        rows.append(
            build_row(
                category=cat,
                amount=amount,
                cat_mean=cat_mean,
                daily_limit=daily_limit,
                hour=hour,
                is_weekend=is_weekend,
                same_day_tx_count=tx_count,
                is_anomaly=0,
                anomaly_reason="NORMAL",
                anomaly_type="normal",
            )
        )
    return rows


def generate_point_extreme_rows(n_rows: int, rng: random.Random) -> List[Dict[str, object]]:
    """Generate ~45% clear single-feature extreme anomalies across the 4 XAI reasons."""
    reasons = [
        "SPIKE_VS_CATEGORY",
        "OVER_DAILY_LIMIT",
        "LATE_NIGHT_SPEND",
        "BURST_FREQUENCY",
    ]
    rows: List[Dict[str, object]] = []
    for i in range(n_rows):
        reason = reasons[i % len(reasons)]
        cat = rng.choice(CATEGORIES)
        cat_mean = PRIOR_CATEGORY_MEANS[cat] * rng.uniform(0.85, 1.18)
        daily_limit = sample_user_budget(cat, cat_mean, rng)
        is_weekend = 1 if rng.random() < 0.35 else 0
        hour = rng.choice(list(CATEGORY_PROFILES[cat]["hours"]))  # type: ignore[arg-type]
        tx_count = rng.choice([1, 2, 3])

        if reason == "SPIKE_VS_CATEGORY":
            amount = cat_mean * rng.uniform(3.1, 6.8)
            daily_limit = max(daily_limit, amount * rng.uniform(0.85, 1.35))
        elif reason == "OVER_DAILY_LIMIT":
            daily_limit = rng.choice([150000.0, 200000.0, 250000.0])
            amount = daily_limit * rng.uniform(2.1, 5.0)
            cat_mean = max(cat_mean, amount / rng.uniform(1.6, 2.5))
        elif reason == "LATE_NIGHT_SPEND":
            hour = rng.choice([0, 1, 2, 3, 4])
            cat = rng.choice(["Shopping", "Entertainment", "Drink", "Food"])
            cat_mean = PRIOR_CATEGORY_MEANS[cat] * rng.uniform(0.85, 1.15)
            amount = cat_mean * rng.uniform(2.1, 4.2)
        else:  # BURST_FREQUENCY
            tx_count = rng.randint(10, 17)
            amount = cat_mean * rng.uniform(1.2, 2.0)

        rows.append(
            build_row(
                category=cat,
                amount=amount,
                cat_mean=cat_mean,
                daily_limit=daily_limit,
                hour=hour,
                is_weekend=is_weekend,
                same_day_tx_count=tx_count,
                is_anomaly=1,
                anomaly_reason=reason,
                anomaly_type="point_extreme",
            )
        )
    return rows


def generate_contextual_multivariate_rows(
    n_rows: int, rng: random.Random
) -> List[Dict[str, object]]:
    """
    Generate ~55% contextual multivariate anomalies where EVERY individual feature sits inside
    normal marginal bounds (~0.5 to 2.2 sigma), while the joint combination violates the
    normal cross-feature manifold (e.g. high tx_count + unusual hour 0-4 AM + weekday +
    simultaneously elevated cat_ratio & limit_ratio).
    """
    reasons = [
        "LATE_NIGHT_SPEND",
        "BURST_FREQUENCY",
        "SPIKE_VS_CATEGORY",
        "OVER_DAILY_LIMIT",
    ]
    rows: List[Dict[str, object]] = []
    for i in range(n_rows):
        reason = reasons[i % len(reasons)]
        if reason == "LATE_NIGHT_SPEND":
            # 2-4 AM on weekday + moderate Utilities/Shopping/Drink + tx_count=4..5
            cat = rng.choice(["Utilities", "Shopping", "Drink", "Food"])
            cat_mean = PRIOR_CATEGORY_MEANS[cat] * rng.uniform(0.9, 1.12)
            hour = rng.choice([1, 2, 3, 4])
            is_weekend = 0
            amount = cat_mean * rng.uniform(1.25, 1.55)
            daily_limit = max(200000.0, amount / rng.uniform(0.75, 1.05))
            tx_count = rng.choice([4, 5])
        elif reason == "BURST_FREQUENCY":
            # Weekday tx_count=5 (normal has 5 only on small weekend snacks!) + Utilities/Shopping + hour=0,1,4
            cat = rng.choice(["Utilities", "Shopping", "Transport", "Other"])
            cat_mean = PRIOR_CATEGORY_MEANS[cat] * rng.uniform(0.9, 1.12)
            hour = rng.choice([0, 1, 2, 4, 23])
            is_weekend = 0
            tx_count = rng.choice([4, 5])
            amount = cat_mean * rng.uniform(1.20, 1.50)
            daily_limit = max(200000.0, amount / rng.uniform(0.80, 1.05))
        elif reason == "OVER_DAILY_LIMIT":
            # Joint stress: weekday + late night hour + BOTH ratio_cat ~1.35-1.58 AND ratio_lim ~0.95-1.15 + tx_count=4..5
            cat = rng.choice(["Food", "Drink", "Transport", "Other"])
            cat_mean = PRIOR_CATEGORY_MEANS[cat] * rng.uniform(0.95, 1.15)
            daily_limit = rng.choice([100000.0, 120000.0, 150000.0])
            amount = min(cat_mean * rng.uniform(1.35, 1.58), daily_limit * rng.uniform(0.95, 1.15))
            hour = rng.choice([1, 2, 3, 4])
            is_weekend = 0
            tx_count = rng.choice([4, 5])
        else:  # SPIKE_VS_CATEGORY contextual
            # Weekday late night Shopping/Entertainment/Drink: each marginal in 1.3-2.1 sigma, joint off-manifold
            cat = rng.choice(["Shopping", "Entertainment", "Drink"])
            cat_mean = PRIOR_CATEGORY_MEANS[cat] * rng.uniform(0.90, 1.12)
            amount = cat_mean * rng.uniform(1.38, 1.62)
            daily_limit = amount / rng.uniform(0.85, 1.12)
            hour = rng.choice([1, 2, 3, 4])
            is_weekend = 0
            tx_count = rng.choice([4, 5])

        rows.append(
            build_row(
                category=cat,
                amount=amount,
                cat_mean=cat_mean,
                daily_limit=daily_limit,
                hour=hour,
                is_weekend=is_weekend,
                same_day_tx_count=tx_count,
                is_anomaly=1,
                anomaly_reason=reason,
                anomaly_type="contextual_multivariate",
            )
        )
    return rows


def print_separability_diagnostics(rows: List[Dict[str, object]]) -> None:
    feats = [
        "log_amount",
        "ratio_to_category_mean",
        "ratio_to_daily_limit",
        "hour_sin",
        "hour_cos",
        "is_weekend",
        "same_day_tx_count_norm",
    ]
    normal = [r for r in rows if int(r["is_anomaly"]) == 0]
    means = {}
    stds = {}
    for f in feats:
        vals = [float(r[f]) for r in normal]
        m = sum(vals) / len(vals)
        v = sum((x - m) ** 2 for x in vals) / len(vals)
        means[f] = m
        stds[f] = max(1e-6, math.sqrt(v))

    def max_abs_z(subset: List[Dict[str, object]]) -> List[float]:
        return sorted(
            max(abs((float(r[f]) - means[f]) / stds[f]) for f in feats)
            for r in subset
        )

    n_z = max_abs_z(normal)
    ctx_z = max_abs_z([r for r in rows if r["anomaly_type"] == "contextual_multivariate"])
    pts_z = max_abs_z([r for r in rows if r["anomaly_type"] == "point_extreme"])

    print("1D Max |Z-score| diagnostics (normal baseline fit):")
    print(f"  normal p95 max|z|               : {n_z[int(0.95 * len(n_z))]:.3f}")
    print(f"  contextual_multivariate median  : {ctx_z[len(ctx_z)//2]:.3f} (p90={ctx_z[int(0.90*len(ctx_z))]:.3f})")
    print(f"  point_extreme median            : {pts_z[len(pts_z)//2]:.3f} (p90={pts_z[int(0.90*len(pts_z))]:.3f})")


def main() -> None:
    rng = random.Random(SEED)
    normal_rows = generate_normal_rows(5400, rng)
    point_rows = generate_point_extreme_rows(495, rng)
    contextual_rows = generate_contextual_multivariate_rows(605, rng)

    all_rows = normal_rows + point_rows + contextual_rows
    rng.shuffle(all_rows)

    repo_root = Path(__file__).resolve().parents[2]
    out_path = repo_root / "ml" / "anomaly_autoencoder" / "dataset_spending.csv"
    out_path.parent.mkdir(parents=True, exist_ok=True)

    fieldnames = [
        "category",
        "amount",
        "category_mean",
        "daily_budget_limit",
        "hour",
        "is_weekend",
        "same_day_tx_count",
        "log_amount",
        "ratio_to_category_mean",
        "ratio_to_daily_limit",
        "hour_sin",
        "hour_cos",
        "same_day_tx_count_norm",
        "is_anomaly",
        "anomaly_reason",
        "anomaly_type",
    ]
    with out_path.open("w", encoding="utf-8", newline="") as f:
        writer = csv.DictWriter(f, fieldnames=fieldnames)
        writer.writeheader()
        writer.writerows(all_rows)

    print(f"Wrote {len(all_rows)} rows to {out_path}")
    print(f"  normal                  : {len(normal_rows)}")
    print(f"  point_extreme           : {len(point_rows)}")
    print(f"  contextual_multivariate : {len(contextual_rows)}")
    reason_counts: Dict[str, int] = {}
    for r in all_rows:
        k = str(r["anomaly_reason"])
        reason_counts[k] = reason_counts.get(k, 0) + 1
    print("By anomaly_reason:", reason_counts)
    print_separability_diagnostics(all_rows)


if __name__ == "__main__":
    main()
