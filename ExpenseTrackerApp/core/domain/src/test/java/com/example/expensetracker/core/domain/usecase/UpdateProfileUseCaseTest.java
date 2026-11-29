package com.example.expensetracker.core.domain.usecase;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.expensetracker.core.domain.Result;
import com.example.expensetracker.core.domain.model.UserModel;
import com.example.expensetracker.core.domain.repository.IAuthRepository;

import org.junit.Before;
import org.junit.Test;

public class UpdateProfileUseCaseTest {
    private IAuthRepository repo;
    private UpdateProfileUseCase useCase;

    @Before
    public void setup() {
        repo = mock(IAuthRepository.class);
        useCase = new UpdateProfileUseCase(repo);
    }

    @Test
    public void displayName_isTrimmedAndSent() {
        UserModel user = new UserModel("u1", "a@b.c", "Hoàng", "hoang");
        when(repo.updateDisplayName("Hoàng")).thenReturn(Result.success(user));

        Result<UserModel> result = useCase.changeDisplayName("  Hoàng ");

        assertTrue(result.isSuccess());
        verify(repo).updateDisplayName("Hoàng");
    }

    @Test
    public void displayName_blankOrTooLong_isRejectedLocally() {
        assertTrue(useCase.changeDisplayName("   ").isError());
        assertTrue(useCase.changeDisplayName(null).isError());
        assertTrue(useCase.changeDisplayName("x".repeat(UpdateProfileUseCase.MAX_NAME_LENGTH + 1)).isError());
        verify(repo, never()).updateDisplayName(anyString());
    }

    @Test
    public void password_mustBeLongEnoughAndMatch() {
        assertEquals("Mật khẩu phải có ít nhất 6 ký tự", useCase.changePassword("123", "123").getMessage());
        assertEquals("Mật khẩu nhập lại không khớp", useCase.changePassword("123456", "1234567").getMessage());
        verify(repo, never()).updatePassword(anyString());

        when(repo.updatePassword("123456")).thenReturn(Result.success(null));
        assertTrue(useCase.changePassword("123456", "123456").isSuccess());
    }
}
