package com.example.expensetracker.core.domain.model;

/**
 * Immutable anomaly evaluation result produced by the autoencoder detector for one expense.
 */
public class AnomalyReport {
    private final TransactionModel transaction;
    private final int anomalyScore;
    private final double mse;
    private final double thresholdMse;
    private final boolean anomalous;
    private final AnomalyReason reason;
    private final boolean coldStartBaseline;
    private final long latencyMs;

    public AnomalyReport(TransactionModel transaction,
                         int anomalyScore,
                         double mse,
                         double thresholdMse,
                         boolean anomalous,
                         AnomalyReason reason,
                         boolean coldStartBaseline,
                         long latencyMs) {
        this.transaction = transaction;
        this.anomalyScore = Math.max(0, Math.min(100, anomalyScore));
        this.mse = mse;
        this.thresholdMse = thresholdMse;
        this.anomalous = anomalous;
        this.reason = reason != null ? reason : AnomalyReason.NORMAL;
        this.coldStartBaseline = coldStartBaseline;
        this.latencyMs = Math.max(0L, latencyMs);
    }

    public TransactionModel getTransaction() {
        return transaction;
    }

    public int getAnomalyScore() {
        return anomalyScore;
    }

    public double getMse() {
        return mse;
    }

    public double getThresholdMse() {
        return thresholdMse;
    }

    public boolean isAnomalous() {
        return anomalous;
    }

    public AnomalyReason getReason() {
        return reason;
    }

    public boolean isColdStartBaseline() {
        return coldStartBaseline;
    }

    public long getLatencyMs() {
        return latencyMs;
    }
}
