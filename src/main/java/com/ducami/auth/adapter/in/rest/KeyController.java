package com.ducami.auth.adapter.in.rest;

import com.nimbusds.jose.jwk.JWKSet;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class KeyController {
    private final Map<String, Object> publicKeys;

    public KeyController(JWKSet keys) {
        this.publicKeys = keys.toJSONObject();
    }

    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> keys() {
        return publicKeys;
    }

    // The JWT security chain also checks whether the login session is still active.
    @GetMapping("/internal/session")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void session() {}
}
