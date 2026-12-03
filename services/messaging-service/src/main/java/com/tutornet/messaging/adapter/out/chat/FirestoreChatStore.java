package com.tutornet.messaging.adapter.out.chat;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentSnapshot;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.cloud.FirestoreClient;
import com.tutornet.messaging.application.port.out.ChatStorePort;
import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import com.tutornet.messaging.domain.DomainException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Firestore room documents, messages and Firebase sign-in tokens. The room's {@code members} field
 * is what firebase/firestore.rules checks, so keep the two in step. Clients write messages (see
 * firestore.rules); this class only reads them back to announce them. Without
 * messaging.firebase.enabled every call is 503.
 */
@Component
public class FirestoreChatStore implements ChatStorePort {

    private final ObjectProvider<FirebaseApp> firebase;

    public FirestoreChatStore(ObjectProvider<FirebaseApp> firebase) {
        this.firebase = firebase;
    }

    // Create a document about the chat room in Firestore
    @Override
    public void ensureRoom(Conversation c) {
        Map<String, Object> room = Map.of(
                "members", List.of(c.participantA().toString(), c.participantB().toString()),
                "createdAt",
                        Timestamp.ofTimeSecondsAndNanos(
                                c.createdAt().getEpochSecond(), c.createdAt().getNano()));
        try {
            FirestoreClient.getFirestore(app())
                    .collection("conversations")
                    .document(c.id().toString())
                    .set(room)
                    .get(10, TimeUnit.SECONDS);
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw DomainException.unavailable("Could not create the chat room");
        }
    }

    @Override
    public Optional<ChatMessage> findMessage(UUID conversationId, UUID messageId) {
        try {
            DocumentSnapshot doc = FirestoreClient.getFirestore(app())
                    .collection("conversations")
                    .document(conversationId.toString())
                    .collection("messages")
                    .document(messageId.toString())
                    .get()
                    .get(10, TimeUnit.SECONDS);
            if (!doc.exists()) return Optional.empty();
            Timestamp sentAt = doc.getTimestamp("sentAt");
            return Optional.of(new ChatMessage(
                    messageId,
                    conversationId,
                    UUID.fromString(doc.getString("senderId")),
                    Instant.ofEpochSecond(sentAt.getSeconds(), sentAt.getNanos())));
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw DomainException.unavailable("Could not read the message");
        }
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
