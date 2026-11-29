package com.example.expensetracker.core.domain.usecase;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.repository.IAuthRepository;

import javax.inject.Inject;

/** Settings-page account edits for the signed-in user. Network calls block; run them off the main thread. */
public class UpdateProfileUseCase {
    static final int MAX_NAME_LENGTH = 50;

    private final IAuthRepository repository;

    @Inject
    public UpdateProfileUseCase(IAuthRepository repository) {
        this.repository = repository;
    }

    public Result<UserModel> changeDisplayName(String displayName) {
        String name = displayName == null ? "" : displayName.trim();
        if (name.isEmpty()) return Result.error("Vui lòng nhập tên hiển thị", null);
        if (name.length() > MAX_NAME_LENGTH) {
            return Result.error("Tên hiển thị tối đa " + MAX_NAME_LENGTH + " ký tự", null);
        }
        return repository.updateDisplayName(name);
    }

    public Result<Void> changePassword(String newPassword, String confirmPassword) {
        String error = AuthInput.checkPassword(newPassword);
        if (error != null) return Result.error(error, null);
        if (!newPassword.equals(confirmPassword)) return Result.error("Mật khẩu nhập lại không khớp", null);
        return repository.updatePassword(newPassword);
    }
}
