import { strict as assert } from 'node:assert';
import { randomUUID } from 'node:crypto';
import { test } from 'node:test';
import { deleteApp, initializeApp } from 'firebase/app';
import { connectAuthEmulator, getAuth, signInWithCustomToken, signOut } from 'firebase/auth';
import {
  connectFirestoreEmulator,
  doc,
  getDoc,
  getFirestore,
  onSnapshot,
  runTransaction,
  serverTimestamp,
  setDoc,
  writeBatch,
} from 'firebase/firestore';
import { assertSafeLocalUpstreamFixture } from './scripts/local-upstream-emulator-guard.js';

const enabled = process.env.TUTORNET_LOCAL_E2E === 'true';
const required = (name) => {
  const value = process.env[name]?.trim();
  if (!value) throw new Error(`${name} is required when TUTORNET_LOCAL_E2E=true`);
  return value;
};

const loopbackOrigin = (value) => {
  const url = new URL(value);
  if (!['http:', 'https:'].includes(url.protocol)
      || !['127.0.0.1', 'localhost', '[::1]'].includes(url.hostname)
      || url.username || url.password || url.pathname !== '/' || url.search || url.hash) {
    throw new Error('MESSAGING_BASE_URL must be a loopback origin');
  }
  return url.origin;
};

const loopback = (name) => {
  const value = required(name);
  const [host, port, ...extra] = value.split(':');
  if (extra.length || !['127.0.0.1', 'localhost'].includes(host) || !/^\d+$/.test(port)) {
    throw new Error(`${name} must be a loopback host:port`);
  }
  return { host, port: Number(port) };
};

const responseJson = async (response, label) => {
  const body = await response.json().catch(() => ({}));
  assert.equal(response.ok, true, `${label} returned HTTP ${response.status}`);
  return body;
};

test('Messaging upstream requires a loopback origin', () => {
  assert.equal(loopbackOrigin('http://127.0.0.1:8080/'), 'http://127.0.0.1:8080');
  assert.throws(() => loopbackOrigin('https://example.test'), /loopback origin/);
});

