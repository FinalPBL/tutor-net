package com.tutornet.messaging.adapter.out.chat;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.cloud.FirestoreClient;
import com.tutornet.messaging.application.port.out.ChatStorePort;
import com.tutornet.messaging.application.usecase.MessagingEventIdentity;
import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import com.tutornet.messaging.domain.DomainException;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Firestore room documents and Firebase sign-in tokens. The room's {@code members} field is what
 * firebase/firestore.rules checks, so keep the two in step. Without messaging.firebase.enabled every call is 503.
 */
@Component
public class FirestoreChatStore implements ChatStorePort {

    static long nextSequence(Long current) {
        return current == null ? 1L : Math.addExact(current, 1L);
    }

    static boolean sameImmutablePayload(
            String storedSender, String storedText, String requestedSender, String requestedText) {
        return java.util.Objects.equals(storedSender, requestedSender)
                && java.util.Objects.equals(storedText, requestedText);
    }

    private final ObjectProvider<FirebaseApp> firebase;
    private final String eventsTopic;

    public FirestoreChatStore(
            ObjectProvider<FirebaseApp> firebase,
            @Value("${messaging.events-topic:messaging.events.v1}") String eventsTopic) {
        this.firebase = firebase;
        this.eventsTopic = eventsTopic;
    }

    @Override
    public void ensureRoom(Conversation c) {
        Map<String, Object> room = new HashMap<>();
        room.put(
                "members", List.of(c.participantA().toString(), c.participantB().toString()));
        room.put(
                "createdAt",
                Timestamp.ofTimeSecondsAndNanos(
                        c.createdAt().getEpochSecond(), c.createdAt().getNano()));
        room.put("conversationSequence", 0L);
        room.put("lastMessageId", "");
        try {
            Firestore db = FirestoreClient.getFirestore(app());
            DocumentReference roomRef = db.collection("conversations").document(c.id().toString());
            db.runTransaction(tx -> {
                        if (!tx.get(roomRef).get().exists()) tx.create(roomRef, room);
                        return null;
                    })
                    .get(10, TimeUnit.SECONDS);
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw DomainException.unavailable("Could not create the chat room");
        }
    }

    @Override
    public MessageWrite addMessage(ChatMessage message) {
        return addMessage(null, message);
    }

