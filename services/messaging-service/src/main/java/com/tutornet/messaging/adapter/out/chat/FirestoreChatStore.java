package com.tutornet.messaging.adapter.out.chat;

import com.google.cloud.Timestamp;
import com.google.cloud.firestore.DocumentReference;
import com.google.cloud.firestore.Firestore;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.cloud.FirestoreClient;
import com.tutornet.messaging.application.port.out.ChatStorePort;
import com.tutornet.messaging.domain.ChatMessage;
import com.tutornet.messaging.domain.Conversation;
import com.tutornet.messaging.domain.DomainException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Component;

/**
 * Firestore room documents, messages and Firebase sign-in tokens. The room's {@code members} field is what
 * firebase/firestore.rules checks for reading, so keep the two in step. Messages are written only here (Admin SDK);
 * clients only read them. Without messaging.firebase.enabled every call is 503.
 */
@Component
public class FirestoreChatStore implements ChatStorePort {

    private final ObjectProvider<FirebaseApp> firebase;

    public FirestoreChatStore(ObjectProvider<FirebaseApp> firebase) {
        this.firebase = firebase;
    }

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
    public boolean addMessage(ChatMessage m) {
        Map<String, Object> doc = Map.of(
                "senderId", m.senderUserId().toString(),
                "text", m.text(),
                "sentAt",
                        Timestamp.ofTimeSecondsAndNanos(
                                m.sentAt().getEpochSecond(), m.sentAt().getNano()));
        try {
            Firestore db = FirestoreClient.getFirestore(app());
            DocumentReference ref = db.collection("conversations")
                    .document(m.conversationId().toString())
                    .collection("messages")
                    .document(m.id().toString());
            // Read-then-create in one Firestore transaction: a retried send with the same id writes nothing.
            return db.runTransaction(tx -> {
                        if (tx.get(ref).get().exists()) return false;
                        tx.create(ref, doc);
                        return true;
                    })
                    .get(10, TimeUnit.SECONDS);
        } catch (DomainException e) {
            throw e;
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            throw DomainException.unavailable("Could not deliver the message");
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
