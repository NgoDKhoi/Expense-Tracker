package com.example.expensetracker;

import android.app.Application;
import android.content.SharedPreferences;
import android.util.Log;

import com.example.expensetracker.di.AppComponent;
import com.example.expensetracker.di.AppModule;
import com.example.expensetracker.di.DaggerAppComponent;
import com.example.expensetracker.sync.NetworkChangeReceiver;
import com.example.expensetracker.sync.WorkManagerSyncScheduler;
import com.example.expensetracker.util.CurrencyFormatter;
import com.example.expensetracker.viewmodel.GamificationViewModel;
import com.example.expensetracker.widget.ReceiptWidgetProvider;

public class ExpenseTrackerApplication extends Application {

    private AppComponent appComponent;

    @Override
    public void onCreate() {
        super.onCreate();
        appComponent = DaggerAppComponent.builder()
                .appModule(new AppModule(this))
                .build();
        appComponent.inject(this);

        WorkManagerSyncScheduler scheduler = appComponent.syncScheduler();
        scheduler.schedulePeriodic();
        NetworkChangeReceiver.register(this, scheduler);

        CurrencyFormatter.refreshRatesIfStale(this, appComponent.exchangeRates(), appComponent.executor(), false);

        keepWidgetFresh();
    }

    // Held in a field: SharedPreferences only keeps a weak reference to its listeners.
    private SharedPreferences.OnSharedPreferenceChangeListener widgetPrefsListener;

    /**
     * Redraws the home-screen widget whenever transactions change (add / edit / delete, sync pulls, sign-out wipe)
     * and when the currency, its rate or the daily limit changes.
     */
    private void keepWidgetFresh() {
        // Room re-runs this tiny query on any change to the transactions table.
        appComponent.transactionRepository().getRecentExpenses(1)
                .observeForever(latest -> ReceiptWidgetProvider.requestUpdate(this));
        widgetPrefsListener = (prefs, key) -> {
            if (key == null || key.startsWith("rate_") || CurrencyFormatter.KEY_CURRENCY_SYMBOL.equals(key)
                    || GamificationViewModel.KEY_DAILY_BUDGET_LIMIT.equals(key)) {
                ReceiptWidgetProvider.requestUpdate(this);
            }
        };
        getSharedPreferences(CurrencyFormatter.PREFS_NAME, MODE_PRIVATE)
                .registerOnSharedPreferenceChangeListener(widgetPrefsListener);
    }

    public AppComponent getAppComponent() {
        return appComponent;
    }
}
