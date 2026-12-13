// npm test: runs firestore.rules in the Firestore emulator (needs Java 21+ on PATH).
import { readFileSync } from 'node:fs';
import { strict as assert } from 'node:assert';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import {
  collection, deleteDoc, doc, getDoc, getDocs, onSnapshot, query, serverTimestamp, setDoc, where, writeBatch,
} from 'firebase/firestore';

const learner = '11111111-1111-1111-1111-111111111111';
const tutor = '22222222-2222-2222-2222-222222222222';
const stranger = '33333333-3333-3333-3333-333333333333';
const room = 'conversations/c1';

test('dispatch recovery has a collection-group status field override', () => {
  const indexes = JSON.parse(readFileSync(new URL('./firestore.indexes.json', import.meta.url), 'utf8'));
  assert.deepEqual(
    indexes.indexes.filter((index) => index.collectionGroup === 'dispatches'),
    [],
  );
  assert.deepEqual(
    indexes.fieldOverrides.filter((override) =>
      override.collectionGroup === 'dispatches' && override.fieldPath === 'status'),
    [{
      collectionGroup: 'dispatches',
      fieldPath: 'status',
      indexes: [
        { order: 'ASCENDING', queryScope: 'COLLECTION' },
        { order: 'DESCENDING', queryScope: 'COLLECTION' },
        { order: 'ASCENDING', queryScope: 'COLLECTION_GROUP' },
      ],
    }],
  );
});

let env;
const db = (uid) => (uid ? env.authenticatedContext(uid) : env.unauthenticatedContext()).firestore();
const message = (uid, text = 'hello') => ({ senderId: uid, text, sentAt: serverTimestamp() });

before(async () => {
  env = await initializeTestEnvironment({
    projectId: 'demo-tutornet',
    firestore: { rules: readFileSync(new URL('./firestore.rules', import.meta.url), 'utf8') },
  });
});

after(() => env.cleanup());

// What messaging-service writes with the Admin SDK.
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (ctx) => {
    await setDoc(doc(ctx.firestore(), room), {
      members: [learner, tutor], createdAt: new Date(), conversationSequence: 0,
    });
    await setDoc(doc(ctx.firestore(), 'conversations/c2'), {
      members: [tutor, stranger], createdAt: new Date(), conversationSequence: 0,
    });
  });
});

const seedMessage = (id) => env.withSecurityRulesDisabled((ctx) =>
  setDoc(doc(ctx.firestore(), `${room}/messages/${id}`), { senderId: learner, text: 'hello', sentAt: new Date() }));

test('members read the room and list it; others cannot', async () => {
  await assertSucceeds(getDoc(doc(db(learner), room)));
  await assertSucceeds(getDocs(query(collection(db(tutor), 'conversations'), where('members', 'array-contains', tutor))));
  await assertFails(getDoc(doc(db(stranger), room)));
  await assertFails(getDoc(doc(db(null), room)));
  await assertFails(getDocs(collection(db(learner), 'conversations')));
});

test('clients cannot create or change rooms', async () => {
  await assertFails(setDoc(doc(db(learner), room), { members: [learner, stranger] }));
  await assertFails(setDoc(doc(db(stranger), 'conversations/c2'), { members: [stranger, tutor] }));
  await assertFails(deleteDoc(doc(db(learner), room)));
});

test('only an atomic member write may create a message; dispatch remains server-only', async () => {
  await assertFails(setDoc(doc(db(learner), `${room}/messages/m1`), message(learner)));
  await assertFails(setDoc(doc(db(learner), `${room}/messages/m2`), message(tutor)));
  await assertFails(setDoc(doc(db(stranger), `${room}/messages/m3`), message(stranger)));
  await assertFails(setDoc(doc(db(null), `${room}/messages/m4`), message(learner)));
  await assertFails(setDoc(doc(db(learner), `${room}/dispatches/m5`), {
    eventId: 'client-dispatch', status: 'PENDING', messageId: 'm5',
  }));
});

test('a member may atomically create the next message with the room sequence, but not dispatch', async () => {
  const firestore = db(learner);
  const roomRef = doc(firestore, room);
  const messageRef = doc(firestore, `${room}/messages/m-direct`);
  const batch = writeBatch(firestore);
  batch.update(roomRef, { conversationSequence: 1, lastMessageId: 'm-direct' });
  batch.set(messageRef, {
    senderId: learner, text: 'direct', sentAt: serverTimestamp(), sequence: 1,
  });

  await assertSucceeds(batch.commit());
  await assertFails(setDoc(doc(firestore, `${room}/dispatches/m-direct`), {
    eventId: 'client-dispatch', status: 'PENDING', messageId: 'm-direct',
  }));
});

