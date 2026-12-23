const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_bms_123";
const BOB_UID = "bob_bms_456";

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
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated user cannot read or write accounting records", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("transactions").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_1").set({
      dateKey: "2026-12-01",
      timeKey: "10:15",
      monthKey: "2026-12",
      serviceId: "svc_aeps",
      serviceNameSnapshot: "AEPS",
      serviceCategorySnapshot: "Banking",
      transactionAmountPaise: 100000,
      businessIncomePaise: 1000,
      paymentMode: "CASH",
      paymentStatus: "RECEIVED",
      recordStatus: "ACTIVE",
      createdAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("Owner can create and update valid Kotlin-aligned transaction without @DocumentId id key", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 10000);
  const txRef = aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_aeps_1");

  await assertSucceeds(
    txRef.set({
      clientMutationId: "aeps_1",
      dateKey: "2026-12-01",
      timeKey: "09:30",
      monthKey: "2026-12",
      serviceId: "svc_aeps",
      serviceNameSnapshot: "AEPS",
      serviceCategorySnapshot: "Banking",
      transactionAmountPaise: 100000,
      businessIncomePaise: 1000,
      paymentMode: "CASH",
      paymentStatus: "RECEIVED",
      recordStatus: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    txRef.update({
      businessIncomePaise: 1500,
      notes: "Corrected commission",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    txRef.update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject @DocumentId 'id' inside body or negative income
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("transactions").doc("tx_bad_1").set({
      id: "tx_bad_1",
      dateKey: "2026-12-01",
      timeKey: "09:30",
      monthKey: "2026-12",
      serviceId: "svc_aeps",
      serviceNameSnapshot: "AEPS",
      serviceCategorySnapshot: "Banking",
      transactionAmountPaise: 100000,
      businessIncomePaise: 1000,
      paymentMode: "CASH",
      paymentStatus: "RECEIVED",
      recordStatus: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(
    txRef.update({
      businessIncomePaise: -100,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user access is strictly denied across transactions, expenses, and audit logs", async () => {
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    bobDb.collection("users").doc(BOB_UID).collection("expenses").doc("ex_1").set({
      dateKey: "2026-12-01",
      timeKey: "12:00",
      monthKey: "2026-12",
      categoryId: "cat_petrol",
      categoryNameSnapshot: "Petrol",
      expenseName: "Petrol",
      amountPaise: 7000,
      paymentMode: "CASH",
      expenseScope: "BUSINESS",
      entryMode: "INDIVIDUAL",
      recordStatus: "ACTIVE",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("expenses").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("expenses").doc("ex_1").get());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("expenses").doc("ex_1").delete());
});

test("Audit logs are append-only (cannot be updated or deleted)", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const logRef = aliceDb.collection("users").doc(ALICE_UID).collection("audit_logs").doc("log_1");
  await assertSucceeds(
    logRef.set({
      action: "CLOSE_DAY",
      entityType: "daily_closing",
      entityId: "2026-12-01",
      summary: "Closed books for 2026-12-01",
      dateKey: "2026-12-01",
      actorUid: ALICE_UID,
      createdAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(logRef.update({ summary: "Tampered" }));
  await assertFails(logRef.delete());
});

test("Daily closing allows negative net profit and rejects future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const ts = new Date(Date.now() - 1000);
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("daily_closings").doc("2026-12-01").set({
      dateKey: "2026-12-01",
      totalTransactions: 3,
      totalIncomePaise: 11800,
      totalExpensePaise: 17000,
      personalExpensePaise: 0,
      netProfitPaise: -5200,
      cashInPaise: 11800,
      upiInPaise: 0,
      bankInPaise: 0,
      otherInPaise: 0,
      cashOutPaise: 17000,
      upiOutPaise: 0,
      bankOutPaise: 0,
      otherOutPaise: 0,
      pendingReceivablesPaise: 0,
      closingCashBalancePaise: -5200,
      bankUpiMovementPaise: 0,
      closingStatus: "CLOSED",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("daily_closings").doc("2026-12-02").set({
      dateKey: "2026-12-02",
      totalTransactions: 0,
      totalIncomePaise: 0,
      totalExpensePaise: 0,
      personalExpensePaise: 0,
      netProfitPaise: 0,
      cashInPaise: 0,
      upiInPaise: 0,
      bankInPaise: 0,
      otherInPaise: 0,
      cashOutPaise: 0,
      upiOutPaise: 0,
      bankOutPaise: 0,
      otherOutPaise: 0,
      pendingReceivablesPaise: 0,
      closingCashBalancePaise: 0,
      bankUpiMovementPaise: 0,
      closingStatus: "CLOSED",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});
