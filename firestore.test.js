const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const AMA_UID = "ama_accra_001";
const KOFI_UID = "kofi_accra_002";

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

function baseUserPayload(uid) {
  const now = new Date(Date.now() - 2000);
  return {
    userId: uid,
    phoneVerified: false,
    ageConfirmed: false,
    underageBlocked: false,
    selfieStatus: "NOT_SUBMITTED",
    profileLocked: false,
    lifetimeResetUsed: false,
    suspended: false,
    wizardStep: 0,
    createdAt: now,
    updatedAt: now,
  };
}

test("Unauthenticated users cannot read or write any MatchLock collection", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("users").doc(AMA_UID).get());
  await assertFails(
    unauth.collection("users").doc(AMA_UID).set(baseUserPayload(AMA_UID))
  );
  await assertFails(unauth.collection("reports").get());
});

test("User account: owner create, verification, wizard, profile lock, and one lifetime reset succeed; cross-user & ghost fields fail", async () => {
  const amaDb = testEnv.authenticatedContext(AMA_UID).firestore();
  const kofiDb = testEnv.authenticatedContext(KOFI_UID).firestore();
  const amaRef = amaDb.collection("users").doc(AMA_UID);

  // Create initial account
  await assertSucceeds(amaRef.set(baseUserPayload(AMA_UID)));

  // Cross-user PII read/write denied
  await assertFails(kofiDb.collection("users").doc(AMA_UID).get());
  await assertFails(
    kofiDb.collection("users").doc(AMA_UID).update({
      phoneVerified: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Phone + 18+ verification update
  await assertSucceeds(
    amaRef.update({
      phoneNumber: "+233244123456",
      phoneVerified: true,
      ageConfirmed: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Selfie verification
  await assertSucceeds(
    amaRef.update({
      selfieStatus: "APPROVED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Wizard draft + lock profile
  await assertSucceeds(
    amaRef.update({
      wizardStep: 7,
      displayName: "Ama",
      age: 26,
      gender: "WOMAN",
      interestedIn: "MAN",
      neighborhood: "East Legon, Accra",
      faithPractice: "Christian — practicing",
      faithHardFilter: true,
      childrenView: "Definitely wants children",
      childrenHardFilter: true,
      familyInvolvement: "Warm & balanced boundaries",
      fiveYearGoal: "Growing in finance & building a peaceful home",
      lifestyleRhythm: "Small circle dinners & Sunday church",
      habits: "No smoking, rare social drink",
      relationshipExpectation: "Marriage-minded, intentional",
      dealbreaker: "Dishonesty or disrespect toward family",
      bodyTypeText: "Average / Medium",
      priorityTopics: ["Faith", "Children"],
      cohortName: "Accra Pilot Cohort",
      cohortWaitlisted: false,
      profileLocked: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Locked profile answers cannot be mutated directly
  await assertFails(
    amaRef.update({
      displayName: "Ama Edited",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  // Future timestamp rejected
  await assertFails(
    amaRef.update({
      cohortWaitlisted: true,
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // One lifetime reset succeeds once
  await assertSucceeds(
    amaRef.update({
      profileLocked: false,
      lifetimeResetUsed: true,
      wizardStep: 0,
      selfieStatus: "APPROVED",
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // Cannot un-use lifetimeResetUsed
  await assertFails(
    amaRef.update({
      lifetimeResetUsed: false,
      updatedAt: new Date(Date.now() - 50),
    })
  );
});

test("Underage exclusion is permanent and blocks subsequent verification", async () => {
  const amaDb = testEnv.authenticatedContext(AMA_UID).firestore();
  const amaRef = amaDb.collection("users").doc(AMA_UID);
  await assertSucceeds(amaRef.set(baseUserPayload(AMA_UID)));

  await assertSucceeds(
    amaRef.update({
      phoneNumber: "+233501112233",
      ageConfirmed: false,
      underageBlocked: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(
    amaRef.update({
      underageBlocked: false,
      ageConfirmed: true,
      phoneVerified: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Curated batch profiles: owner list/create/decision succeed; re-deciding or cross-user access fails", async () => {
  const amaDb = testEnv.authenticatedContext(AMA_UID).firestore();
  const kofiDb = testEnv.authenticatedContext(KOFI_UID).firestore();
  const batchCol = amaDb.collection("users").doc(AMA_UID).collection("batchProfiles");
  const now = new Date(Date.now() - 2000);

  // Empty subcollection list succeeds
  await assertSucceeds(batchCol.get());

  await assertSucceeds(
    batchCol.doc("cand_kwame").set({
      userId: AMA_UID,
      candidateCode: "kwame_east_legon",
      displayName: "Kwame",
      age: 29,
      gender: "MAN",
      neighborhood: "Cantonments, Accra",
      faithPractice: "Christian — practicing",
      childrenView: "Definitely wants children",
      familyInvolvement: "Warm & balanced boundaries",
      fiveYearGoal: "Scaling clean energy work in Accra",
      lifestyleRhythm: "Early morning runs & quiet dinners",
      habits: "No smoking, no alcohol",
      relationshipExpectation: "Marriage-minded, intentional",
      bodyTypeText: "Athletic / Active",
      fitReason: "Shared faith priority, alignment on children, and Accra career roots.",
      compatibilityScore: 94,
      batchCycle: "Cycle 1 · Accra",
      decision: "PENDING",
      reciprocates: true,
      portraitKey: "kwame",
      sharedGround: "You both put faith first, want children, and prefer unhurried family life.",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Cross-user read denied
  await assertFails(
    kofiDb.collection("users").doc(AMA_UID).collection("batchProfiles").get()
  );

  // Express interest once
  await assertSucceeds(
    batchCol.doc("cand_kwame").update({
      decision: "INTERESTED",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot reverse a decision once made
  await assertFails(
    batchCol.doc("cand_kwame").update({
      decision: "PASSED",
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Matches & chat: message create/delete works; closed match locks permanently", async () => {
  const amaDb = testEnv.authenticatedContext(AMA_UID).firestore();
  const matchRef = amaDb.collection("users").doc(AMA_UID).collection("matches").doc("match_kwame");
  const msgRef = matchRef.collection("messages").doc("msg_1");
  const now = new Date(Date.now() - 2000);

  await assertSucceeds(
    matchRef.set({
      userId: AMA_UID,
      candidateCode: "kwame_east_legon",
      displayName: "Kwame",
      age: 29,
      neighborhood: "Cantonments, Accra",
      portraitKey: "kwame",
      compatibilityScore: 94,
      sharedGround: "You both put faith first, want children, and value calm honesty.",
      status: "ACTIVE",
      contactSharedByMe: false,
      revealSeen: false,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    msgRef.set({
      userId: AMA_UID,
      matchId: "match_kwame",
      senderRole: "ME",
      body: "Akwaaba Kwame! Saw we both value Sunday family dinners.",
      createdAt: new Date(Date.now() - 1000),
    })
  );

  // Messages are immutable
  await assertFails(msgRef.update({ body: "Edited" }));

  // Delete message & close match cleanly
  await assertSucceeds(msgRef.delete());
  await assertSucceeds(
    matchRef.update({
      status: "CLOSED",
      contactSharedByMe: false,
      closureTipMessage: "Wishing you peace and wisdom ahead.",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Closed match cannot be updated afterward
  await assertFails(
    matchRef.update({
      status: "ACTIVE",
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Reports: filtered own query succeeds; unfiltered query and tampering fail", async () => {
  const amaDb = testEnv.authenticatedContext(AMA_UID).firestore();
  const kofiDb = testEnv.authenticatedContext(KOFI_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    amaDb.collection("reports").doc("rep_1").set({
      reporterUid: AMA_UID,
      targetCode: "cand_bad",
      targetDisplayName: "Profile",
      surface: "BATCH_PROFILE",
      category: "THREATS_OR_INTIMIDATION",
      details: "Threatening tone",
      zeroToleranceTriggered: true,
      moderationStatus: "AUTO_SUSPENDED_PENDING_REVIEW",
      createdAt: now,
    })
  );

  // Filtered query matches rule
  await assertSucceeds(
    amaDb.collection("reports").where("reporterUid", "==", AMA_UID).get()
  );

  // Unfiltered query rejected
  await assertFails(amaDb.collection("reports").get());

  // Cross-user read & update rejected
  await assertFails(kofiDb.collection("reports").doc("rep_1").get());
  await assertFails(amaDb.collection("reports").doc("rep_1").delete());
});
