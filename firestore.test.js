const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_creator_01";
const BOB_UID = "bob_creator_02";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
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

const past = (ms = 5000) => new Date(Date.now() - ms);
const future = () => new Date(Date.now() + 60000);

test("Unauthenticated user cannot read or write any NOVA collection", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/tasks`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/workflows`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/jobs`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/chatMessages`).get());
  await assertFails(db.collection(`users/${ALICE_UID}/integrations`).get());
  await assertFails(
    db.doc(`users/${ALICE_UID}/projects/proj_1`).set({
      userId: ALICE_UID,
      title: "Blocked",
      description: "",
      category: "VIDEO",
      status: "ACTIVE",
      progress: 0,
      tags: [],
      createdAt: past(),
      updatedAt: past(),
    })
  );
});

test("Cross-user isolation blocks Bob from accessing Alice's workspace", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const adminDb = ctx.firestore();
    await adminDb.doc(`users/${ALICE_UID}/projects/proj_a`).set({
      userId: ALICE_UID,
      title: "Alice Video Series",
      description: "Episode 1-4 outline",
      category: "YOUTUBE",
      status: "ACTIVE",
      progress: 40,
      tags: ["shorts", "phase1"],
      createdAt: past(10000),
      updatedAt: past(10000),
    });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.doc(`users/${ALICE_UID}/projects/proj_a`).get());
  await assertFails(bobDb.collection(`users/${ALICE_UID}/projects`).get());
  await assertFails(
    bobDb.doc(`users/${ALICE_UID}/projects/proj_a`).update({
      title: "Hijacked",
      updatedAt: past(),
    })
  );
  await assertFails(bobDb.doc(`users/${ALICE_UID}/projects/proj_a`).delete());
});

test("Projects: owner create, list, partial update, archive, and delete succeed; bad payloads fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref = aliceDb.doc(`users/${ALICE_UID}/projects/proj_01`);

  await assertSucceeds(
    ref.set({
      userId: ALICE_UID,
      title: "NOVA Launch Film",
      description: "Storyboard and scripting sprint",
      category: "VIDEO",
      status: "ACTIVE",
      progress: 25,
      tags: ["launch", "4k"],
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );

  await assertSucceeds(aliceDb.collection(`users/${ALICE_UID}/projects`).get());

  await assertSucceeds(
    ref.update({
      title: "NOVA Launch Film v2",
      status: "ARCHIVED",
      progress: 100,
      updatedAt: past(1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    ref.update({
      createdAt: past(500),
      updatedAt: past(500),
    })
  );

  // Reject @DocumentId `id` field leaking into create payload
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_02`).set({
      id: "proj_02",
      userId: ALICE_UID,
      title: "Bad ID Field",
      description: "",
      category: "APP_DEV",
      status: "ACTIVE",
      progress: 0,
      tags: [],
      createdAt: past(),
      updatedAt: past(),
    })
  );

  // Reject future timestamp & out-of-bounds progress
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/projects/proj_03`).set({
      userId: ALICE_UID,
      title: "Future Time",
      description: "",
      category: "VIDEO",
      status: "ACTIVE",
      progress: 101,
      tags: [],
      createdAt: future(),
      updatedAt: future(),
    })
  );

  await assertSucceeds(ref.delete());
});

test("Tasks, Workflows, Jobs, ChatMessages, and Integrations enforce schema and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();

  // Task
  const taskRef = aliceDb.doc(`users/${ALICE_UID}/tasks/task_01`);
  await assertSucceeds(
    taskRef.set({
      userId: ALICE_UID,
      projectId: "proj_01",
      title: "Finalize hook script",
      priority: "HIGH",
      status: "PENDING",
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );
  await assertSucceeds(taskRef.update({ status: "COMPLETED", updatedAt: past(1000) }));

  // Workflow (demoMode immutable)
  const wfRef = aliceDb.doc(`users/${ALICE_UID}/workflows/wf_demo_01`);
  await assertSucceeds(
    wfRef.set({
      userId: ALICE_UID,
      name: "Script to Shotlist",
      description: "Demo workflow converting video ideas into beats",
      category: "VIDEO",
      status: "READY",
      demoMode: true,
      runCount: 0,
      lastRunLabel: "Never run",
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );
  await assertSucceeds(
    wfRef.update({ status: "READY", runCount: 1, lastRunLabel: "Just now (Demo)", updatedAt: past(1000) })
  );
  await assertFails(
    wfRef.update({ demoMode: false, updatedAt: past(500) })
  );

  // Job
  const jobRef = aliceDb.doc(`users/${ALICE_UID}/jobs/job_01`);
  await assertSucceeds(
    jobRef.set({
      userId: ALICE_UID,
      title: "Demo Run: Script to Shotlist",
      source: "AUTOMATION",
      status: "COMPLETED",
      summary: "Simulated 6 scenes in Phase 1 demo mode.",
      projectId: "",
      durationMs: 1420,
      demoRun: true,
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );

  // ChatMessage action confirmation transition
  const msgRef = aliceDb.doc(`users/${ALICE_UID}/chatMessages/msg_01`);
  await assertSucceeds(
    msgRef.set({
      userId: ALICE_UID,
      role: "ASSISTANT",
      content: "I can create a new YouTube planning project.",
      projectId: "",
      projectName: "",
      suggestedActionType: "CREATE_PROJECT",
      suggestedActionTitle: "YouTube Q1 Series",
      suggestedActionDetail: "4-episode production pipeline",
      actionStatus: "PENDING_CONFIRM",
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );
  await assertSucceeds(msgRef.update({ actionStatus: "CONFIRMED", updatedAt: past(1000) }));
  // Cannot mutate content or revert terminal state
  await assertFails(msgRef.update({ actionStatus: "DISMISSED", updatedAt: past(500) }));
  await assertFails(msgRef.update({ content: "Tampered", updatedAt: past(500) }));

  // Integration (provider immutable, no secret key field allowed)
  const intRef = aliceDb.doc(`users/${ALICE_UID}/integrations/openai`);
  await assertSucceeds(
    intRef.set({
      userId: ALICE_UID,
      provider: "OPENAI",
      displayName: "OpenAI",
      status: "DISCONNECTED",
      endpointHint: "",
      statusMessage: "Awaiting server-side Phase 2 configuration.",
      createdAt: past(10000),
      updatedAt: past(10000),
    })
  );
  await assertFails(
    aliceDb.doc(`users/${ALICE_UID}/integrations/n8n`).set({
      userId: ALICE_UID,
      provider: "N8N",
      displayName: "n8n",
      status: "DISCONNECTED",
      endpointHint: "",
      statusMessage: "",
      apiKey: "should_be_rejected",
      createdAt: past(),
      updatedAt: past(),
    })
  );
  await assertSucceeds(
    intRef.update({
      status: "ERROR",
      endpointHint: "https://api.openai.com",
      statusMessage: "Server-side secret not yet provisioned.",
      updatedAt: past(1000),
    })
  );
});
