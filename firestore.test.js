const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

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

function nowMinus(ms = 2000) {
  return new Date(Date.now() - ms);
}

test("Unauthenticated user cannot read or write any ChatX collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("public_profiles").where("privateAccount", "==", false).get());
  await assertFails(unauth.collection("posts").where("visibility", "==", "PUBLIC").get());
  await assertFails(unauth.collection("stories").where("active", "==", true).get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).collection("private").doc("account").get());
  await assertFails(
    unauth.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice",
      displayName: "Alice",
      privateAccount: false,
      discoverable: true,
      online: true,
      followersCount: 0,
      followingCount: 0,
      postsCount: 0,
      friendsCount: 0,
      friendIds: [],
      createdAt: nowMinus(),
      updatedAt: nowMinus(),
    })
  );
});

test("Private account PII is strictly owner-only", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowMinus(5000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("private").doc("account").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      darkMode: true,
      notifyLikes: true,
      notifyComments: true,
      notifyFollows: true,
      notifyMessages: true,
      notifyBumps: true,
      blockedUserIds: [],
      savedPostIds: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob cannot read or overwrite Alice's private account
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("private").doc("account").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("private").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("private").doc("account").update({
      darkMode: false,
      updatedAt: nowMinus(),
    })
  );

  // Alice can partial update her preferences while keeping createdAt immutable
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("private").doc("account").update({
      darkMode: false,
      savedPostIds: ["post_1"],
      updatedAt: nowMinus(),
    })
  );

  // Reject ghost field / shadow update
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("private").doc("account").update({
      isAdmin: true,
      updatedAt: nowMinus(),
    })
  );
});

