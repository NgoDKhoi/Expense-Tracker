package com.example.expensetracker.core.database.di;

import com.example.expensetracker.core.database.repository.CategoryRepositoryImpl;
import com.example.expensetracker.core.database.repository.LoanRepositoryImpl;
import com.example.expensetracker.core.database.repository.SyncLocalImpl;
import com.example.expensetracker.core.database.repository.TransactionRepositoryImpl;
import com.example.expensetracker.core.database.repository.WalletRepositoryImpl;
import com.example.expensetracker.core.domain.repository.ICategoryRepository;
import com.example.expensetracker.core.domain.repository.ILoanRepository;
import com.example.expensetracker.core.domain.repository.ISyncLocal;
import com.example.expensetracker.core.domain.repository.ITransactionRepository;
import com.example.expensetracker.core.domain.repository.IWalletRepository;
import dagger.Binds;
import dagger.Module;
import javax.inject.Singleton;

@Module
public abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract ITransactionRepository bindTransactionRepository(TransactionRepositoryImpl impl);

    @Binds
    @Singleton
    abstract IWalletRepository bindWalletRepository(WalletRepositoryImpl impl);

    @Binds
    @Singleton
    abstract ICategoryRepository bindCategoryRepository(CategoryRepositoryImpl impl);

    @Binds
    @Singleton
    abstract ISyncLocal bindSyncLocal(SyncLocalImpl impl);

    @Binds
    @Singleton
    abstract ILoanRepository bindLoanRepository(LoanRepositoryImpl impl);
}
