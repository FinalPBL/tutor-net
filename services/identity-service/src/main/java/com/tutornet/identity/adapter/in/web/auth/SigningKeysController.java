package com.tutornet.identity.adapter.in.web.auth;

import com.tutornet.identity.application.port.in.PublicSigningKeys;
import java.util.Map;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnProperty(name = "identity.auth.enabled", havingValue = "true")
public class SigningKeysController {
    private final PublicSigningKeys keys;

    public SigningKeysController(PublicSigningKeys keys) {
        this.keys = keys;
    }

    @GetMapping("/.well-known/jwks.json")
    public Map<String, Object> keys() {
        return keys.keys();
    }
}
