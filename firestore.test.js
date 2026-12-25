const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_user_1";
const BOB_UID = "bob_user_2";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validConfigPayload(uid, ts) {
  return {
    userId: uid,
    displayName: "Aarav",
    autoReplyEnabled: true,
    approvalMode: "REVIEW_FIRST",
    preferredLanguage: "HINGLISH",
    tone: "FRIENDLY",
    cooldownSeconds: 30,
    killSwitchActive: false,
    overlayEnabled: true,
    accessibilityConsentGranted: false,
    screenshotConsentGranted: false,
    allowedContacts: ["Priya"],
    allowedKeywords: ["meeting"],
    createdAt: ts,
    updatedAt: ts,
  };
}

function validRulePayload(uid, ts) {
  return {
    userId: uid,
    ruleType: "CONTACT",
    value: "Priya",
    customPersona: "Warm Hinglish friend",
    enabled: true,
    createdAt: ts,
    updatedAt: ts,
  };
}

function validLogPayload(uid, ts, status = "PENDING_APPROVAL") {
  return {
    userId: uid,
    sourceApp: "WhatsApp",
    contactName: "Priya",
    incomingMessage: "Kal chai pe milte hain?",
    suggestedReplies: ["Haan bilkul! 5 baje chalega?", "Sure, let's meet tomorrow!"],
    selectedReply: "",
    language: "HINGLISH",
    status,
    hasScreenshot: false,
    modelUsed: "gemini-4-hydrogen",
    confidence: 0.92,
    reasoning: "Casual invitation detected; friendly Hinglish match.",
    createdAt: ts,
    updatedAt: ts,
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

test("Unauthenticated users are denied on all Maya collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  const ts = new Date(Date.now() - 2000);
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).set(validConfigPayload(ALICE_UID, ts))
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("rules").get()
  );
  await assertFails(
    unauth.collection("users").doc(ALICE_UID).collection("replyLogs").get()
  );
});

test("Owner can create and partially update UserConfig while rejecting tampered fields", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set(validConfigPayload(ALICE_UID, created))
  );

  // Partial update preserves createdAt and userId
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).update({
      killSwitchActive: true,
      cooldownSeconds: 60,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Future timestamp rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Shadow field rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Mutating createdAt rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Out-of-bounds cooldown rejected
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      cooldownSeconds: 1,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Owner can CRUD allowlist rules and list subcollection safely", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 5000);

  // Listing empty subcollection succeeds for owner, fails for other user
  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("rules").get()
  );
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("rules").get()
  );

  const ruleRef = alice.collection("users").doc(ALICE_UID).collection("rules").doc("rule_1");
  await assertSucceeds(ruleRef.set(validRulePayload(ALICE_UID, ts)));

  // Reject `@DocumentId` id field in write payload
  await assertFails(
    alice.collection("users").doc(ALICE_UID).collection("rules").doc("rule_2").set({
      ...validRulePayload(ALICE_UID, ts),
      id: "rule_2",
    })
  );

  // Partial toggle update succeeds
  await assertSucceeds(
    ruleRef.update({ enabled: false, updatedAt: new Date(Date.now() - 1000) })
  );

  // Cross-user read/update/delete denied
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("rules").doc("rule_1").get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("rules").doc("rule_1").update({
      enabled: true,
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("rules").doc("rule_1").delete());

  await assertSucceeds(ruleRef.delete());
});

test("ReplyLogs enforce owner isolation and terminal SENT state lock", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = new Date(Date.now() - 8000);

  const logRef = alice.collection("users").doc(ALICE_UID).collection("replyLogs").doc("log_1");
  await assertSucceeds(logRef.set(validLogPayload(ALICE_UID, ts)));

  // Approve and mark SENT
  await assertSucceeds(
    logRef.update({
      selectedReply: "Haan bilkul! 5 baje chalega?",
      status: "SENT",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Terminal SENT state cannot be overwritten
  await assertFails(
    logRef.update({
      status: "DISMISSED",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user access denied
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("replyLogs").get());
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("replyLogs").doc("log_1").get());

  // Cross-user creation spoofing userId denied
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("replyLogs").doc("log_evil").set(
      validLogPayload(ALICE_UID, ts)
    )
  );
});
