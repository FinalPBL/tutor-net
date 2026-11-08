package com.tutornet.identity.adapter.in.web.auth;

import com.tutornet.identity.application.port.in.AccountOperations;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.web.bind.annotation.*;

@RestController
@ConditionalOnProperty(name = "identity.auth.enabled", havingValue = "true")
public class InternalAccessController {
    private final AccountOperations accounts;

    public InternalAccessController(AccountOperations accounts) {
        this.accounts = accounts;
    }

    @GetMapping("/internal/v1/users/{userId}/access-context")
    public AccountOperations.AccessContext access(@PathVariable UUID userId) {
        return accounts.accessContext(userId);
    }
}
