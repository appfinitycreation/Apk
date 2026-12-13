const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_host_123";
const BOB_UID = "bob_student_456";
const CHARLIE_UID = "charlie_outsider_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

test("Unauthenticated user cannot read or write boards or classrooms", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("boards").get());
  await assertFails(unauthDb.collection("classrooms").doc("PHY101").get());
  await assertFails(
    unauthDb.collection("classrooms").doc("PHY101").set({
      hostId: ALICE_UID,
      hostName: "Alice",
      roomCode: "PHY101",
      title: "Physics",
      status: "ACTIVE",
      allowParticipantEdit: true,
      currentPageIndex: 0,
      backgroundType: "SOLID",
      backgroundColorHex: "#FFFFFF",
      boardClearSeq: 0,
      memberUids: [ALICE_UID],
      bannedUids: [],
      participantNames: { [ALICE_UID]: "Alice" },
      boardSnapshotJson: "{}",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("User boards: owner CRUD succeeds, ghost fields & cross-user access fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Create valid board (no @DocumentId `id` field)
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("boards").doc("board_1").set({
      userId: ALICE_UID,
      title: "Math Class",
      backgroundType: "GRID",
      backgroundColorHex: "#FFFFFF",
      pageCount: 2,
      favorite: true,
      snapshotJson: "{\"pages\":[]}",
      createdAt: now,
      updatedAt: now,
    })
  );

  // List own boards
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("boards").get());

  // Partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("boards").doc("board_1").update({
      title: "Math Class Updated",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject ghost field on create
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("boards").doc("board_2").set({
      id: "board_2",
      userId: ALICE_UID,
      title: "Bad Board",
      backgroundType: "SOLID",
      backgroundColorHex: "#FFFFFF",
      pageCount: 1,
      favorite: false,
      snapshotJson: "{}",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject immutable createdAt update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("boards").doc("board_1").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cross-user read & write denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("boards").doc("board_1").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("boards").get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("boards").doc("board_1").update({
      title: "Hijacked",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Live classroom: host creates, student joins, emits events, host removes student, host ends class", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  // Host creates classroom
  await assertSucceeds(
    aliceDb.collection("classrooms").doc("PHY101").set({
      hostId: ALICE_UID,
      hostName: "Prof Alice",
      roomCode: "PHY101",
      title: "Physics 101",
      status: "ACTIVE",
      allowParticipantEdit: true,
      currentPageIndex: 0,
      backgroundType: "SOLID",
      backgroundColorHex: "#FFFFFF",
      boardClearSeq: 0,
      memberUids: [ALICE_UID],
      bannedUids: [],
      participantNames: { [ALICE_UID]: "Prof Alice" },
      boardSnapshotJson: "{}",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unfiltered list on classrooms denied; member-filtered succeeds
  await assertFails(aliceDb.collection("classrooms").get());
  await assertSucceeds(
    aliceDb.collection("classrooms").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Student joins room by code
  await assertSucceeds(bobDb.collection("classrooms").doc("PHY101").get());
  await assertSucceeds(
    bobDb.collection("classrooms").doc("PHY101").update({
      memberUids: [ALICE_UID, BOB_UID],
      participantNames: { [ALICE_UID]: "Prof Alice", [BOB_UID]: "Bob" },
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Student cannot toggle allowParticipantEdit or end class
  await assertFails(
    bobDb.collection("classrooms").doc("PHY101").update({
      allowParticipantEdit: false,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Student can emit a stroke batch event when allowParticipantEdit == true
  await assertSucceeds(
    bobDb.collection("classrooms").doc("PHY101").collection("events").doc("evt_1").set({
      roomCode: "PHY101",
      hostId: ALICE_UID,
      authorId: BOB_UID,
      authorName: "Bob",
      eventType: "STROKE_BATCH",
      pageIndex: 0,
      payloadJson: "{\"points\":[]}",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 500),
    })
  );

  // Member query on events succeeds; unfiltered events query fails
  await assertSucceeds(
    bobDb.collection("classrooms").doc("PHY101").collection("events")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(
    charlieDb.collection("classrooms").doc("PHY101").collection("events").get()
  );

  // Outsider cannot emit events
  await assertFails(
    charlieDb.collection("classrooms").doc("PHY101").collection("events").doc("evt_2").set({
      roomCode: "PHY101",
      hostId: ALICE_UID,
      authorId: CHARLIE_UID,
      authorName: "Charlie",
      eventType: "STROKE_BATCH",
      pageIndex: 0,
      payloadJson: "{}",
      memberUids: [ALICE_UID, CHARLIE_UID],
      createdAt: new Date(Date.now() - 400),
    })
  );

  // Host removes Bob (adds to bannedUids)
  await assertSucceeds(
    aliceDb.collection("classrooms").doc("PHY101").update({
      memberUids: [ALICE_UID],
      bannedUids: [BOB_UID],
      participantNames: { [ALICE_UID]: "Prof Alice" },
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Banned Bob cannot read room or rejoin or emit events
  await assertFails(bobDb.collection("classrooms").doc("PHY101").get());
  await assertFails(
    bobDb.collection("classrooms").doc("PHY101").collection("events").doc("evt_3").set({
      roomCode: "PHY101",
      hostId: ALICE_UID,
      authorId: BOB_UID,
      authorName: "Bob",
      eventType: "STROKE_BATCH",
      pageIndex: 0,
      payloadJson: "{}",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 200),
    })
  );

  // Host ends class -> terminal state locks out subsequent updates
  await assertSucceeds(
    aliceDb.collection("classrooms").doc("PHY101").update({
      status: "ENDED",
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceDb.collection("classrooms").doc("PHY101").update({
      title: "Reopened",
      updatedAt: new Date(Date.now() - 50),
    })
  );
});

test("Live classroom webcamFeeds & Q&A: host and member stream & Q&A even when drawing locked; outsiders denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    aliceDb.collection("classrooms").doc("CAM101").set({
      hostId: ALICE_UID,
      hostName: "Prof Alice",
      roomCode: "CAM101",
      title: "Webcam Q&A Class",
      status: "ACTIVE",
      allowParticipantEdit: false, // drawing locked, webcam Q&A still works
      currentPageIndex: 0,
      backgroundType: "WHITE",
      backgroundColorHex: "#FFFFFF",
      boardClearSeq: 0,
      memberUids: [ALICE_UID, BOB_UID],
      bannedUids: [],
      participantNames: { [ALICE_UID]: "Prof Alice", [BOB_UID]: "Bob" },
      boardSnapshotJson: "[]",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Student Bob publishes webcam feed and asks a question
  await assertSucceeds(
    bobDb.collection("classrooms").doc("CAM101").collection("webcamFeeds").doc(BOB_UID).set({
      roomCode: "CAM101",
      hostId: ALICE_UID,
      uid: BOB_UID,
      displayName: "Bob",
      role: "PARTICIPANT",
      cameraActive: true,
      micActive: true,
      facingFront: true,
      handRaised: true,
      audioLevel: 65,
      audioSeq: 1,
      frameBase64: "AQIDBA==",
      audioChunkBase64: "BQgJCg==",
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertSucceeds(
    bobDb.collection("classrooms").doc("CAM101").collection("qa").doc("qa_1").set({
      roomCode: "CAM101",
      hostId: ALICE_UID,
      authorId: BOB_UID,
      authorName: "Bob",
      authorRole: "PARTICIPANT",
      kind: "QUESTION",
      text: "Can you explain step 2 on the board?",
      replyToAuthor: "",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 800),
    })
  );

  // Host Alice answers via webcam Q&A and lists feeds & qa scoped by memberUids
  await assertSucceeds(
    aliceDb.collection("classrooms").doc("CAM101").collection("qa").doc("qa_2").set({
      roomCode: "CAM101",
      hostId: ALICE_UID,
      authorId: ALICE_UID,
      authorName: "Prof Alice",
      authorRole: "HOST",
      kind: "ANSWER",
      text: "Sure! Look at the quadratic formula on the left.",
      replyToAuthor: "Bob",
      memberUids: [ALICE_UID, BOB_UID],
      createdAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(
    aliceDb.collection("classrooms").doc("CAM101").collection("webcamFeeds")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertSucceeds(
    bobDb.collection("classrooms").doc("CAM101").collection("qa")
      .where("memberUids", "array-contains", BOB_UID).get()
  );

  // Impersonation & outsider access fail
  await assertFails(
    bobDb.collection("classrooms").doc("CAM101").collection("webcamFeeds").doc(ALICE_UID).set({
      roomCode: "CAM101",
      hostId: ALICE_UID,
      uid: ALICE_UID,
      displayName: "Bob Spoof",
      role: "HOST",
      cameraActive: true,
      micActive: false,
      facingFront: true,
      handRaised: false,
      audioLevel: 0,
      audioSeq: 0,
      frameBase64: "",
      audioChunkBase64: "",
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: new Date(Date.now() - 300),
    })
  );
  await assertFails(
    charlieDb.collection("classrooms").doc("CAM101").collection("qa").get()
  );
  await assertFails(
    charlieDb.collection("classrooms").doc("CAM101").collection("qa").where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("classrooms").doc("CAM101").collection("qa").doc("qa_1").get()
  );
  await assertFails(
    charlieDb.collection("classrooms").doc("CAM101").collection("qa").doc("qa_bad").set({
      roomCode: "CAM101",
      hostId: ALICE_UID,
      authorId: CHARLIE_UID,
      authorName: "Charlie",
      authorRole: "PARTICIPANT",
      kind: "QUESTION",
      text: "Intruder message",
      replyToAuthor: "",
      memberUids: [ALICE_UID, CHARLIE_UID],
      createdAt: new Date(Date.now() - 200),
    })
  );
});
