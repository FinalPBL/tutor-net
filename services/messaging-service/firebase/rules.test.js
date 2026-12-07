// npm test: runs firestore.rules in the Firestore emulator (needs Java 21+ on PATH).
import { readFileSync } from 'node:fs';
import { strict as assert } from 'node:assert';
import { after, before, beforeEach, test } from 'node:test';
import { assertFails, assertSucceeds, initializeTestEnvironment } from '@firebase/rules-unit-testing';
import { collection, deleteDoc, doc, getDoc, getDocs, query, serverTimestamp, setDoc, where } from 'firebase/firestore';

const learner = '11111111-1111-1111-1111-111111111111';
const tutor = '22222222-2222-2222-2222-222222222222';
const stranger = '33333333-3333-3333-3333-333333333333';
const room = 'conversations/c1';

test('dispatch recovery has a collection-group status index', () => {
  const indexes = JSON.parse(readFileSync(new URL('./firestore.indexes.json', import.meta.url), 'utf8'));
  assert.deepEqual(
    indexes.indexes.filter((index) => index.collectionGroup === 'dispatches'),
    [{
      collectionGroup: 'dispatches',
      queryScope: 'COLLECTION_GROUP',
      fields: [{ fieldPath: 'status', order: 'ASCENDING' }],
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
  await env.withSecurityRulesDisabled((ctx) =>
    setDoc(doc(ctx.firestore(), room), { members: [learner, tutor], createdAt: new Date() }));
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

test('nobody but the service creates or changes rooms', async () => {
  await assertFails(setDoc(doc(db(learner), room), { members: [learner, stranger] }));
  await assertFails(setDoc(doc(db(stranger), 'conversations/c2'), { members: [stranger, tutor] }));
  await assertFails(deleteDoc(doc(db(learner), room)));
});

test('clients cannot write messages, even when they are members', async () => {
  await assertFails(setDoc(doc(db(learner), `${room}/messages/m1`), message(learner)));
  await assertFails(setDoc(doc(db(learner), `${room}/messages/m2`), message(tutor)));
  await assertFails(setDoc(doc(db(stranger), `${room}/messages/m3`), message(stranger)));
});

test('members read seeded messages; strangers and anonymous users cannot', async () => {
  await seedMessage('m1');
  await assertSucceeds(getDoc(doc(db(learner), `${room}/messages/m1`)));
  await assertSucceeds(getDocs(collection(db(tutor), `${room}/messages`)));
  await assertFails(getDoc(doc(db(stranger), `${room}/messages/m1`)));
  await assertFails(getDoc(doc(db(null), `${room}/messages/m1`)));
});

test('clients cannot recreate or change an existing message', async () => {
  await seedMessage('m1');
  await assertFails(setDoc(doc(db(learner), `${room}/messages/m1`), message(learner)));
  await assertFails(setDoc(doc(db(learner), `${room}/messages/m1`), message(learner, 'edited')));
  await assertFails(deleteDoc(doc(db(learner), `${room}/messages/m1`)));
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
