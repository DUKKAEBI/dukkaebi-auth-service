package com.ducami.auth.adapter.in.rest;

import com.ducami.auth.adapter.in.rest.dto.request.CheckAvailabilityRequest;
import com.ducami.auth.adapter.in.rest.dto.request.EmailAddressRequest;
import com.ducami.auth.adapter.in.rest.dto.request.LoginRequest;
import com.ducami.auth.adapter.in.rest.dto.request.PasswordResetLinkRequest;
import com.ducami.auth.adapter.in.rest.dto.request.RefreshTokenRequest;
import com.ducami.auth.adapter.in.rest.dto.request.ResetPasswordRequest;
import com.ducami.auth.adapter.in.rest.dto.request.SignUpRequest;
import com.ducami.auth.adapter.in.rest.dto.request.VerifyEmailRequest;
import com.ducami.auth.adapter.in.rest.dto.response.AvailabilityResponse;
import com.ducami.auth.adapter.in.rest.dto.response.VerificationResponse;
import com.ducami.auth.application.port.in.AuthRecoveryUseCase;
import com.ducami.auth.application.port.in.AvailabilityQuery;
import com.ducami.auth.application.port.in.EmailVerificationUseCase;
import com.ducami.auth.application.port.in.LoginUseCase;
import com.ducami.auth.application.port.in.SessionUseCase;
import com.ducami.auth.application.port.in.SignUpUseCase;
import com.ducami.auth.application.port.in.result.TokenResult;
import com.ducami.common.security.authentication.JwtPrincipal;
import com.ducami.common.web.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/auth")
public class AuthController {

    private final SignUpUseCase signUpUseCase;
    private final LoginUseCase loginUseCase;
    private final SessionUseCase sessionUseCase;
    private final EmailVerificationUseCase emailVerificationUseCase;
    private final AvailabilityQuery availabilityQuery;
    private final AuthRecoveryUseCase recoveryUseCase;

    @PostMapping("/availability")
    public ApiResponse<AvailabilityResponse> available(
            @Valid @RequestBody CheckAvailabilityRequest request) {
        return ApiResponse.success(
                new AvailabilityResponse(
                        availabilityQuery.available(request.field(), request.value())));
    }

    @PostMapping("/email-codes")
    public ApiResponse<Void> code(@Valid @RequestBody EmailAddressRequest request) {
        emailVerificationUseCase.sendCode(request.email());
        return ApiResponse.success();
    }

    @PostMapping("/email-codes/verify")
    public ApiResponse<VerificationResponse> verify(
            @Valid @RequestBody VerifyEmailRequest request) {
        return ApiResponse.success(
                new VerificationResponse(
                        emailVerificationUseCase.verifyCode(request.email(), request.code())));
    }

    @PostMapping("/sign-up")
    public ApiResponse<Void> signUp(@Valid @RequestBody SignUpRequest request) {
        signUpUseCase.signUp(request.toCommand());
        return ApiResponse.created();
    }

    @PostMapping("/sign-in")
    public ApiResponse<TokenResult> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success(loginUseCase.login(request.toCommand()));
    }

    @PostMapping("/refresh")
    public ApiResponse<TokenResult> refresh(@Valid @RequestBody RefreshTokenRequest request) {
        return ApiResponse.success(sessionUseCase.refresh(request.token()));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@AuthenticationPrincipal JwtPrincipal principal) {
        sessionUseCase.logout(principal.userId(), principal.sessionId());
        return ApiResponse.success();
    }

    @PostMapping("/login-id-recovery")
    public ApiResponse<Void> recover(@Valid @RequestBody EmailAddressRequest request) {
        recoveryUseCase.findLoginId(request.email());
        return ApiResponse.success();
    }

    @PostMapping("/password-reset-requests")
    public ApiResponse<Void> requestReset(@Valid @RequestBody PasswordResetLinkRequest request) {
        recoveryUseCase.requestReset(request.loginId(), request.email());
        return ApiResponse.success();
    }

    @PostMapping("/password-resets")
    public ApiResponse<Void> reset(@Valid @RequestBody ResetPasswordRequest request) {
        recoveryUseCase.reset(request.token(), request.newPassword());
        return ApiResponse.success();
    }
}
