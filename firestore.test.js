const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_1";
const BOB_UID = "bob_uid_2";
const EPISODE_KEY = "jkanime__one-piece__1";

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

function buildValidCommentPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    authorName: "KitsuneFan",
    authorAvatarUrl: "https://example.com/avatar.png",
    episodeKey: EPISODE_KEY,
    animeTitle: "One Piece",
    episodeNumber: 1,
    text: "Excelente primer episodio!",
    spoiler: false,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildValidFavoritePayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    animeSlug: "one-piece",
    animeTitle: "One Piece",
    coverUrl: "https://example.com/onepiece.jpg",
    type: "TV",
    status: "En emision",
    totalEpisodesText: "1100+",
    providerId: "jkanime",
    profileId: "default",
    watchStatus: "WATCHING",
    addedAtMillis: 1700000000000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildValidHistoryPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    animeSlug: "one-piece",
    animeTitle: "One Piece",
    coverUrl: "https://example.com/onepiece.jpg",
    episodeNumber: 1,
    positionMs: 125000,
    durationMs: 1420000,
    updatedAtMillis: 1700000000000,
    providerId: "jkanime",
    episodeUrl: "https://jkanime.net/one-piece/1/",
    profileId: "default",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildValidCommunityPostPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    authorName: "KitsuneFan",
    authorAvatarKey: "kitsune",
    topic: "RECOMMENDATION",
    content: "Recomiendo mucho Frieren si les gusta la fantasía tranquila.",
    animeSlug: "sousou-no-frieren",
    animeTitle: "Sousou no Frieren",
    providerId: "jkanime",
    likesCount: 0,
    likedUserIds: [],
    repliesCount: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildValidCommunityReplyPayload(uid, postId, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    authorName: "BobOtaku",
    authorAvatarKey: "sakura",
    postId,
    text: "Totalmente recomendada!",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function buildValidProfilePayload(uid, profileId = "default", overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    profileId,
    name: "Kitsune",
    avatarKey: "kitsune",
    preferredProviderId: "jkanime",
    createdAtMillis: 1700000000000,
    updatedAtMillis: 1700000005000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Unauthenticated user cannot list, get, or write episode comments", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const commentsCol = unauthDb
    .collection("episodes")
    .doc(EPISODE_KEY)
    .collection("comments");

  await assertFails(commentsCol.orderBy("createdAt", "desc").limit(50).get());
  await assertFails(commentsCol.doc("comment_1").get());
  await assertFails(
    commentsCol.doc("comment_1").set(buildValidCommentPayload(ALICE_UID))
  );
});

