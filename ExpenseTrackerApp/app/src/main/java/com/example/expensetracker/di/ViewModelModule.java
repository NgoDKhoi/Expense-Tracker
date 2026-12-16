package com.example.expensetracker.di;

import androidx.lifecycle.ViewModel;
import androidx.lifecycle.ViewModelProvider;
import com.example.expensetracker.viewmodel.AddTransactionViewModel;
import com.example.expensetracker.viewmodel.AuthViewModel;
import com.example.expensetracker.viewmodel.GamificationViewModel;
import com.example.expensetracker.viewmodel.HomeViewModel;
import com.example.expensetracker.viewmodel.LoansViewModel;
import dagger.Binds;
import dagger.Module;
import dagger.multibindings.IntoMap;

@Module
public abstract class ViewModelModule {

    @Binds
    @IntoMap
    @ViewModelKey(HomeViewModel.class)
    abstract ViewModel bindHomeViewModel(HomeViewModel viewModel);

    @Binds
    @IntoMap
    @ViewModelKey(AddTransactionViewModel.class)
    abstract ViewModel bindAddTransactionViewModel(AddTransactionViewModel viewModel);

    @Binds
    @IntoMap
    @ViewModelKey(AuthViewModel.class)
    abstract ViewModel bindAuthViewModel(AuthViewModel viewModel);

    @Binds
    @IntoMap
    @ViewModelKey(GamificationViewModel.class)
    abstract ViewModel bindGamificationViewModel(GamificationViewModel viewModel);

    @Binds
    @IntoMap
    @ViewModelKey(LoansViewModel.class)
    abstract ViewModel bindLoansViewModel(LoansViewModel viewModel);

    @Binds
    abstract ViewModelProvider.Factory bindViewModelFactory(DaggerViewModelFactory factory);
}
