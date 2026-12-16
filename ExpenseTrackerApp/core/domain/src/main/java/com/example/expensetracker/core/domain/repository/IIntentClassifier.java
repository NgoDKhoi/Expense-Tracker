package com.example.expensetracker.core.domain.repository;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.IntentPrediction;

/**
 * Contract for classifying Vietnamese user financial queries into {@link IntentPrediction}.
 */
public interface IIntentClassifier {
    boolean isReady();

    float getConfidenceThreshold();

    Result<IntentPrediction> classify(String rawQuery);
}
