package com.example.expensetracker.core.ml.di;

import com.example.expensetracker.core.domain.repository.IAnomalyDetector;
import com.example.expensetracker.core.domain.repository.IIntentClassifier;
import com.example.expensetracker.core.ml.TFLiteAnomalyDetector;
import com.example.expensetracker.core.ml.TFLiteIntentClassifier;

import javax.inject.Singleton;

import dagger.Binds;
import dagger.Module;

/**
 * Dagger 2 bindings exposing TFLite ML implementations behind domain interfaces.
 */
@Module
public abstract class MlModule {

    @Binds
    @Singleton
    public abstract IIntentClassifier bindIntentClassifier(TFLiteIntentClassifier impl);

    @Binds
    @Singleton
    public abstract IAnomalyDetector bindAnomalyDetector(TFLiteAnomalyDetector impl);
}
