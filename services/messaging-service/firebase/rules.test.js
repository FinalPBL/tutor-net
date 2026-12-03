// npm test: runs firestore.rules in the Firestore emulator (needs Java 21+ on PATH).
import { readFileSync } from "node:fs";
import { after, before, beforeEach, test } from "node:test";
import {
    assertFails,
    assertSucceeds,
    initializeTestEnvironment,
} from "@firebase/rules-unit-testing";
import {
    collection,
    doc,
    getDoc,
    deleteDoc,
    getDocs,
    query,
    serverTimestamp,
    setDoc,
    where,
} from "firebase/firestore";

const learner = "11111111-1111-1111-1111-111111111111";
const tutor = "22222222-2222-2222-2222-222222222222";
const stranger = "33333333-3333-3333-3333-333333333333";
const room = "conversations/c1";

let env;
const db = (uid) =>
    (uid
        ? env.authenticatedContext(uid)
        : env.unauthenticatedContext()
    ).firestore();
const message = (uid, text = "hello") => ({
    senderId: uid,
    text,
    sentAt: serverTimestamp(),
});

before(async () => {
    env = await initializeTestEnvironment({
        projectId: "demo-tutornet",
        firestore: {
            rules: readFileSync(
                new URL("./firestore.rules", import.meta.url),
                "utf8",
            ),
        },
    });
});

after(() => env.cleanup());

// What messaging-service writes with the Admin SDK.
beforeEach(async () => {
    await env.clearFirestore();
    await env.withSecurityRulesDisabled((ctx) =>
        setDoc(doc(ctx.firestore(), room), {
            members: [learner, tutor],
            createdAt: new Date(),
        }),
    );
});

test("members read the room and list it; others cannot", async () => {
    await assertSucceeds(getDoc(doc(db(learner), room)));
    await assertSucceeds(
        getDocs(
            query(
                collection(db(tutor), "conversations"),
                where("members", "array-contains", tutor),
            ),
        ),
    );
    await assertFails(getDoc(doc(db(stranger), room)));
    await assertFails(getDoc(doc(db(null), room)));
    await assertFails(getDocs(collection(db(learner), "conversations")));
});

test("nobody but the service creates or changes rooms", async () => {
    await assertFails(
        setDoc(doc(db(learner), room), { members: [learner, stranger] }),
    );
    await assertFails(
        setDoc(doc(db(stranger), "conversations/c2"), {
            members: [stranger, tutor],
        }),
    );
});

// Test data written with rules disabled; real clients write messages themselves.
const seedMessage = (id) =>
    env.withSecurityRulesDisabled((ctx) =>
        setDoc(doc(ctx.firestore(), `${room}/messages/${id}`), {
            senderId: learner,
            text: "hello",
            sentAt: new Date(),
        }),
    );
test("members send their own messages", async () => {
    await assertSucceeds(
        setDoc(doc(db(learner), `${room}/messages/m2`), message(learner)),
    );
    await assertSucceeds(
        setDoc(
            doc(db(tutor), `${room}/messages/m3`),
            message(tutor, "x".repeat(4000)),
        ),
    );
});

test("strangers, anonymous users and impersonators cannot send", async () => {
    await assertFails(
        setDoc(doc(db(stranger), `${room}/messages/m2`), message(stranger)),
    );
    await assertFails(
        setDoc(doc(db(null), `${room}/messages/m2`), message(learner)),
    );
    await assertFails(
        setDoc(doc(db(learner), `${room}/messages/m2`), message(tutor)),
    );
});

test("invalid messages are refused", async () => {
    const write = (data) =>
        setDoc(doc(db(learner), `${room}/messages/m2`), data);
    await assertFails(write(message(learner, "   ")));
    await assertFails(write(message(learner, "x".repeat(4001))));
    await assertFails(
        write({ senderId: learner, text: 42, sentAt: serverTimestamp() }),
    );
    await assertFails(
        write({ senderId: learner, text: "hi", sentAt: new Date(0) }),
    );
    await assertFails(write({ ...message(learner), extra: true }));
    await assertFails(write({ senderId: learner, text: "hi" }));
});

test("messages are immutable: no overwrite (a retry), edit or delete", async () => {
    await seedMessage("m1");
    await assertFails(
        setDoc(
            doc(db(learner), `${room}/messages/m1`),
            message(learner, "edited"),
        ),
    );
    await assertFails(deleteDoc(doc(db(learner), `${room}/messages/m1`)));
});

test("members read messages; strangers and anonymous users cannot", async () => {
    await seedMessage("m1");
    await assertSucceeds(getDoc(doc(db(learner), `${room}/messages/m1`)));
    await assertSucceeds(getDocs(collection(db(tutor), `${room}/messages`)));
    await assertFails(getDoc(doc(db(stranger), `${room}/messages/m1`)));
    await assertFails(getDoc(doc(db(null), `${room}/messages/m1`)));
});
test("members keep their own read marker only", async () => {
    await assertSucceeds(
        setDoc(doc(db(learner), `${room}/reads/${learner}`), {
            lastReadAt: serverTimestamp(),
        }),
    );
    await assertSucceeds(getDoc(doc(db(tutor), `${room}/reads/${learner}`)));
    await assertFails(
        setDoc(doc(db(tutor), `${room}/reads/${learner}`), {
            lastReadAt: serverTimestamp(),
        }),
    );
    await assertFails(
        setDoc(doc(db(learner), `${room}/reads/${learner}`), {
            lastReadAt: new Date(0),
        }),
    );
    await assertFails(
        setDoc(doc(db(stranger), `${room}/reads/${stranger}`), {
            lastReadAt: serverTimestamp(),
        }),
    );
});
