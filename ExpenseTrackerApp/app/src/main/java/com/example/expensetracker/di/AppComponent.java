package com.example.expensetracker.di;

import com.example.expensetracker.ExpenseTrackerApplication;
import com.example.expensetracker.MainActivity;
import com.example.expensetracker.core.database.di.DatabaseModule;
import com.example.expensetracker.core.domain.usecase.SyncDataUseCase;
import com.example.expensetracker.core.database.di.RepositoryModule;
import com.example.expensetracker.core.ml.di.MlModule;
import com.example.expensetracker.core.network.di.NetworkModule;
import com.example.expensetracker.sync.WorkManagerSyncScheduler;
import com.example.expensetracker.ui.AccountFragment;
import com.example.expensetracker.ui.AuthFragment;
import com.example.expensetracker.ui.AddTransactionFragment;
import com.example.expensetracker.ui.AiAssistantFragment;
import com.example.expensetracker.ui.WalletsFragment;
import com.example.expensetracker.ui.CameraHostFragment;
import com.example.expensetracker.ui.DashboardFragment;
import com.example.expensetracker.ui.DashboardOverviewFragment;
import com.example.expensetracker.ui.HistoryFragment;
import com.example.expensetracker.ui.LeaderboardFragment;
import com.example.expensetracker.ui.LoansFragment;
import com.example.expensetracker.ui.PhotosFragment;
import com.example.expensetracker.ui.ReceiptDetailFragment;
import dagger.Component;
import javax.inject.Singleton;

@Singleton
@Component(modules = {
        AppModule.class,
        DatabaseModule.class,
        RepositoryModule.class,
        NetworkModule.class,
        MlModule.class,
        ViewModelModule.class
})
public interface AppComponent {
    void inject(ExpenseTrackerApplication application);
    void inject(MainActivity activity);

    // Background sync (used outside of injected classes: the worker and Application)
    SyncDataUseCase syncDataUseCase();
    WorkManagerSyncScheduler syncScheduler();

    // Exchange rates for the display currency (CurrencyFormatter)
    com.example.expensetracker.core.domain.repository.IExchangeRateRepository exchangeRates();
    java.util.concurrent.ExecutorService executor();

    // Home-screen widget (ReceiptWidgetProvider) and the Application observer that refreshes it
    com.example.expensetracker.core.domain.repository.ITransactionRepository transactionRepository();
    
    // Fragments
    void inject(AddTransactionFragment fragment);
    void inject(AiAssistantFragment fragment);
    void inject(WalletsFragment fragment);
    void inject(CameraHostFragment fragment);
    void inject(DashboardFragment fragment);
    void inject(DashboardOverviewFragment fragment);
    void inject(HistoryFragment fragment);
    void inject(LeaderboardFragment fragment);
    void inject(LoansFragment fragment);
    void inject(PhotosFragment fragment);
    void inject(ReceiptDetailFragment fragment);
    void inject(AuthFragment fragment);
    void inject(AccountFragment fragment);
    void inject(com.example.expensetracker.ui.TransactionFormFragment fragment);
}