test("Authenticated user can post, read, update own comment, and delete own comment", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceComments = aliceDb
    .collection("episodes")
    .doc(EPISODE_KEY)
    .collection("comments");

  await assertSucceeds(
    aliceComments.doc("comment_1").set(buildValidCommentPayload(ALICE_UID))
  );

  await assertSucceeds(
    aliceComments.orderBy("createdAt", "desc").limit(60).get()
  );

  await assertSucceeds(
    aliceComments.doc("comment_1").update({
      text: "Editado: increíble animación!",
      spoiler: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  await assertSucceeds(aliceComments.doc("comment_1").delete());
});

test("Authenticated user can post threaded reply with @mention and cannot mutate reply parent after create", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceComments = aliceDb
    .collection("episodes")
    .doc(EPISODE_KEY)
    .collection("comments");
  const bobComments = bobDb
    .collection("episodes")
    .doc(EPISODE_KEY)
    .collection("comments");

  await assertSucceeds(
    aliceComments.doc("root_1").set(buildValidCommentPayload(ALICE_UID))
  );

  await assertSucceeds(
    bobComments.doc("reply_1").set(
      buildValidCommentPayload(BOB_UID, {
        authorName: "BobOtaku",
        parentCommentId: "root_1",
        replyToCommentId: "root_1",
        replyToAuthorName: "KitsuneFan",
        text: "@KitsuneFan totalemente de acuerdo con esa escena!",
      })
    )
  );

  await assertFails(
    bobComments.doc("reply_bad").set(
      buildValidCommentPayload(BOB_UID, {
        parentCommentId: "bad/id/with/slashes",
      })
    )
  );

  await assertFails(
    bobComments.doc("reply_1").update({
      parentCommentId: "other_root",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Authenticated user can read another user's comment but cannot edit, delete, or spoof userId", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx
      .firestore()
      .collection("episodes")
      .doc(EPISODE_KEY)
      .collection("comments")
      .doc("bob_comment")
      .set(buildValidCommentPayload(BOB_UID));
  });

  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceComments = aliceDb
    .collection("episodes")
    .doc(EPISODE_KEY)
    .collection("comments");

  await assertSucceeds(aliceComments.doc("bob_comment").get());
  await assertSucceeds(aliceComments.orderBy("createdAt", "desc").get());

  await assertFails(
    aliceComments.doc("bob_comment").update({
      text: "Hijacked",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(aliceComments.doc("bob_comment").delete());

  await assertFails(
    aliceComments.doc("spoof_comment").set(buildValidCommentPayload(BOB_UID))
  );
});

test("Schema validation rejects @DocumentId id field, ghost fields, oversized text, and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const aliceComments = aliceDb
    .collection("episodes")
    .doc(EPISODE_KEY)
    .collection("comments");

  await assertFails(
    aliceComments
      .doc("bad_id_field")
      .set(buildValidCommentPayload(ALICE_UID, { id: "bad_id_field" }))
  );

  await assertFails(
    aliceComments
      .doc("ghost_field")
      .set(buildValidCommentPayload(ALICE_UID, { isVerified: true }))
  );

  await assertFails(
    aliceComments
      .doc("empty_text")
      .set(buildValidCommentPayload(ALICE_UID, { text: "" }))
  );

  await assertFails(
    aliceComments
      .doc("long_text")
      .set(buildValidCommentPayload(ALICE_UID, { text: "a".repeat(501) }))
  );

  await assertFails(
    aliceComments
      .doc("future_ts")
      .set(
        buildValidCommentPayload(ALICE_UID, {
          createdAt: new Date(Date.now() + 60000),
        })
      )
  );

  await assertSucceeds(
    aliceComments.doc("valid_doc").set(buildValidCommentPayload(ALICE_UID))
  );
  await assertFails(
    aliceComments.doc("valid_doc").update({
      createdAt: new Date(Date.now() - 200),
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Cloud Favorites and History enforce strict per-user ownership and schema validation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const unauthDb = testEnv.unauthenticatedContext().firestore();

  const aliceFavRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("favorites")
    .doc("default__jkanime__one-piece");
  const aliceHistRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("history")
    .doc("default__jkanime__one-piece__1");

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("favorites").get()
  );

  await assertSucceeds(aliceFavRef.set(buildValidFavoritePayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("favorites").get()
  );
  await assertSucceeds(
    aliceFavRef.update({
      watchStatus: "COMPLETED",
      updatedAt: new Date(Date.now() - 300),
    })
  );

  await assertSucceeds(aliceHistRef.set(buildValidHistoryPayload(ALICE_UID)));
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("history").get()
  );
  await assertSucceeds(
    aliceHistRef.update({
      positionMs: 420000,
      updatedAtMillis: 1700000099000,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("favorites").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favorites")
      .doc("default__jkanime__one-piece")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("default__jkanime__one-piece__1")
      .set(buildValidHistoryPayload(ALICE_UID))
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favorites")
      .doc("default__jkanime__one-piece")
      .delete()
  );

  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("favorites")
      .doc("bad_status")
      .set(buildValidFavoritePayload(ALICE_UID, { watchStatus: "UNKNOWN" }))
  );
  await assertFails(
    aliceDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("history")
      .doc("bad_pos")
      .set(buildValidHistoryPayload(ALICE_UID, { positionMs: -10 }))
  );

  await assertSucceeds(aliceFavRef.delete());
  await assertSucceeds(aliceHistRef.delete());
});

test("Community posts and replies enforce auth, PII absence, bounded like toggling, atomic reply counts, and author-only deletes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const alicePosts = aliceDb.collection("community").doc("global").collection("posts");
  const bobPosts = bobDb.collection("community").doc("global").collection("posts");
  const unauthPosts = unauthDb.collection("community").doc("global").collection("posts");

  // Unauthenticated can read public posts feed, but cannot write
  await assertSucceeds(unauthPosts.orderBy("createdAt", "desc").limit(100).get());
  await assertFails(
    unauthPosts.doc("post_1").set(buildValidCommunityPostPayload(ALICE_UID))
  );

  // Reject PII userEmail field or spoofed UID or non-zero initial likes
  await assertFails(
    alicePosts.doc("bad_email").set(
      buildValidCommunityPostPayload(ALICE_UID, { userEmail: "alice@example.com" })
    )
  );
  await assertFails(
    alicePosts.doc("bad_uid").set(buildValidCommunityPostPayload(BOB_UID))
  );
  await assertFails(
    alicePosts.doc("bad_likes").set(
      buildValidCommunityPostPayload(ALICE_UID, {
        likesCount: 1,
        likedUserIds: [ALICE_UID],
      })
    )
  );

  // Valid create + query succeeds (with and without spoiler flag); non-boolean spoiler rejected
  await assertFails(
    alicePosts.doc("bad_spoiler").set(
      buildValidCommunityPostPayload(ALICE_UID, { spoiler: "yes" })
    )
  );
  await assertSucceeds(
    alicePosts.doc("post_1").set(buildValidCommunityPostPayload(ALICE_UID, { spoiler: true }))
  );
  await assertSucceeds(
    bobPosts.orderBy("createdAt", "desc").limit(100).get()
  );

  // Bob can like and unlike post_1 cleanly, but cannot forge Alice's UID or tamper with content
  await assertSucceeds(
    bobPosts.doc("post_1").update({
      likedUserIds: [BOB_UID],
      likesCount: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    bobPosts.doc("post_1").update({
      likedUserIds: [BOB_UID, ALICE_UID],
      likesCount: 2,
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(
    bobPosts.doc("post_1").update({
      content: "Hijacked post",
      updatedAt: new Date(Date.now() - 400),
    })
  );
  await assertFails(bobPosts.doc("post_1").delete());

  // Bob unlike succeeds
  await assertSucceeds(
    bobPosts.doc("post_1").update({
      likedUserIds: [],
      likesCount: 0,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  // Atomic batch reply creation + repliesCount increment succeeds; orphan increment without reply fails
  await assertFails(
    bobPosts.doc("post_1").update({
      repliesCount: 1,
      lastReplyId: "nonexistent_reply",
      updatedAt: new Date(Date.now() - 250),
    })
  );

  const batch = bobDb.batch();
  const replyRef = bobPosts.doc("post_1").collection("replies").doc("reply_1");
  batch.set(replyRef, buildValidCommunityReplyPayload(BOB_UID, "post_1", { spoiler: true }));
  batch.update(bobPosts.doc("post_1"), {
    repliesCount: 1,
    lastReplyId: "reply_1",
    updatedAt: new Date(Date.now() - 200),
  });
  await assertSucceeds(batch.commit());

  await assertSucceeds(
    alicePosts.doc("post_1").collection("replies").orderBy("createdAt", "asc").get()
  );
  // Guest can read post and replies, but cannot like, reply, edit, or delete
  await assertSucceeds(unauthPosts.doc("post_1").get());
  await assertSucceeds(
    unauthPosts.doc("post_1").collection("replies").orderBy("createdAt", "asc").get()
  );
  await assertSucceeds(
    unauthPosts.doc("post_1").collection("replies").doc("reply_1").get()
  );
  await assertFails(
    unauthPosts.doc("post_1").update({
      likedUserIds: ["guest"],
      likesCount: 1,
      updatedAt: new Date(Date.now() - 150),
    })
  );
  await assertFails(
    unauthPosts
      .doc("post_1")
      .collection("replies")
      .doc("guest_reply")
      .set(buildValidCommunityReplyPayload("guest", "post_1"))
  );
  await assertFails(unauthPosts.doc("post_1").delete());
  await assertFails(unauthPosts.doc("post_1").collection("replies").doc("reply_1").delete());

  // Alice cannot delete Bob's reply, Bob can delete Bob's reply, Alice can delete Alice's post
  await assertFails(alicePosts.doc("post_1").collection("replies").doc("reply_1").delete());
  await assertSucceeds(bobPosts.doc("post_1").collection("replies").doc("reply_1").delete());
  await assertSucceeds(alicePosts.doc("post_1").delete());
});

test("Cloud Profiles enforce strict per-user ownership, schema bounds, and immutable fields", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceProfiles = aliceDb.collection("users").doc(ALICE_UID).collection("profiles");
  const bobViewAliceProfiles = bobDb.collection("users").doc(ALICE_UID).collection("profiles");

  // Unauthenticated access is denied
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("profiles").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("profiles")
      .doc("default")
      .set(buildValidProfilePayload(ALICE_UID))
  );

  // Owner create, list, get, and update succeed
  await assertSucceeds(
    aliceProfiles.doc("default").set(buildValidProfilePayload(ALICE_UID, "default"))
  );
  await assertSucceeds(
    aliceProfiles
      .doc("p_1234abcd")
      .set(buildValidProfilePayload(ALICE_UID, "p_1234abcd", { name: "Sakura", avatarKey: "mage" }))
  );
  await assertSucceeds(aliceProfiles.get());
  await assertSucceeds(aliceProfiles.doc("p_1234abcd").get());
  await assertSucceeds(
    aliceProfiles.doc("p_1234abcd").update({
      name: "Sakura Chan",
      avatarKey: "neko",
      preferredProviderId: "latanime",
      updatedAtMillis: 1700000099000,
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Cross-user access is denied
  await assertFails(bobViewAliceProfiles.get());
  await assertFails(bobViewAliceProfiles.doc("default").get());
  await assertFails(
    bobViewAliceProfiles
      .doc("bob_injected")
      .set(buildValidProfilePayload(ALICE_UID, "bob_injected"))
  );
  await assertFails(
    bobViewAliceProfiles.doc("p_1234abcd").update({
      name: "Hijacked",
      updatedAtMillis: 1700000199000,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(bobViewAliceProfiles.doc("p_1234abcd").delete());

  // Schema validation rejects @DocumentId id, mismatched profileId, long names, bad provider, negative timestamps
  await assertFails(
    aliceProfiles
      .doc("bad_id_field")
      .set(buildValidProfilePayload(ALICE_UID, "bad_id_field", { id: "bad_id_field" }))
  );
  await assertFails(
    aliceProfiles
      .doc("mismatch_doc")
      .set(buildValidProfilePayload(ALICE_UID, "other_id"))
  );
  await assertFails(
    aliceProfiles
      .doc("long_name")
      .set(buildValidProfilePayload(ALICE_UID, "long_name", { name: "A".repeat(25) }))
  );
  await assertFails(
    aliceProfiles
      .doc("bad_provider")
      .set(buildValidProfilePayload(ALICE_UID, "bad_provider", { preferredProviderId: "crunchy" }))
  );
  await assertFails(
    aliceProfiles
      .doc("bad_millis")
      .set(
        buildValidProfilePayload(ALICE_UID, "bad_millis", {
          createdAtMillis: 2000,
          updatedAtMillis: 1000,
        })
      )
  );

  // Immutable fields cannot change on update
  await assertFails(
    aliceProfiles.doc("p_1234abcd").update({
      createdAtMillis: 123456,
      updatedAtMillis: 1700000299000,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceProfiles.doc("p_1234abcd").update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Owner can set a valid SHA-256 pinHash, update/clear it, and invalid pinHash values are rejected
  const validSha256 = "a".repeat(64);
  await assertSucceeds(
    aliceProfiles.doc("p_1234abcd").update({
      pinHash: validSha256,
      updatedAtMillis: 1700000105000,
      updatedAt: new Date(Date.now() - 150),
    })
  );
  await assertSucceeds(
    aliceProfiles.doc("p_1234abcd").update({
      pinHash: "",
      updatedAtMillis: 1700000110000,
      updatedAt: new Date(Date.now() - 120),
    })
  );
  await assertFails(
    aliceProfiles.doc("p_1234abcd").update({
      pinHash: "1234",
      updatedAtMillis: 1700000115000,
      updatedAt: new Date(Date.now() - 110),
    })
  );

  // Owner can store, update, and clear valid Base64 customAvatarData; invalid/oversized payloads fail
  await assertSucceeds(
    aliceProfiles.doc("p_1234abcd").update({
      customAvatarData: "AQIDBA==",
      updatedAtMillis: 1700000120000,
      updatedAt: new Date(Date.now() - 105),
    })
  );
  await assertSucceeds(
    aliceProfiles.doc("p_1234abcd").update({
      customAvatarData: "",
      updatedAtMillis: 1700000125000,
      updatedAt: new Date(Date.now() - 102),
    })
  );
  await assertFails(
    aliceProfiles.doc("p_1234abcd").update({
      customAvatarData: "not valid base64!",
      updatedAtMillis: 1700000130000,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    aliceProfiles.doc("p_1234abcd").update({
      customAvatarData: "A".repeat(90001),
      updatedAtMillis: 1700000135000,
      updatedAt: new Date(Date.now() - 95),
    })
  );

  // Owner can delete custom profile
  await assertSucceeds(aliceProfiles.doc("p_1234abcd").delete());
});

function buildValidEntitlementPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    entitlementId: "ad_free",
    adFree: true,
    paymentMethod: "paypal",
    orderId: "5O190127TN364715T",
    amountUsd: "2.99",
    currencyCode: "USD",
    verifiedAtMillis: 1700000000000,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("Cloud Entitlements enforce owner-only access, valid PayPal/Play schema, and non-deletable receipts", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();

  const aliceEntitlements = aliceDb.collection("users").doc(ALICE_UID).collection("entitlements");
  const bobViewAlice = bobDb.collection("users").doc(ALICE_UID).collection("entitlements");

  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("entitlements").doc("ad_free").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("entitlements")
      .doc("ad_free")
      .set(buildValidEntitlementPayload(ALICE_UID))
  );

  await assertSucceeds(
    aliceEntitlements.doc("ad_free").set(buildValidEntitlementPayload(ALICE_UID))
  );
  await assertSucceeds(aliceEntitlements.doc("ad_free").get());
  await assertSucceeds(aliceEntitlements.get());

  await assertFails(bobViewAlice.get());
  await assertFails(bobViewAlice.doc("ad_free").get());
  await assertFails(
    bobViewAlice.doc("ad_free").set(buildValidEntitlementPayload(ALICE_UID))
  );

  // Invalid entitlement ID, payment method, short orderId, or non-USD currency fails
  await assertFails(
    aliceEntitlements
      .doc("other_doc")
      .set(buildValidEntitlementPayload(ALICE_UID, { entitlementId: "other_doc" }))
  );
  await assertFails(
    aliceEntitlements
      .doc("ad_free")
      .set(buildValidEntitlementPayload(ALICE_UID, { paymentMethod: "crypto" }))
  );
  await assertFails(
    aliceEntitlements
      .doc("ad_free")
      .set(buildValidEntitlementPayload(ALICE_UID, { orderId: "123" }))
  );
  await assertFails(
    aliceEntitlements
      .doc("ad_free")
      .set(buildValidEntitlementPayload(ALICE_UID, { currencyCode: "EUR" }))
  );

  // Valid update succeeds, delete is denied
  await assertSucceeds(
    aliceEntitlements.doc("ad_free").update({
      paymentMethod: "paypal",
      orderId: "8AB12345CD678901E",
      amountUsd: "2.99",
      currencyCode: "USD",
      adFree: true,
      verifiedAtMillis: 1700000050000,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(aliceEntitlements.doc("ad_free").delete());
});

function buildValidAnimeShortPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 1000);
  return {
    userId: uid,
    authorName: "KitsuneFan",
    authorAvatarKey: "kitsune",
    animeSlug: "shinmai-maou-no-testament",
    animeTitle: "Shinmai Maou no Testament",
    coverUrl: "https://example.com/cover.jpg",
    providerId: "jkanime",
    episodeNumber: 1,
    episodeUrl: "https://jkanime.net/shinmai-maou-no-testament/1/",
    startPositionMs: 60000,
    endPositionMs: 80000,
    caption: "Momento épico del episodio 1",
    synopsis: "Basara Toujo vive una situación inesperada...",
    genres: ["Acción", "Fantasía"],
    seasonLabel: "Subtitulado",
    spoiler: false,
    likesCount: 0,
    likedUserIds: [],
    savesCount: 0,
    savedUserIds: [],
    commentsCount: 0,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

test("community/global/shorts enforces auth, bounds, like/save toggles, atomic comment batch, and owner delete", async () => {
  const unauthShorts = testEnv
    .unauthenticatedContext()
    .firestore()
    .collection("community")
    .doc("global")
    .collection("shorts");
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceShorts = aliceDb.collection("community").doc("global").collection("shorts");
  const bobShorts = bobDb.collection("community").doc("global").collection("shorts");

  // Unauthenticated can read public Shorts feed, but cannot write
  await assertSucceeds(unauthShorts.get());
  await assertFails(unauthShorts.doc("short_1").set(buildValidAnimeShortPayload(ALICE_UID)));

  // Spoofed userId or invalid clip duration denied
  await assertFails(
    aliceShorts.doc("short_bad_uid").set(buildValidAnimeShortPayload(BOB_UID))
  );
  await assertFails(
    aliceShorts
      .doc("short_too_long")
      .set(buildValidAnimeShortPayload(ALICE_UID, { startPositionMs: 1000, endPositionMs: 90000 }))
  );
  await assertFails(
    aliceShorts
      .doc("short_too_short")
      .set(buildValidAnimeShortPayload(ALICE_UID, { startPositionMs: 10000, endPositionMs: 11000 }))
  );
  await assertFails(
    aliceShorts
      .doc("short_fake_likes")
      .set(buildValidAnimeShortPayload(ALICE_UID, { likesCount: 5 }))
  );

  // Valid create & read (both authenticated and guest read-only)
  await assertSucceeds(
    aliceShorts.doc("short_1").set(buildValidAnimeShortPayload(ALICE_UID))
  );
  await assertSucceeds(unauthShorts.doc("short_1").get());
  await assertSucceeds(unauthShorts.doc("short_1").collection("comments").get());
  await assertFails(
    unauthShorts.doc("short_1").update({
      likedUserIds: ["guest"],
      likesCount: 1,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(unauthShorts.doc("short_1").delete());
  await assertSucceeds(bobShorts.doc("short_1").get());
  await assertSucceeds(bobShorts.get());

  // Bob can toggle his own like and save, but not spoof Alice's UID or edit caption
  await assertSucceeds(
    bobShorts.doc("short_1").update({
      likedUserIds: [BOB_UID],
      likesCount: 1,
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertSucceeds(
    bobShorts.doc("short_1").update({
      savedUserIds: [BOB_UID],
      savesCount: 1,
      updatedAt: new Date(Date.now() - 150),
    })
  );
  await assertFails(
    bobShorts.doc("short_1").update({
      likedUserIds: [BOB_UID, ALICE_UID],
      likesCount: 2,
      updatedAt: new Date(Date.now() - 100),
    })
  );
  await assertFails(
    bobShorts.doc("short_1").update({
      caption: "Hacked caption",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Bob can post a comment atomically updating commentsCount
  const now = new Date(Date.now() - 100);
  const batch = bobDb.batch();
  const commentRef = bobShorts.doc("short_1").collection("comments").doc("c_1");
  batch.set(commentRef, {
    userId: BOB_UID,
    authorName: "Bob",
    authorAvatarKey: "shinobi",
    shortId: "short_1",
    text: "¡Qué buena escena!",
    spoiler: false,
    createdAt: now,
    updatedAt: now,
  });
  batch.update(bobShorts.doc("short_1"), {
    commentsCount: 1,
    lastCommentId: "c_1",
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Cannot delete another user's comment or short
  await assertFails(aliceShorts.doc("short_1").collection("comments").doc("c_1").delete());
  await assertFails(bobShorts.doc("short_1").delete());

  // Owner can delete own comment and own short
  await assertSucceeds(bobShorts.doc("short_1").collection("comments").doc("c_1").delete());
  await assertSucceeds(aliceShorts.doc("short_1").delete());
});