test('atomic message validation rejects spoofed sender, wrong conversation, extra fields, and oversized text', async () => {
  const commit = (uid, messageId, data, roomPath = room) => {
    const firestore = db(uid);
    const batch = writeBatch(firestore);
    batch.update(doc(firestore, roomPath), { conversationSequence: 1, lastMessageId: messageId });
    batch.set(doc(firestore, `${roomPath}/messages/${messageId}`), data);
    return batch.commit();
  };
  const valid = { senderId: learner, text: 'valid', sentAt: serverTimestamp(), sequence: 1 };
  await assertFails(commit(tutor, 'spoof', { ...valid, senderId: learner }));
  await assertFails(commit(learner, 'wrong-room', valid, 'conversations/c2'));
  await assertFails(commit(learner, 'extra', { ...valid, extra: true }));
  await assertFails(commit(learner, 'long', { ...valid, text: 'x'.repeat(4001) }));
  await assertFails(commit(learner, 'spaces', { ...valid, text: '   ' }));
  await assertFails(commit(learner, 'tabs', { ...valid, text: '\t\t' }));
  await assertFails(commit(learner, 'multiline-whitespace', { ...valid, text: ' \n\t  \n' }));
  await assertSucceeds(commit(learner, 'multiline-content', { ...valid, text: 'first line\nsecond line' }));
});

test('a stranger cannot submit an atomic message batch against a real member room', async () => {
  const firestore = db(stranger);
  const batch = writeBatch(firestore);
  batch.update(doc(firestore, room), { conversationSequence: 1, lastMessageId: 'stranger' });
  batch.set(doc(firestore, `${room}/messages/stranger`), {
    senderId: stranger, text: 'intrusion', sentAt: serverTimestamp(), sequence: 1,
  });
  await assertFails(batch.commit());
});

test('members read seeded messages; strangers and anonymous users cannot', async () => {
  await seedMessage('m1');
  await assertSucceeds(getDoc(doc(db(learner), `${room}/messages/m1`)));
  await assertSucceeds(getDocs(collection(db(tutor), `${room}/messages`)));
  await assertFails(getDoc(doc(db(stranger), `${room}/messages/m1`)));
  await assertFails(getDoc(doc(db(null), `${room}/messages/m1`)));
});

test('member listeners receive messages; stranger and anonymous listeners are denied', async () => {
  await seedMessage('listener');
  const listen = (firestore, path) => new Promise((resolve) => {
    let settled = false;
    const finish = (value) => {
      if (settled) return;
      settled = true;
      unsubscribe();
      resolve(value);
    };
    let unsubscribe = () => {};
    unsubscribe = onSnapshot(doc(firestore, path), () => finish('delivered'), (error) => finish(error.code));
    setTimeout(() => finish('timeout'), 3000);
  });
  assert.equal(await listen(db(learner), `${room}/messages/listener`), 'delivered');
  assert.equal(await listen(db(stranger), `${room}/messages/listener`), 'permission-denied');
  assert.equal(await listen(db(null), `${room}/messages/listener`), 'permission-denied');
});

test('clients cannot recreate or change an existing message', async () => {
  await seedMessage('m1');
  await assertFails(setDoc(doc(db(learner), `${room}/messages/m1`), message(learner)));
  await assertFails(setDoc(doc(db(learner), `${room}/messages/m1`), message(learner, 'edited')));
  await assertFails(deleteDoc(doc(db(learner), `${room}/messages/m1`)));
});

test('same-ID retry with a different payload is rejected; idempotency belongs to the SDK transaction', async () => {
  const firestore = db(learner);
  const first = writeBatch(firestore);
  first.update(doc(firestore, room), { conversationSequence: 1, lastMessageId: 'retry-id' });
  first.set(doc(firestore, `${room}/messages/retry-id`), {
    senderId: learner, text: 'first', sentAt: serverTimestamp(), sequence: 1,
  });
  await assertSucceeds(first.commit());
  await assertFails(setDoc(doc(firestore, `${room}/messages/retry-id`), {
    senderId: learner, text: 'different', sentAt: serverTimestamp(), sequence: 1,
  }));
});

test('message shape is enforced', async () => {
  const m = (data) => setDoc(doc(db(learner), `${room}/messages/${Math.random()}`), data);
  await assertFails(m(message(learner, '')));
  await assertFails(m(message(learner, 'x'.repeat(4001))));
  await assertFails(m({ senderId: learner, text: 'hi', sentAt: new Date(0) }));
  await assertFails(m({ ...message(learner), extra: true }));
});

test('members keep their own read marker only', async () => {
  await assertSucceeds(setDoc(doc(db(learner), `${room}/reads/${learner}`), { lastReadAt: serverTimestamp() }));
  await assertSucceeds(getDoc(doc(db(tutor), `${room}/reads/${learner}`)));
  await assertFails(getDoc(doc(db(stranger), `${room}/reads/${learner}`)));
  await assertFails(getDoc(doc(db(null), `${room}/reads/${learner}`)));
  await assertFails(setDoc(doc(db(tutor), `${room}/reads/${learner}`), { lastReadAt: serverTimestamp() }));
  await assertFails(setDoc(doc(db(learner), `${room}/reads/${learner}`), { lastReadAt: new Date(0) }));
  await assertFails(setDoc(doc(db(learner), `${room}/reads/${learner}`), {
    lastReadAt: serverTimestamp(), unexpected: true,
  }));
  await assertFails(setDoc(doc(db(stranger), `${room}/reads/${stranger}`), { lastReadAt: serverTimestamp() }));
  await assertFails(setDoc(doc(db(null), `${room}/reads/${learner}`), { lastReadAt: serverTimestamp() }));
  await assertFails(deleteDoc(doc(db(learner), `${room}/reads/${learner}`)));
});
