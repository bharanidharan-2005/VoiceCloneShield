"""
Evaluation metrics for anti-spoofing and scam-detection benchmarks (Module 11).

Computes:
- Equal Error Rate (EER) and EER threshold
- Precision, Recall, F1-score, ROC-AUC, False-Positive Rate (FPR)
- Stratified reporting by language, codec, noise level, and audio duration
- Latency & RSS memory consumption helper

Never fabricates or hardcodes benchmark scores.
"""

from __future__ import annotations

import os
import time
from dataclasses import dataclass, field
from typing import Callable, Dict, Iterable, List, Optional, Sequence, Tuple

import numpy as np
import psutil
from sklearn.metrics import f1_score, precision_score, recall_score, roc_auc_score, roc_curve


@dataclass
class BinaryEvalMetrics:
    count: int
    eer: float
    eer_threshold: float
    roc_auc: Optional[float]
    precision_spoof: float
    recall_spoof: float
    f1_spoof: float
    false_positive_rate: float
    false_acceptance_rate: float
    false_rejection_rate: float


def compute_eer(y_true_bonafide: Sequence[int], scores_bonafide: Sequence[float]) -> Tuple[float, float]:
    """
    Compute Equal Error Rate (EER) where False Acceptance Rate == False Rejection Rate.
    y_true_bonafide: 1 for bona fide, 0 for spoof.
    scores_bonafide: higher score => more bona fide (e.g., AASIST logit_margin or bonafide_logit).
    """
    y_true = np.asarray(y_true_bonafide, dtype=int)
    scores = np.asarray(scores_bonafide, dtype=float)
    if len(np.unique(y_true)) < 2:
        raise ValueError("EER computation requires both bona fide (1) and spoof (0) samples.")

    fpr, tpr, thresholds = roc_curve(y_true, scores, pos_label=1)
    fnr = 1.0 - tpr
    abs_diffs = np.abs(fpr - fnr)
    idx = int(np.argmin(abs_diffs))
    eer = float((fpr[idx] + fnr[idx]) / 2.0)
    return round(eer, 6), round(float(thresholds[idx]), 6)


def compute_classification_metrics(
    y_true_bonafide: Sequence[int],
    scores_bonafide: Sequence[float],
    spoof_threshold: float = 0.0,
) -> BinaryEvalMetrics:
    """
    Calculate EER, ROC-AUC, and spoof-detection precision, recall, F1, and FPR.
    Positive class for spoof metrics = spoof (y == 0, predicted when score <= spoof_threshold).
    """
    y_true_bf = np.asarray(y_true_bonafide, dtype=int)
    scores = np.asarray(scores_bonafide, dtype=float)
    y_true_spoof = 1 - y_true_bf
    y_pred_spoof = (scores <= spoof_threshold).astype(int)

    eer, eer_thresh = compute_eer(y_true_bf, scores)
    auc = float(roc_auc_score(y_true_bf, scores))

    prec = float(precision_score(y_true_spoof, y_pred_spoof, zero_division=0))
    rec = float(recall_score(y_true_spoof, y_pred_spoof, zero_division=0))
    f1 = float(f1_score(y_true_spoof, y_pred_spoof, zero_division=0))

    # False positive rate / False rejection rate on bona fide trials flagged as spoof
    bonafide_mask = y_true_bf == 1
    spoof_mask = y_true_bf == 0
    frr = float(np.mean(y_pred_spoof[bonafide_mask])) if np.any(bonafide_mask) else 0.0
    # False acceptance rate: spoof trials accepted as bona fide (score > spoof_threshold)
    far = float(np.mean((1 - y_pred_spoof)[spoof_mask])) if np.any(spoof_mask) else 0.0

    return BinaryEvalMetrics(
        count=int(len(y_true_bf)),
        eer=eer,
        eer_threshold=eer_thresh,
        roc_auc=round(auc, 6),
        precision_spoof=round(prec, 6),
        recall_spoof=round(rec, 6),
        f1_spoof=round(f1, 6),
        false_positive_rate=round(frr, 6),
        false_acceptance_rate=round(far, 6),
        false_rejection_rate=round(frr, 6),
    )


def evaluate_stratified(
    records: List[Dict],
    group_by: str,
    spoof_threshold: float = 0.0,
) -> Dict[str, BinaryEvalMetrics]:
    """
    Report metrics separately by `language`, `codec`, `noise_level`, or `duration_bucket`.
    Each record dict must contain: `y_true_bonafide`, `score_bonafide`, and `group_by`.
    """
    buckets: Dict[str, List[Dict]] = {}
    for rec in records:
        key = str(rec.get(group_by, "unknown"))
        buckets.setdefault(key, []).append(rec)

    results: Dict[str, BinaryEvalMetrics] = {}
    for key, items in sorted(buckets.items()):
        labels = [it["y_true_bonafide"] for it in items]
        scores = [it["score_bonafide"] for it in items]
        if len(set(labels)) < 2:
            continue
        results[key] = compute_classification_metrics(labels, scores, spoof_threshold=spoof_threshold)
    return results


def benchmark_latency_and_memory(fn: Callable[[], object], runs: int = 5) -> Dict[str, float]:
    """Measure average execution latency (ms) and process RSS memory delta (MB)."""
    proc = psutil.Process(os.getpid())
    rss_before = proc.memory_info().rss / (1024 * 1024)
    latencies: List[float] = []
    for _ in range(max(1, runs)):
        t0 = time.perf_counter()
        fn()
        latencies.append((time.perf_counter() - t0) * 1000.0)
    rss_after = proc.memory_info().rss / (1024 * 1024)
    return {
        "runs": float(runs),
        "mean_latency_ms": round(float(np.mean(latencies)), 2),
        "p95_latency_ms": round(float(np.percentile(latencies, 95)), 2),
        "rss_mb_after": round(rss_after, 2),
        "rss_delta_mb": round(rss_after - rss_before, 2),
    }

