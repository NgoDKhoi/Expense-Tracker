package com.example.expensetracker.ui;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.util.Log;
import android.text.InputType;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.ImageButton;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.camera.core.CameraSelector;
import androidx.camera.core.ImageCapture;
import androidx.camera.core.ImageCaptureException;
import androidx.camera.core.Preview;
import androidx.camera.lifecycle.ProcessCameraProvider;
import androidx.camera.view.PreviewView;
import androidx.core.content.ContextCompat;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.ViewModelProvider;

import com.example.expensetracker.ExpenseTrackerApplication;
import com.example.expensetracker.R;
import com.example.expensetracker.core.domain.model.CategoryModel;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.model.WalletModel;
import com.example.expensetracker.util.CurrencyFormatter;
import com.example.expensetracker.viewmodel.AddTransactionViewModel;
import com.example.expensetracker.viewmodel.AuthViewModel;
import com.google.common.util.concurrent.ListenableFuture;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.text.NumberFormat;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import javax.inject.Inject;

public class AddTransactionFragment extends Fragment {

    private ImageCapture imageCapture;
    private ExecutorService cameraExecutor;
    
    @Inject
    ViewModelProvider.Factory viewModelFactory;
    private AddTransactionViewModel viewModel;
    private AuthViewModel authViewModel;
    private TextView tvAvatarInitial;
    
    @Inject
    com.example.expensetracker.core.domain.usecase.InsertWalletUseCase insertWalletUseCase;
    
    private PreviewView cameraPreview;

    private View llTopHeader, llCaptureActions;
    private TextView tvWalletBalanceHeader;
    
    private long selectedWalletId = -1;
    private List<WalletModel> cachedWallets;
    private List<CategoryModel> cachedExpenseCategories = new ArrayList<>();
    private List<CategoryModel> cachedIncomeCategories = new ArrayList<>();
    private View btnCapture;
    
    private ImageButton btnFlash, btnFlipCamera;
    private int lensFacing = CameraSelector.LENS_FACING_BACK;
    private int flashMode = ImageCapture.FLASH_MODE_OFF;
    private SharedPreferences currencyPrefs;
    private SharedPreferences.OnSharedPreferenceChangeListener currencyPrefsListener;

    private final ActivityResultLauncher<String> requestPermissionLauncher = registerForActivityResult(
            new ActivityResultContracts.RequestPermission(),
            isGranted -> {
                if (isGranted) {
                    startCamera();
                } else {
                    Toast.makeText(requireContext(), "Camera permission is required", Toast.LENGTH_SHORT).show();
                }
            });

    private final ActivityResultLauncher<PickVisualMediaRequest> pickMediaLauncher = registerForActivityResult(
            new ActivityResultContracts.PickVisualMedia(),
            uri -> {
                if (uri != null) {
                    importGalleryImageAndOpenForm(uri);
                }
            });

    private final ActivityResultLauncher<Intent> voiceInputLauncher = registerForActivityResult(
            new ActivityResultContracts.StartActivityForResult(),
            result -> {
                if (result.getResultCode() == Activity.RESULT_OK && result.getData() != null) {
                    ArrayList<String> matches = result.getData().getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (matches != null && !matches.isEmpty() && matches.get(0) != null && !matches.get(0).trim().isEmpty()) {
                        handleSpokenExpenseText(matches.get(0));
                    }
                }
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        return inflater.inflate(R.layout.fragment_add_transaction, container, false);
    }

    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        
        ((ExpenseTrackerApplication) requireActivity().getApplication()).getAppComponent().inject(this);
        viewModel = new ViewModelProvider(this, viewModelFactory).get(AddTransactionViewModel.class);
        
        cameraPreview = view.findViewById(R.id.camera_preview);
        btnCapture = view.findViewById(R.id.btn_capture);
        
        llTopHeader = view.findViewById(R.id.ll_top_header);
        llCaptureActions = view.findViewById(R.id.ll_capture_actions);
        ImageButton btnSettings = view.findViewById(R.id.btn_settings);
        btnFlash = view.findViewById(R.id.btn_flash);
        btnFlipCamera = view.findViewById(R.id.btn_flip_camera);
        tvWalletBalanceHeader = view.findViewById(R.id.tv_wallet_balance_header);

        ViewCompat.setOnApplyWindowInsetsListener(view, (v, windowInsets) -> {
            androidx.core.graphics.Insets insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars());
            llCaptureActions.setPadding(
                    llCaptureActions.getPaddingLeft(),
                    llCaptureActions.getPaddingTop(),
                    llCaptureActions.getPaddingRight(),
                    insets.bottom + 32
            );
            return WindowInsetsCompat.CONSUMED;
        });

