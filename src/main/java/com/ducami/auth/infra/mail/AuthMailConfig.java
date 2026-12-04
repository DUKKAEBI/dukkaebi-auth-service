package com.ducami.auth.infra.mail;

import com.ducami.auth.adapter.out.client.SmtpAuthMail;
import com.ducami.auth.application.port.out.AuthMailPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.mail.javamail.JavaMailSender;

@Configuration(proxyBeanMethods = false)
public class AuthMailConfig {

    @Bean
    public AuthMailPort authMail(JavaMailSender sender, AuthMailProperties properties) {
        return new SmtpAuthMail(sender, properties.mailFrom(), properties.resetPage());
    }
}