test('real local Messaging upstream flow', { skip: !enabled }, async (t) => {
  assertSafeLocalUpstreamFixture();

  const messagingUrl = loopbackOrigin(required('MESSAGING_BASE_URL'));
  const learnerJwt = required('LOCAL_E2E_LEARNER_JWT');
  const learnerId = required('LOCAL_E2E_LEARNER_USER_ID');
  const tutorId = required('LOCAL_E2E_TUTOR_USER_ID');
  const projectId = process.env.FIREBASE_PROJECT_ID?.trim() || 'demo-tutornet';
  assert.equal(projectId, 'demo-tutornet', 'local E2E is restricted to demo-tutornet');
  const authEmulator = loopback('FIREBASE_AUTH_EMULATOR_HOST');
  const firestoreEmulator = loopback('FIRESTORE_EMULATOR_HOST');
  const app = initializeApp({
    apiKey: process.env.FIREBASE_API_KEY?.trim() || 'local-api-key',
    authDomain: `${projectId}.firebaseapp.com`,
    projectId,
    appId: process.env.FIREBASE_APP_ID?.trim() || 'local-messaging-e2e',
  }, `local-messaging-${Date.now()}`);
  const auth = getAuth(app);
  const db = getFirestore(app);
  connectAuthEmulator(auth, `http://${authEmulator.host}:${authEmulator.port}`, { disableWarnings: true });
  connectFirestoreEmulator(db, firestoreEmulator.host, firestoreEmulator.port);

  let unsubscribe = () => {};
  t.after(async () => {
    unsubscribe();
    await signOut(auth).catch(() => {});
    await deleteApp(app);
  });

  const openResponse = await fetch(`${messagingUrl}/api/v1/conversations`, {
    method: 'POST',
    redirect: 'error',
    headers: { Authorization: `Bearer ${learnerJwt}`, 'Content-Type': 'application/json' },
    body: JSON.stringify({ peerUserId: tutorId }),
  });
  const conversation = await responseJson(openResponse, 'matched conversation');
  assert.equal(openResponse.status, 201, 'Marketplace-approved pair must create a conversation');
  assert.equal(conversation.peerUserId, tutorId);

  const token = await chatToken(messagingUrl, learnerJwt);
  assert.equal(typeof token.token, 'string');
  await signInWithCustomToken(auth, token.token);
  assert.equal(auth.currentUser?.uid, learnerId, 'Auth emulator must establish the JWT actor');

  const messageId = randomUUID();
  const messageBody = { messageId, text: 'local upstream e2e message' };
  const send = async () => fetch(
    `${messagingUrl}/api/v1/conversations/${conversation.id}/messages`,
    {
      method: 'POST',
      redirect: 'error',
      headers: { Authorization: `Bearer ${learnerJwt}`, 'Content-Type': 'application/json' },
      body: JSON.stringify(messageBody),
    },
  );
  const firstSend = await send();
  const firstMessage = await responseJson(firstSend, 'first server-authoritative message send');
  assert.equal(firstSend.status, 201);
  const retry = await send();
  const retryMessage = await responseJson(retry, 'idempotent message retry');
  assert.equal(retry.status, 200);
  assert.deepEqual(retryMessage, firstMessage);

  const messageRef = doc(db, 'conversations', conversation.id, 'messages', messageId);
  await new Promise((resolve, reject) => {
    const timer = setTimeout(() => reject(new Error('Firestore realtime listener timed out')), 10000);
    unsubscribe = onSnapshot(messageRef, (snapshot) => {
      if (snapshot.exists() && snapshot.data().senderId === learnerId) {
        clearTimeout(timer);
        resolve();
      }
    }, reject);
  });

  const roomRef = doc(db, 'conversations', conversation.id);
  const directMessageId = randomUUID();
  const directMessageRef = doc(db, 'conversations', conversation.id, 'messages', directMessageId);
  const directSequence = await runTransaction(db, async (transaction) => {
    const room = await transaction.get(roomRef);
    assert.equal(room.exists(), true, 'authorized member must read the conversation');
    const nextSequence = room.data().conversationSequence + 1;
    transaction.update(roomRef, { conversationSequence: nextSequence, lastMessageId: directMessageId });
    transaction.set(directMessageRef, {
      senderId: learnerId,
      text: 'authorized direct client write',
      sentAt: serverTimestamp(),
      sequence: nextSequence,
    });
    return nextSequence;
  });
  const directMessage = await getDoc(directMessageRef);
  assert.equal(directMessage.exists(), true, 'authorized member direct message must persist');
  assert.equal(directMessage.data().senderId, learnerId);
  assert.equal(directMessage.data().sequence, directSequence);

  const readRef = doc(db, 'conversations', conversation.id, 'reads', learnerId);
  await setDoc(readRef, { lastReadAt: serverTimestamp() });
  const persistedRead = await getDoc(readRef);
  assert.equal(persistedRead.exists(), true, 'member read marker must persist');

  await assert.rejects(
    setDoc(doc(db, 'conversations', conversation.id, 'reads', tutorId), { lastReadAt: serverTimestamp() }),
    /PERMISSION_DENIED|permission/i,
  );

  const strangerJwt = required('LOCAL_E2E_STRANGER_JWT');
  await signOut(auth);
  await signInWithCustomToken(auth, (await chatToken(messagingUrl, strangerJwt)).token);
  const strangerId = auth.currentUser?.uid;
  assert.ok(strangerId && strangerId !== learnerId && strangerId !== tutorId,
    'stranger token must represent a non-member');
  await assert.rejects(getDoc(directMessageRef), /PERMISSION_DENIED|permission/i);
  await assert.rejects(
    setDoc(readRef, { lastReadAt: serverTimestamp() }),
    /PERMISSION_DENIED|permission/i,
  );
  const strangerMessageId = randomUUID();
  const strangerBatch = writeBatch(db);
  strangerBatch.update(roomRef, {
    conversationSequence: directSequence + 1,
    lastMessageId: strangerMessageId,
  });
  strangerBatch.set(doc(db, 'conversations', conversation.id, 'messages', strangerMessageId), {
    senderId: strangerId,
    text: 'unauthorized direct client write',
    sentAt: serverTimestamp(),
    sequence: directSequence + 1,
  });
  await assert.rejects(strangerBatch.commit(), /PERMISSION_DENIED|permission/i);
});

async function chatToken(messagingUrl, jwt) {
  const response = await fetch(`${messagingUrl}/api/v1/chat-token`, {
    method: 'POST',
    redirect: 'error',
    headers: { Authorization: `Bearer ${jwt}` },
  });
  return responseJson(response, 'chat token');
}
