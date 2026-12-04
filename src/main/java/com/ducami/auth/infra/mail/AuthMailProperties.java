package com.ducami.auth.infra.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("auth")
public record AuthMailProperties(String mailFrom, String resetPage) {}
