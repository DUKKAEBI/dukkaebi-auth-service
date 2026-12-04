package com.ducami.auth.adapter.in.rest;

import com.ducami.auth.adapter.in.rest.dto.request.ChangeEmailRequest;
import com.ducami.auth.adapter.in.rest.dto.request.ChangeNicknameRequest;
import com.ducami.auth.adapter.in.rest.dto.request.ChangePasswordRequest;
import com.ducami.auth.adapter.in.rest.dto.request.WithdrawRequest;
import com.ducami.auth.adapter.in.rest.dto.response.UserResponse;
import com.ducami.auth.application.port.in.UserUseCase;
import com.ducami.common.security.authentication.JwtPrincipal;
import com.ducami.common.web.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users/me")
@RequiredArgsConstructor
public class UserController {
    private final UserUseCase userUseCase;

    @GetMapping
    public ApiResponse<UserResponse> getUser(@AuthenticationPrincipal JwtPrincipal principal) {
        return ApiResponse.success(UserResponse.from(userUseCase.getUser(principal.userId())));
    }

    @PatchMapping("/nickname")
    public ApiResponse<Void> nickname(
            @AuthenticationPrincipal JwtPrincipal principal,
            @Valid @RequestBody ChangeNicknameRequest request) {
        userUseCase.changeNickname(principal.userId(), request.nickname());
        return ApiResponse.success();
    }

    @PatchMapping("/email")
    public ApiResponse<Void> email(
            @AuthenticationPrincipal JwtPrincipal principal,
            @Valid @RequestBody ChangeEmailRequest request) {
        userUseCase.changeEmail(principal.userId(), request.email(), request.verificationToken());
        return ApiResponse.success();
    }

    @PatchMapping("/password")
    public ApiResponse<Void> password(
            @AuthenticationPrincipal JwtPrincipal principal,
            @Valid @RequestBody ChangePasswordRequest request) {
        userUseCase.changePassword(
                principal.userId(),
                principal.sessionId(),
                request.currentPassword(),
                request.newPassword());
        return ApiResponse.success();
    }

    @DeleteMapping
    public ApiResponse<Void> withdraw(
            @AuthenticationPrincipal JwtPrincipal principal,
            @Valid @RequestBody WithdrawRequest request) {
        userUseCase.withdraw(principal.userId(), request.password());
        return ApiResponse.success();
    }
}
