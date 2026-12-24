const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_requester_1";
const BOB_UID = "bob_donor_2";
const CAROL_UID = "carol_stranger_3";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function validUser(uid, overrides = {}) {
  return {
    userId: uid,
    displayName: "Alice Rivera",
    bloodType: "O-",
    city: "Austin",
    available: true,
    donationCount: 0,
    createdAt: pastDate(5000),
    updatedAt: pastDate(5000),
    ...overrides,
  };
}

function validDonor(uid, overrides = {}) {
  return {
    userId: uid,
    displayName: "Bob Chen",
    bloodType: "O-",
    city: "Austin",
    available: true,
    donationCount: 0,
    updatedAt: pastDate(5000),
    ...overrides,
  };
}

function validRequest(requesterId, overrides = {}) {
  return {
    requesterId,
    requesterName: "Alice Rivera",
    caseLabel: "Trauma Surgery Unit",
    bloodType: "O-",
    component: "WHOLE_BLOOD",
    urgency: "CRITICAL",
    hospital: "St. Jude General",
    city: "Austin",
    unitsNeeded: 3,
    unitsPledged: 0,
    unitsFulfilled: 0,
    status: "OPEN",
    pledgedDonorIds: [],
    createdAt: pastDate(5000),
    updatedAt: pastDate(5000),
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users cannot read or write any collection", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("donors").where("available", "==", true).get()
  );
  await assertFails(
    unauthDb.collection("blood_requests").where("status", "in", ["OPEN", "MATCHED"]).get()
  );
  await assertFails(
    unauthDb.collection("blood_requests").doc("req_1").set(validRequest(ALICE_UID))
  );
});

test("Private user profile enforces owner-only read/write and blocks PII cross-read and list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set(validUser(ALICE_UID, { phone: "555-0199" }))
  );
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).get());

  // Cross-user read & collection list denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(aliceDb.collection("users").get());

  // Extra ghost field denied
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );

  // Partial update allowed
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      city: "Dallas",
      available: false,
      updatedAt: pastDate(1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      city: "Houston",
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

test("Public donor directory allows opted-in list and blocks PII fields and unfiltered list", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Reject PII field (phone/email) on public donor card
  await assertFails(
    bobDb.collection("donors").doc(BOB_UID).set(validDonor(BOB_UID, { phone: "555-0100" }))
  );

  await assertSucceeds(bobDb.collection("donors").doc(BOB_UID).set(validDonor(BOB_UID)));
  // Aligned filtered query succeeds
  await assertSucceeds(
    aliceDb.collection("donors").where("available", "==", true).get()
  );
  // Unfiltered query rejected
  await assertFails(aliceDb.collection("donors").get());
  // Cross-user overwrite rejected
  await assertFails(
    aliceDb.collection("donors").doc(BOB_UID).update({
      city: "Hijacked",
      updatedAt: pastDate(1000),
    })
  );
});

