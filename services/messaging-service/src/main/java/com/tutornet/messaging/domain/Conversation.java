package com.tutornet.messaging.domain;

import java.time.Instant;
import java.util.UUID;

/** A 1:1 conversation. Participants are stored ordered (a < b) so each pair has exactly one row (BR-MS-01). */
public record Conversation(UUID id, UUID participantA, UUID participantB, Instant createdAt) {

    public Conversation {
        if (before(participantB, participantA) || participantA.equals(participantB)) {
            throw new IllegalArgumentException("participantA must sort before participantB");
        }
    }

    public static Conversation between(UUID id, UUID user, UUID peer, Instant now) {
        if (user.equals(peer))
            throw DomainException.invalid("peerUserId", "You cannot open a conversation with yourself");
        return before(user, peer) ? new Conversation(id, user, peer, now) : new Conversation(id, peer, user, now);
    }

    /** PostgreSQL's uuid order (unsigned bytes). UUID.compareTo is signed and disagrees for ids starting 8-f. */
    private static boolean before(UUID x, UUID y) {
        return x.toString().compareTo(y.toString()) < 0;
    }

    public UUID peerOf(UUID user) {
        return user.equals(participantA) ? participantB : participantA;
    }

    public void requireMember(UUID user) {
        if (user == null || (!user.equals(participantA) && !user.equals(participantB))) {
            throw DomainException.forbidden("You are not a member of this conversation");
        }
    }
}
