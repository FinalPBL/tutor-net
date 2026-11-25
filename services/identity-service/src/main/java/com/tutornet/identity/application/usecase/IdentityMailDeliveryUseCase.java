package com.tutornet.identity.application.usecase;

import com.tutornet.identity.application.port.in.IdentityMailDelivery;
import com.tutornet.identity.application.port.out.IdentityMailQueue;
import com.tutornet.identity.application.port.out.IdentityMailTransport;
import java.time.Clock;

/** No surrounding transaction: claim/ack are short transactions; SMTP has no database locks. */
public final class IdentityMailDeliveryUseCase implements IdentityMailDelivery {
    private final IdentityMailQueue queue;
    private final IdentityMailTransport transport;
    private final Clock clock;

    public IdentityMailDeliveryUseCase(IdentityMailQueue queue, IdentityMailTransport transport, Clock clock) {
        this.queue = queue;
        this.transport = transport;
        this.clock = clock;
    }

    public void deliverBatch() {
        queue.purgeExpired(clock.instant());
        for (int i = 0; i < 50; i++) {
            var pending = queue.claim(clock.instant());
            if (pending.isEmpty()) return;
            var delivery = pending.get();
            try {
                transport.send(delivery.email(), delivery.purpose(), delivery.token());
            } catch (AuthFailure e) {
                if (e.code() != AuthFailure.Code.MAIL_UNAVAILABLE) throw e;
                queue.retry(delivery, clock.instant());
                continue;
            }
            queue.complete(delivery);
        }
    }
}