test("Blood requests support atomic pledge, coordination messages, fulfillment, and terminal locking", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const carolDb = testEnv.authenticatedContext(CAROL_UID).firestore();

  const reqRef = aliceDb.collection("blood_requests").doc("req_1");
  await assertSucceeds(reqRef.set(validRequest(ALICE_UID)));

  // Reject @DocumentId "id" key inside body
  await assertFails(
    aliceDb.collection("blood_requests").doc("req_bad").set(
      validRequest(ALICE_UID, { id: "req_bad" })
    )
  );

  // Aligned Kotlin list queries succeed; unfiltered fails
  await assertSucceeds(
    bobDb.collection("blood_requests").where("status", "in", ["OPEN", "MATCHED"]).get()
  );
  await assertSucceeds(
    aliceDb.collection("blood_requests").where("requesterId", "==", ALICE_UID).get()
  );
  await assertFails(bobDb.collection("blood_requests").get());

  // Non-atomic pledge write without parent batch update fails
  await assertFails(
    bobDb.collection("blood_requests").doc("req_1").collection("pledges").doc(BOB_UID).set({
      requestId: "req_1",
      donorId: BOB_UID,
      requesterId: ALICE_UID,
      donorName: "Bob Chen",
      donorBloodType: "O-",
      etaLabel: "25 mins",
      status: "PLEDGED",
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    })
  );

  // Atomic donor pledge batch succeeds
  const pledgeBatch = bobDb.batch();
  pledgeBatch.set(
    bobDb.collection("blood_requests").doc("req_1").collection("pledges").doc(BOB_UID),
    {
      requestId: "req_1",
      donorId: BOB_UID,
      requesterId: ALICE_UID,
      donorName: "Bob Chen",
      donorBloodType: "O-",
      etaLabel: "25 mins",
      note: "Heading straight to blood bank gate",
      status: "PLEDGED",
      createdAt: pastDate(3000),
      updatedAt: pastDate(3000),
    }
  );
  pledgeBatch.update(bobDb.collection("blood_requests").doc("req_1"), {
    pledgedDonorIds: [BOB_UID],
    unitsPledged: 1,
    status: "MATCHED",
    updatedAt: pastDate(3000),
  });
  await assertSucceeds(pledgeBatch.commit());

  // Pledged donor query succeeds
  await assertSucceeds(
    bobDb.collection("blood_requests").where("pledgedDonorIds", "array-contains", BOB_UID).get()
  );

  // Carol (unrelated user) cannot read Bob's pledge
  await assertFails(
    carolDb.collection("blood_requests").doc("req_1").collection("pledges").doc(BOB_UID).get()
  );

  // Donor updates arrival status
  await assertSucceeds(
    bobDb.collection("blood_requests").doc("req_1").collection("pledges").doc(BOB_UID).update({
      status: "ON_THE_WAY",
      etaLabel: "10 mins",
      updatedAt: pastDate(1000),
    })
  );

  // Private 1-to-1 coordination message between Alice and Bob succeeds
  const msgRef = bobDb
    .collection("blood_requests")
    .doc("req_1")
    .collection("pledges")
    .doc(BOB_UID)
    .collection("messages")
    .doc("msg_1");
  await assertSucceeds(
    msgRef.set({
      requestId: "req_1",
      donorId: BOB_UID,
      senderId: BOB_UID,
      senderName: "Bob Chen",
      text: "Parked outside East Wing entrance.",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: pastDate(1000),
    })
  );

  // Alice queries her thread with Bob
  await assertSucceeds(
    aliceDb
      .collection("blood_requests")
      .doc("req_1")
      .collection("pledges")
      .doc(BOB_UID)
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Carol cannot read Alice-Bob message directly, via unfiltered query, or by querying Alice's UID
  await assertFails(
    carolDb
      .collection("blood_requests")
      .doc("req_1")
      .collection("pledges")
      .doc(BOB_UID)
      .collection("messages")
      .doc("msg_1")
      .get()
  );
  await assertFails(
    carolDb
      .collection("blood_requests")
      .doc("req_1")
      .collection("pledges")
      .doc(BOB_UID)
      .collection("messages")
      .get()
  );
  await assertFails(
    carolDb
      .collection("blood_requests")
      .doc("req_1")
      .collection("pledges")
      .doc(BOB_UID)
      .collection("messages")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );
  await assertFails(
    carolDb
      .collection("blood_requests")
      .doc("req_1")
      .collection("pledges")
      .doc(BOB_UID)
      .collection("messages")
      .doc("msg_bad")
      .set({
        requestId: "req_1",
        donorId: BOB_UID,
        senderId: CAROL_UID,
        senderName: "Carol",
        text: "Spoofed message",
        memberUids: [ALICE_UID, CAROL_UID],
        createdAt: pastDate(1000),
      })
  );

  // Requester marks pledge donated & request fulfilled
  await assertSucceeds(
    aliceDb.collection("blood_requests").doc("req_1").collection("pledges").doc(BOB_UID).update({
      status: "DONATED",
      updatedAt: pastDate(500),
    })
  );
  await assertSucceeds(
    reqRef.update({
      unitsFulfilled: 1,
      status: "FULFILLED",
      updatedAt: pastDate(500),
    })
  );

  // Terminal state lock: fulfilled request rejects further updates
  await assertFails(
    reqRef.update({
      hospital: "Changed After Fulfilled",
      updatedAt: pastDate(200),
    })
  );
});