test("Public profiles & usernames enforce ownership, uniqueness schema, and filtered list queries", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowMinus(5000);

  await assertSucceeds(
    alice.collection("usernames").doc("alice_dev").set({
      userId: ALICE_UID,
      username: "alice_dev",
      createdAt: ts,
    })
  );

  // Unfiltered username list fails
  await assertFails(bob.collection("usernames").get());

  await assertSucceeds(
    alice.collection("public_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_dev",
      displayName: "Alice",
      bio: "Capturing night lights",
      privateAccount: false,
      discoverable: true,
      online: true,
      followersCount: 0,
      followingCount: 0,
      postsCount: 0,
      friendsCount: 0,
      friendIds: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered query succeeds; unfiltered query fails
  await assertSucceeds(bob.collection("public_profiles").where("privateAccount", "==", false).get());
  await assertSucceeds(bob.collection("public_profiles").where("discoverable", "==", true).get());
  await assertFails(bob.collection("public_profiles").get());

  // Bob cannot hijack Alice's bio
  await assertFails(
    bob.collection("public_profiles").doc(ALICE_UID).update({
      bio: "Hacked",
      updatedAt: nowMinus(),
    })
  );

  // Reject tampered future timestamp
  await assertFails(
    alice.collection("public_profiles").doc(ALICE_UID).update({
      bio: "Future edit",
      updatedAt: new Date(Date.now() + 120000),
    })
  );
});

test("Posts, likes, comments, and stories enforce schema & query alignment", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = nowMinus(5000);

  await assertSucceeds(
    alice.collection("posts").doc("post_1").set({
      authorId: ALICE_UID,
      authorUsername: "alice_dev",
      authorName: "Alice",
      caption: "Neon night #chatx",
      mediaType: "PHOTO",
      mediaData: "data:image/jpeg;base64,AAAA",
      hashtags: ["chatx"],
      category: "Nightlife",
      visibility: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject @DocumentId "id" field inside document body
  await assertFails(
    alice.collection("posts").doc("post_bad").set({
      id: "post_bad",
      authorId: ALICE_UID,
      authorUsername: "alice_dev",
      authorName: "Alice",
      caption: "Bad",
      mediaType: "TEXT",
      visibility: "PUBLIC",
      likesCount: 0,
      commentsCount: 0,
      sharesCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered public posts query succeeds; unfiltered posts query fails
  await assertSucceeds(bob.collection("posts").where("visibility", "==", "PUBLIC").get());
  await assertSucceeds(alice.collection("posts").where("authorId", "==", ALICE_UID).get());
  await assertFails(bob.collection("posts").get());

  // Bob can like and comment on Alice's post
  await assertSucceeds(
    bob.collection("posts").doc("post_1").collection("likes").doc(BOB_UID).set({
      userId: BOB_UID,
      postId: "post_1",
      createdAt: nowMinus(),
    })
  );
  await assertSucceeds(
    bob.collection("posts").doc("post_1").update({
      likesCount: 1,
      updatedAt: nowMinus(),
    })
  );
  // Bob cannot edit Alice's caption
  await assertFails(
    bob.collection("posts").doc("post_1").update({
      caption: "Edited by Bob",
      updatedAt: nowMinus(),
    })
  );

  await assertSucceeds(
    bob.collection("posts").doc("post_1").collection("comments").doc("c_1").set({
      postId: "post_1",
      authorId: BOB_UID,
      authorUsername: "bob_x",
      authorName: "Bob",
      text: "Awesome shot!",
      createdAt: nowMinus(),
      updatedAt: nowMinus(),
    })
  );
  await assertSucceeds(
    alice.collection("posts").doc("post_1").collection("comments").where("postId", "==", "post_1").get()
  );

  // Story creation and filtered query
  await assertSucceeds(
    alice.collection("stories").doc("story_1").set({
      authorId: ALICE_UID,
      authorUsername: "alice_dev",
      authorName: "Alice",
      mediaData: "data:image/jpeg;base64,BBBB",
      caption: "Live now",
      active: true,
      viewersCount: 0,
      expiresAtMs: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bob.collection("stories").where("active", "==", true).get());
  await assertFails(bob.collection("stories").get());
});

test("Bump beacons, friend requests, and chats isolate participants properly", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlie = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = nowMinus(5000);

  await assertSucceeds(
    alice.collection("bump_beacons").doc(ALICE_UID).set({
      userId: ALICE_UID,
      username: "alice_dev",
      displayName: "Alice",
      zoneBucket: "zone_377_-1224",
      venueLabel: "Downtown",
      discoverable: true,
      shakingNow: true,
      friendIds: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bob.collection("bump_beacons").where("discoverable", "==", true).get());
  await assertFails(bob.collection("bump_beacons").get());

  // Friend request
  const reqId = `${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    alice.collection("friend_requests").doc(reqId).set({
      fromId: ALICE_UID,
      fromUsername: "alice_dev",
      fromName: "Alice",
      toId: BOB_UID,
      toUsername: "bob_x",
      toName: "Bob",
      method: "SHAKE",
      status: "PENDING",
      participantIds: [ALICE_UID, BOB_UID],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Charlie cannot read Alice/Bob's friend request
  await assertFails(charlie.collection("friend_requests").doc(reqId).get());
  // Bob accepts
  await assertSucceeds(
    bob.collection("friend_requests").doc(reqId).update({
      status: "ACCEPTED",
      updatedAt: nowMinus(),
    })
  );

  // Chat & messages
  const chatId = `dm_${ALICE_UID}_${BOB_UID}`;
  await assertSucceeds(
    alice.collection("chats").doc(chatId).set({
      chatType: "DIRECT",
      title: "",
      memberUids: [ALICE_UID, BOB_UID],
      createdBy: ALICE_UID,
      lastMessageText: "Hey!",
      lastMessageType: "TEXT",
      lastMessageSenderId: ALICE_UID,
      typingUids: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    alice.collection("chats").doc(chatId).collection("messages").doc("m_1").set({
      chatId,
      senderId: ALICE_UID,
      senderName: "Alice",
      memberUids: [ALICE_UID, BOB_UID],
      messageType: "TEXT",
      text: "Hey Bob!",
      reactions: {},
      readBy: [ALICE_UID],
      deliveredTo: [ALICE_UID],
      deleted: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Participant queries succeed; non-participant Charlie is blocked
  await assertSucceeds(bob.collection("chats").where("memberUids", "array-contains", BOB_UID).get());
  await assertSucceeds(
    bob.collection("chats").doc(chatId).collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(charlie.collection("chats").doc(chatId).get());
  await assertFails(charlie.collection("chats").doc(chatId).collection("messages").doc("m_1").get());
  await assertFails(charlie.collection("chats").doc(chatId).collection("messages").get());
  await assertFails(
    charlie.collection("chats").doc(chatId).collection("messages").where("memberUids", "array-contains", BOB_UID).get()
  );
});
