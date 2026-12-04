package com.ducami.auth.adapter.out.client;

import com.ducami.auth.application.port.out.AuthMailPort;
import com.ducami.common.core.exception.CommonStatusCode;
import com.ducami.common.core.exception.DomainException;
import lombok.RequiredArgsConstructor;
import org.springframework.mail.MailException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.web.util.UriComponentsBuilder;

@RequiredArgsConstructor
public class SmtpAuthMail implements AuthMailPort {
    private final JavaMailSender sender;
    private final String mailFrom;
    private final String resetPage;

    private void send(String email, String subject, String text) {
        var message = new SimpleMailMessage();
        message.setFrom(mailFrom);
        message.setTo(email);
        message.setSubject(subject);
        message.setText(text);
        try {
            sender.send(message);
        } catch (MailException e) {
            throw DomainException.of(
                    CommonStatusCode.SERVICE_UNAVAILABLE, "메일을 보낼 수 없습니다. 잠시 후 다시 시도해 주세요.");
        }
    }

    public void verification(String email, String code) {
        send(email, "두깨비 이메일 인증", "10분 안에 인증 코드를 입력해 주세요.\n" + code);
    }

    public void loginId(String email, String loginId) {
        send(email, "두깨비 아이디 찾기", "가입한 아이디는 " + loginId + "입니다.");
    }

    public void reset(String email, String token) {
        String link =
                UriComponentsBuilder.fromUriString(resetPage)
                        .queryParam("token", token)
                        .build()
                        .toUriString();
        send(email, "두깨비 비밀번호 재설정", "30분 안에 아래 링크에서 비밀번호를 재설정해 주세요.\n" + link);
    }
}