        // Check camera permissions (startCamera will be invoked in onResume)
        if (ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissionLauncher.launch(android.Manifest.permission.CAMERA);
        }

        ImageButton btnVoiceInput = view.findViewById(R.id.btn_voice_input);
        if (btnVoiceInput != null) {
            btnVoiceInput.setOnClickListener(v -> launchVoiceInput());
        }

        ImageButton btnGallery = view.findViewById(R.id.btn_gallery);
        if (btnGallery != null) {
            btnGallery.setOnClickListener(v -> pickMediaLauncher.launch(
                    new PickVisualMediaRequest.Builder()
                            .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE)
                            .build()
            ));
        }

        viewModel.getCategories("EXPENSE").observe(getViewLifecycleOwner(), categories -> {
            cachedExpenseCategories = categories != null ? categories : new ArrayList<>();
        });
        viewModel.getCategories("INCOME").observe(getViewLifecycleOwner(), categories -> {
            cachedIncomeCategories = categories != null ? categories : new ArrayList<>();
        });

        btnFlipCamera.setOnClickListener(v -> {
            lensFacing = (lensFacing == CameraSelector.LENS_FACING_BACK) 
                    ? CameraSelector.LENS_FACING_FRONT 
                    : CameraSelector.LENS_FACING_BACK;
            startCamera();
        });

        btnFlash.setOnClickListener(v -> {
            flashMode = (flashMode == ImageCapture.FLASH_MODE_OFF) 
                    ? ImageCapture.FLASH_MODE_ON 
                    : ImageCapture.FLASH_MODE_OFF;
            btnFlash.setAlpha(flashMode == ImageCapture.FLASH_MODE_ON ? 1.0f : 0.5f);
            if (imageCapture != null) {
                imageCapture.setFlashMode(flashMode);
            }
        });
        btnFlash.setAlpha(0.5f);

        viewModel.getWallets().observe(getViewLifecycleOwner(), wallets -> {
            if (wallets == null || wallets.isEmpty()) {
                tvWalletBalanceHeader.setText("+ Add Wallet");
                cachedWallets = null;
                selectedWalletId = -1;
            } else {
                cachedWallets = wallets;
                WalletModel selectedWallet = wallets.get(0);
                if (selectedWalletId != -1) {
                    for (WalletModel w : wallets) {
                        if (w.getId() == selectedWalletId) {
                            selectedWallet = w;
                            break;
                        }
                    }
                }
                selectedWalletId = selectedWallet.getId();
                updateWalletHeader(selectedWallet);
            }
        });

        tvWalletBalanceHeader.setOnClickListener(v -> {
            if (cachedWallets == null || cachedWallets.isEmpty()) {
                showAddWalletDialog();
            } else {
                PopupMenu popupMenu = new PopupMenu(requireContext(), tvWalletBalanceHeader);
                for (int i = 0; i < cachedWallets.size(); i++) {
                    WalletModel wallet = cachedWallets.get(i);
                    String menuItemTitle = wallet.getName() + ": " + formatFullCurrency(wallet.getBalance());
                    popupMenu.getMenu().add(0, i, i, menuItemTitle);
                }
                popupMenu.setOnMenuItemClickListener(item -> {
                    WalletModel selected = cachedWallets.get(item.getItemId());
                    selectedWalletId = selected.getId();
                    updateWalletHeader(selected);
                    return true;
                });
                popupMenu.show();
            }
        });

        cameraExecutor = Executors.newSingleThreadExecutor();
        
        btnCapture.setOnClickListener(v -> takePhoto());
        
        authViewModel = new ViewModelProvider(this, viewModelFactory).get(AuthViewModel.class);
        tvAvatarInitial = view.findViewById(R.id.tv_avatar_initial);
        updateAvatar(btnSettings);
        // Auth/Account screens open on top of this one, so onResume doesn't run when they close.
        requireActivity().getSupportFragmentManager().setFragmentResultListener(
                AuthFragment.RESULT_AUTH_CHANGED, getViewLifecycleOwner(),
                (key, result) -> updateAvatar(btnSettings));

        // Settings sheet over the camera, like Locket (guests get a sign-in card inside it).
        btnSettings.setOnClickListener(v -> {
            androidx.fragment.app.FragmentManager fm = requireActivity().getSupportFragmentManager();
            if (fm.findFragmentByTag(AccountFragment.TAG) == null) {
                new AccountFragment().show(fm, AccountFragment.TAG);
            }
        });

        currencyPrefs = requireContext().getSharedPreferences(CurrencyFormatter.PREFS_NAME, Context.MODE_PRIVATE);
        currencyPrefsListener = (prefs, key) -> {
            if (CurrencyFormatter.KEY_CURRENCY_SYMBOL.equals(key) && isAdded() && cachedWallets != null && !cachedWallets.isEmpty()) {
                for (WalletModel w : cachedWallets) {
                    if (w.getId() == selectedWalletId) {
                        updateWalletHeader(w);
                        break;
                    }
                }
            }
        };
        currencyPrefs.registerOnSharedPreferenceChangeListener(currencyPrefsListener);
    }

    /** Shows the signed-in user's initial on the avatar, or the person icon for guests. */
    private void updateAvatar(ImageButton btnAvatar) {
        UserModel user = authViewModel.getCurrentUser();
        if (user == null) {
            btnAvatar.setImageResource(R.drawable.ic_person);
            tvAvatarInitial.setVisibility(View.GONE);
        } else {
            btnAvatar.setImageDrawable(null);
            tvAvatarInitial.setText(AccountFragment.initialOf(user));
            tvAvatarInitial.setVisibility(View.VISIBLE);
        }
    }

    private void showAddWalletDialog() {
        AlertDialog.Builder builder = new AlertDialog.Builder(requireContext());
        builder.setTitle("Add Wallet");

        LinearLayout layout = new LinearLayout(requireContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setPadding(50, 40, 50, 10);

        final EditText nameInput = new EditText(requireContext());
        nameInput.setHint("Wallet Name");
        layout.addView(nameInput);

        final EditText balanceInput = new EditText(requireContext());
        balanceInput.setHint("Initial Balance (" + CurrencyFormatter.getSymbol(requireContext()) + ")");
        balanceInput.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL);
        layout.addView(balanceInput);

        builder.setView(layout);

        builder.setPositiveButton("Add", (dialog, which) -> {
            String name = nameInput.getText().toString().trim();
            String balanceStr = balanceInput.getText().toString().trim();

            if (name.isEmpty() || balanceStr.isEmpty()) {
                Toast.makeText(requireContext(), "Please fill all fields", Toast.LENGTH_SHORT).show();
                return;
            }

            try {
                double balance = CurrencyFormatter.toVnd(requireContext(), Double.parseDouble(balanceStr));
                WalletModel wallet = new WalletModel();
                wallet.setName(name);
                wallet.setInitialBalance(balance);
                insertWalletUseCase.execute(wallet);
            } catch (NumberFormatException e) {
                Toast.makeText(requireContext(), "Invalid balance", Toast.LENGTH_SHORT).show();
            }
        });
        builder.setNegativeButton("Cancel", (dialog, which) -> dialog.cancel());

        builder.show();
    }

    private void updateWalletHeader(WalletModel wallet) {
        if (tvWalletBalanceHeader != null) {
            String formatAmount = formatFullCurrency(wallet.getBalance());
            tvWalletBalanceHeader.setText(wallet.getName() + ": " + formatAmount);
        }
    }

    private String formatFullCurrency(double amount) {
        return CurrencyFormatter.formatFull(requireContext(), amount);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
            startCamera();
        }
    }

    private void startCamera() {
        if (ContextCompat.checkSelfPermission(requireContext(), android.Manifest.permission.CAMERA) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            return;
        }

        ListenableFuture<ProcessCameraProvider> cameraProviderFuture = ProcessCameraProvider.getInstance(requireContext());
        
        cameraProviderFuture.addListener(() -> {
            try {
                ProcessCameraProvider cameraProvider = cameraProviderFuture.get();
                
                Preview preview = new Preview.Builder().build();
                preview.setSurfaceProvider(cameraPreview.getSurfaceProvider());
                
                imageCapture = new ImageCapture.Builder()
                        .setFlashMode(flashMode)
                        .build();
                
                CameraSelector cameraSelector = new CameraSelector.Builder()
                        .requireLensFacing(lensFacing)
                        .build();
                
                cameraProvider.unbindAll();
                cameraProvider.bindToLifecycle(getViewLifecycleOwner(), cameraSelector, preview, imageCapture);
                
            } catch (ExecutionException | InterruptedException e) {
                e.printStackTrace();
            } catch (RuntimeException e) {
                // A camera the CameraX version can't handle (e.g. a new Android release) must not kill the app.
                Log.e("AddTransactionFragment", "Could not start camera", e);
                if (isAdded()) {
                    Toast.makeText(requireContext(), R.string.error_camera_unavailable, Toast.LENGTH_LONG).show();
                }
            }
        }, ContextCompat.getMainExecutor(requireContext()));
    }

    private void takePhoto() {
        if (imageCapture == null) return;

        // Shutter flash feedback animation
        View flashOverlay = getView() != null ? getView().findViewById(R.id.view_flash_overlay) : null;
        if (flashOverlay != null) {
            flashOverlay.setVisibility(View.VISIBLE);
            flashOverlay.setAlpha(0.75f);
            flashOverlay.animate()
                    .alpha(0.0f)
                    .setDuration(120)
                    .withEndAction(() -> flashOverlay.setVisibility(View.GONE))
                    .start();
        }
        
        File outputDirectory = new File(requireContext().getFilesDir(), "expense_images");
        if (!outputDirectory.exists()) {
            outputDirectory.mkdirs();
        }
        
        String format = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        File photoFile = new File(outputDirectory, format + ".jpg");
        
        ImageCapture.Metadata metadata = new ImageCapture.Metadata();
        metadata.setReversedHorizontal(lensFacing == CameraSelector.LENS_FACING_FRONT);
        
        ImageCapture.OutputFileOptions outputOptions = new ImageCapture.OutputFileOptions.Builder(photoFile)
                .setMetadata(metadata)
                .build();
        
        imageCapture.takePicture(outputOptions, ContextCompat.getMainExecutor(requireContext()), new ImageCapture.OnImageSavedCallback() {
            @Override
            public void onImageSaved(@NonNull ImageCapture.OutputFileResults outputFileResults) {
                requireActivity().runOnUiThread(() -> {
                    if (isAdded()) {
                        String savedImageUri = Uri.fromFile(photoFile).toString();
                        openTransactionForm(TransactionFormFragment.newInstance(savedImageUri, selectedWalletId));
                    }
                });
            }

            @Override
            public void onError(@NonNull ImageCaptureException exception) {
                requireActivity().runOnUiThread(() -> {
                    Toast.makeText(requireContext(), "Failed to capture image", Toast.LENGTH_SHORT).show();
                });
            }
        });
    }

    private void launchVoiceInput() {
        try {
            voiceInputLauncher.launch(VoiceInputHelper.createSpeechIntent(requireContext()));
        } catch (ActivityNotFoundException e) {
            VoiceInputHelper.showTextFallbackDialog(requireContext(), this::handleSpokenExpenseText);
        }
    }

    private void handleSpokenExpenseText(String text) {
        List<CategoryModel> combinedCategories = new ArrayList<>(cachedExpenseCategories);
        combinedCategories.addAll(cachedIncomeCategories);
        AddTransactionViewModel.ParsedVoiceExpense parsed =
                AddTransactionViewModel.parseVoiceInput(text, combinedCategories);
        openTransactionForm(
                TransactionFormFragment.newVoiceInstance(
                        selectedWalletId,
                        parsed.amount,
                        parsed.type,
                        parsed.category,
                        parsed.note,
                        parsed.dayOffset
                )
        );
    }

    private void importGalleryImageAndOpenForm(@NonNull Uri sourceUri) {
        if (!isAdded()) return;
        final android.content.Context appContext = requireContext().getApplicationContext();
        cameraExecutor.execute(() -> {
            File outputDirectory = new File(appContext.getFilesDir(), "expense_images");
            if (!outputDirectory.exists()) {
                outputDirectory.mkdirs();
            }
            String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss_SSS", Locale.getDefault()).format(new Date());
            File destFile = new File(outputDirectory, "IMG_" + timestamp + ".jpg");

            try (InputStream in = appContext.getContentResolver().openInputStream(sourceUri);
                 OutputStream out = new FileOutputStream(destFile)) {
                if (in == null) {
                    throw new IOException("Null input stream for URI: " + sourceUri);
                }
                byte[] buffer = new byte[8192];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
                out.flush();
                String savedUri = Uri.fromFile(destFile).toString();
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> {
                        if (isAdded()) {
                            openTransactionForm(TransactionFormFragment.newInstance(savedUri, selectedWalletId));
                        }
                    });
                }
            } catch (Exception e) {
                Log.e("AddTransactionFragment", "Failed to copy gallery image", e);
                if (getActivity() != null) {
                    getActivity().runOnUiThread(() -> {
                        if (isAdded()) {
                            Toast.makeText(requireContext(), R.string.error_gallery_copy_failed, Toast.LENGTH_SHORT).show();
                        }
                    });
                }
            }
        });
    }

    private void openTransactionForm(@NonNull Fragment formFragment) {
        requireActivity().getSupportFragmentManager().beginTransaction()
                .setCustomAnimations(android.R.anim.fade_in, android.R.anim.fade_out, android.R.anim.fade_in, android.R.anim.fade_out)
                .add(android.R.id.content, formFragment)
                .addToBackStack(null)
                .commit();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (currencyPrefs != null && currencyPrefsListener != null) {
            currencyPrefs.unregisterOnSharedPreferenceChangeListener(currencyPrefsListener);
        }
        cameraExecutor.shutdown();
    }
}