    @Override
    public MessageWrite addMessage(Conversation conversation, ChatMessage message) {
        try {
            Firestore db = FirestoreClient.getFirestore(app());
            DocumentReference roomRef = db.collection("conversations")
                    .document(message.conversationId().toString());
            DocumentReference ref = db.collection("conversations")
                    .document(message.conversationId().toString())
                    .collection("messages")
                    .document(message.id().toString());
            DocumentReference dispatchRef = db.collection("conversations")
                    .document(message.conversationId().toString())
                    .collection("dispatches")
                    .document(message.id().toString());
            MessageWrite write = db.runTransaction(tx -> {
                        var roomSnapshot = tx.get(roomRef).get();
                        if (!roomSnapshot.exists()) throw DomainException.notFound("Conversation room not found");
                        var snapshot = tx.get(ref).get();
                        var dispatch = conversation == null
                                ? null
                                : tx.get(dispatchRef).get();
                        if (conversation != null
                                && dispatch != null
                                && dispatch.exists()
                                && !MessagingEventIdentity.messageSentId(conversation, message)
                                        .toString()
                                        .equals(dispatch.getString("eventId"))) {
                            throw DomainException.conflict(
                                    "messageId", "messageId is already used with a different dispatch event");
                        }
                        if (snapshot.exists()) {
                            String senderId = snapshot.getString("senderId");
                            String text = snapshot.getString("text");
                            Long sequence = snapshot.getLong("sequence");
                            if (!sameImmutablePayload(
                                    senderId, text, message.senderUserId().toString(), message.text())) {
                                throw DomainException.conflict(
                                        "messageId", "messageId is already used with different message content");
                            }
                            if (conversation != null && (dispatch == null || !dispatch.exists())) {
                                tx.create(
                                        dispatchRef,
                                        dispatchDocument(
                                                conversation,
                                                message,
                                                sentAt(snapshot, message),
                                                sequence == null ? 0L : sequence,
                                                eventsTopic));
                            }
                            Timestamp sentAt = snapshot.getTimestamp("sentAt");
                            Instant storedAt = sentAt == null
                                    ? message.sentAt()
                                    : Instant.ofEpochSecond(sentAt.getSeconds(), sentAt.getNanos());
                            return new MessageWrite(
                                    new ChatMessage(
                                            message.id(),
                                            message.conversationId(),
                                            message.senderUserId(),
                                            text,
                                            storedAt,
                                            sequence),
                                    false);
                        }
                        long sequence = nextSequence(roomSnapshot.getLong("conversationSequence"));
                        Map<String, Object> doc = new HashMap<>();
                        doc.put("senderId", message.senderUserId().toString());
                        doc.put("text", message.text());
                        doc.put("sentAt", timestamp(message.sentAt()));
                        doc.put("sequence", sequence);
                        tx.create(ref, doc);
                        if (conversation != null) {
                            tx.update(
                                    roomRef,
                                    Map.of(
                                            "conversationSequence",
                                            sequence,
                                            "lastMessageId",
                                            message.id().toString()));
                            tx.create(
                                    dispatchRef,
                                    dispatchDocument(
                                            conversation, message, timestamp(message.sentAt()), sequence, eventsTopic));
                        }
                        return new MessageWrite(
                                new ChatMessage(
                                        message.id(),
                                        message.conversationId(),
                                        message.senderUserId(),
                                        message.text(),
                                        message.sentAt(),
                                        sequence),
                                true);
                    })
                    .get(10, TimeUnit.SECONDS);
            // Firestore timestamps have storage precision; return the persisted value so the PostgreSQL
            // outbox and a later Firestore recovery attempt serialize the same immutable event payload.
            var persisted = ref.get().get(10, TimeUnit.SECONDS);
            Timestamp persistedAt = persisted.getTimestamp("sentAt");
            if (persistedAt == null) return write;
            Instant canonicalSentAt = Instant.ofEpochSecond(persistedAt.getSeconds(), persistedAt.getNanos());
            if (canonicalSentAt.equals(write.message().sentAt())) return write;
            return new MessageWrite(
                    new ChatMessage(
                            write.message().id(),
                            write.message().conversationId(),
                            write.message().senderUserId(),
                            write.message().text(),
                            canonicalSentAt,
                            write.message().sequence()),
                    write.created());
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            Throwable cause = e;
            while (cause.getCause() != null && !(cause instanceof DomainException)) {
                cause = cause.getCause();
            }
            if (cause instanceof DomainException domainException) {
                throw domainException;
            }
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw DomainException.unavailable("Could not deliver the message");
        }
    }

    private static Timestamp sentAt(com.google.cloud.firestore.DocumentSnapshot snapshot, ChatMessage message) {
        Timestamp value = snapshot.getTimestamp("sentAt");
        return value == null
                ? Timestamp.ofTimeSecondsAndNanos(
                        message.sentAt().getEpochSecond(), message.sentAt().getNano())
                : value;
    }

    private static Map<String, Object> dispatchDocument(
            Conversation conversation, ChatMessage message, Timestamp sentAt, long sequence, String eventsTopic) {
        Map<String, Object> dispatch = new HashMap<>();
        dispatch.put(
                "eventId",
                MessagingEventIdentity.messageSentId(conversation, message).toString());
        dispatch.put("eventType", MessagingEventIdentity.MESSAGE_SENT_TYPE);
        dispatch.put("eventVersion", MessagingEventIdentity.MESSAGE_SENT_VERSION);
        dispatch.put("topic", eventsTopic);
        dispatch.put("messageKey", conversation.id().toString());
        dispatch.put("conversationId", conversation.id().toString());
        dispatch.put("messageId", message.id().toString());
        dispatch.put("senderUserId", message.senderUserId().toString());
        dispatch.put(
                "recipientUserId", conversation.peerOf(message.senderUserId()).toString());
        dispatch.put("sentAt", sentAt);
        dispatch.put("sequence", sequence);
        dispatch.put("status", "PENDING");
        dispatch.put("attempts", 0);
        dispatch.put("maxAttempts", 5);
        dispatch.put("createdAt", sentAt);
        return dispatch;
    }

    private static Timestamp timestamp(Instant instant) {
        return Timestamp.ofTimeSecondsAndNanos(instant.getEpochSecond(), instant.getNano());
    }

    @Override
    public String signInToken(UUID userId) {
        try {
            return FirebaseAuth.getInstance(app()).createCustomToken(userId.toString());
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            throw DomainException.unavailable("Could not issue a chat token");
        }
    }

    private FirebaseApp app() {
        FirebaseApp app = firebase.getIfAvailable();
        if (app == null) throw DomainException.unavailable("Chat is not configured");
        return app;
    }
}
