package com.tutornet.subscription.adapter.in.web;

import com.tutornet.subscription.application.usecase.QuotaConsumptionService;
import com.tutornet.subscription.application.usecase.SubscriptionLifecycleService;
import com.tutornet.subscription.domain.Plan;
import com.tutornet.subscription.domain.Subscription;
import com.tutornet.subscription.platform.security.CurrentActor;
import com.tutornet.subscription.platform.security.CurrentActorProvider;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/subscriptions/me")
public class SubscriptionController {
    private final SubscriptionLifecycleService lifecycle;
    private final QuotaConsumptionService quota;
    private final CurrentActorProvider actors;
    private final Clock clock;

    public SubscriptionController(
            SubscriptionLifecycleService lifecycle,
            QuotaConsumptionService quota,
            CurrentActorProvider actors,
            Clock clock) {
        this.lifecycle = lifecycle;
        this.quota = quota;
        this.actors = actors;
        this.clock = clock;
    }

    @GetMapping
    public SubscriptionResponse getCurrent() {
        return SubscriptionResponse.from(lifecycle.current(requireUserId()));
    }

    @PutMapping("/plan")
    public SubscriptionResponse changePlan(@RequestBody PlanChangeRequest request) {
        return SubscriptionResponse.from(lifecycle.changePlan(requireUserId(), request.plan(), clock.instant()));
    }

    @PostMapping("/quota-consumptions")
    public ResponseEntity<Void> consume(
            @RequestHeader("Idempotency-Key") UUID requestId, @RequestBody QuotaConsumptionRequest request) {
        boolean accepted = quota.consume(requireUserId(), requestId, clock.instant());
        return ResponseEntity.status(accepted ? HttpStatus.CREATED : HttpStatus.CONFLICT)
                .build();
    }

    @PostMapping("/quota-consumptions/{requestId}/compensation")
    public ResponseEntity<Void> compensate(@PathVariable UUID requestId) {
        quota.compensate(requireUserId(), requestId, clock.instant());
        return ResponseEntity.noContent().build();
    }

    private UUID requireUserId() {
        CurrentActor actor = actors.current();
        if (!actor.authenticated()) throw new IllegalStateException("Authentication is required");
        try {
            return UUID.fromString(actor.id());
        } catch (IllegalArgumentException e) {
            throw new IllegalStateException("Authenticated actor id is not a UUID", e);
        }
    }

    public record PlanChangeRequest(Plan plan) {}

    public record QuotaConsumptionRequest(String capability, String resourceType, UUID resourceId) {}

    public record SubscriptionResponse(
            UUID id,
            UUID userId,
            Plan plan,
            String status,
            int quotaLimit,
            int quotaConsumed,
            Instant startedAt,
            Instant expiresAt) {
        static SubscriptionResponse from(Subscription s) {
            return new SubscriptionResponse(
                    s.id(), s.userId(), s.plan(), s.status().name(), s.quotaLimit(), s.consumed(), s.startedAt(), null);
        }
    }
}
