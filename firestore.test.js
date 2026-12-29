const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_guru_01";
const BOB_UID = "bob_guru_02";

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

test("Unauthenticated user cannot read or write user profile or exams", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const past = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("exams").get()
  );
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "guru@sekolah.sch.id",
      displayName: "Bu Alice",
      defaultKkm: 75,
      createdAt: past,
      updatedAt: past,
    })
  );
});

test("Authenticated owner can create and partially update profile; blocks extra keys and future timestamps", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@sekolah.sch.id",
      displayName: "Bu Alice, S.Pd.",
      teacherName: "Alice",
      schoolName: "SMPN 1 Nusantara",
      defaultKkm: 75,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserves createdAt and userId
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      schoolName: "SMPN 2 Nusantara",
      defaultKkm: 80,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Cannot list all user profiles (PII protection)
  await assertFails(aliceDb.collection("users").get());

  // Cannot tamper createdAt
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cannot inject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(BOB_UID).set({
      userId: BOB_UID,
      email: "bob@sekolah.sch.id",
      displayName: "Pak Bob",
      defaultKkm: 75,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Cannot inject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});

test("Cross-user isolation blocks Bob from reading or modifying Alice's exams, keys, and results", async () => {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (context) => {
    const db = context.firestore();
    await db.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      email: "alice@sekolah.sch.id",
      displayName: "Bu Alice",
      defaultKkm: 75,
      createdAt: past,
      updatedAt: past,
    });
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("exams")
      .doc("exam_1")
      .set({
        userId: ALICE_UID,
        title: "UH Matematika 8A",
        subject: "Matematika",
        kkm: 75,
        createdAt: past,
        updatedAt: past,
      });
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("exams").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("exams")
      .doc("exam_1")
      .update({ title: "Hijacked", updatedAt: new Date(Date.now() - 1000) })
  );
});

test("Owner can sync exams, answer keys, and student results with native details list", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const past = new Date(Date.now() - 5000);
  const examRef = aliceDb
    .collection("users")
    .doc(ALICE_UID)
    .collection("exams")
    .doc("exam_1");

  await assertSucceeds(
    examRef.set({
      userId: ALICE_UID,
      title: "UH Matematika 8A",
      subject: "Matematika",
      kkm: 75,
      createdAt: past,
      updatedAt: past,
    })
  );

  // List empty or populated subcollection succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("exams").get()
  );

  // Answer key create + invalid type denied
  await assertSucceeds(
    examRef.collection("keys").doc("key_1").set({
      userId: ALICE_UID,
      examId: "exam_1",
      number: 1,
      type: "ESAI",
      keyOrRubric: "Rumus benar 10, hasil akhir 20",
      weight: 20,
      topic: "Pythagoras",
      createdAt: past,
      updatedAt: past,
    })
  );

  await assertFails(
    examRef.collection("keys").doc("key_bad").set({
      userId: ALICE_UID,
      examId: "exam_1",
      number: 2,
      type: "INVALID",
      keyOrRubric: "A",
      weight: 10,
      topic: "Umum",
      createdAt: past,
      updatedAt: past,
    })
  );

  // Student result create with native details list
  await assertSucceeds(
    examRef.collection("results").doc("res_1").set({
      userId: ALICE_UID,
      examId: "exam_1",
      studentName: "Raka Pratama",
      attendanceNumber: "12",
      finalScore: 85.0,
      masteryStatus: "Tuntas",
      details: [
        {
          no: 1,
          jawabanSiswa: "10 cm",
          status: "Benar",
          skorDidapat: 20.0,
          perluReviewGuru: false,
          catatan: "Langkah lengkap",
        },
      ],
      reportNarrative: "Ananda Raka menguasai materi Pythagoras dengan baik.",
      parentWaMessage: "Selamat pagi Bapak/Ibu wali murid Raka...",
      needsReviewCount: 0,
      gradedAtMs: Date.now() - 1000,
      createdAt: past,
      updatedAt: past,
    })
  );

  // Reject extra id field inside payload
  await assertFails(
    examRef.collection("results").doc("res_bad").set({
      id: "res_bad",
      userId: ALICE_UID,
      examId: "exam_1",
      studentName: "Extra ID",
      attendanceNumber: "1",
      finalScore: 70,
      masteryStatus: "Perlu Bimbingan",
      details: [],
      reportNarrative: "",
      parentWaMessage: "",
      needsReviewCount: 0,
      gradedAtMs: Date.now() - 1000,
      createdAt: past,
      updatedAt: past,
    })
  );
});
