package com.ducami.auth.domain.exception;

import com.ducami.common.core.exception.StatusCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

@Getter
@RequiredArgsConstructor
public enum AuthStatusCode implements StatusCode {
    CREDENTIALS_INVALID(401, "아이디 또는 비밀번호가 올바르지 않습니다."),
    SESSION_INVALID(401, "로그인이 만료되었습니다. 다시 로그인해 주세요."),
    AUTH_CONFLICT(409, "이미 사용 중인 아이디, 닉네임 또는 이메일입니다."),
    EMAIL_IN_USE(409, "이미 사용 중인 이메일입니다."),
    VERIFICATION_INVALID(400, "이메일 인증이 유효하지 않습니다. 새 코드를 요청해 주세요."),
    RESET_INVALID(400, "재설정 링크가 유효하지 않습니다. 새 링크를 요청해 주세요."),
    PASSWORD_INCORRECT(400, "현재 비밀번호가 올바르지 않습니다.");

    private final int status;
    private final String message;

    public String getCode() {
        return name();
    }
}
