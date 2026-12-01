const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_reader_01";
const BOB_UID = "bob_reader_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function validBookPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 5000);
  return {
    userId: uid,
    title: "Dế Mèn Phiêu Lưu Ký",
    author: "Tô Hoài",
    format: "EPUB",
    fileName: "de_men_phieu_luu_ky.epub",
    fileHash: "abc123def4567890",
    fileSizeBytes: 512000,
    totalUnits: 10,
    currentUnitIndex: 0,
    scrollOffset: 0,
    progressPercent: 0.0,
    favorite: false,
    lastReadAt: now,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validBookmarkPayload(uid, bookId, overrides = {}) {
  const now = new Date(Date.now() - 3000);
  return {
    userId: uid,
    bookId,
    unitIndex: 2,
    unitTitle: "Chương 3: Thoát khỏi hang kiến",
    excerpt: "Tôi bước ra khỏi cửa hang khi nắng sớm vừa lên...",
    note: "Đoạn văn rất hay",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validPrefsPayload(uid, overrides = {}) {
  const now = new Date(Date.now() - 3000);
  return {
    userId: uid,
    themeMode: "WARM_PAPER",
    fontFamily: "LITERATA",
    fontSizeSp: 18,
    lineHeightPercent: 165,
    horizontalMarginDp: 20,
    warmFilterPercent: 10,
    createdAt: now,
    updatedAt: now,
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

test("Unauthenticated user cannot read or write books, bookmarks, or preferences", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).collection("books").get()
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("books")
      .doc("book_1")
      .set(validBookPayload(ALICE_UID))
  );
  await assertFails(
    unauthDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("reader")
      .set(validPrefsPayload(ALICE_UID))
  );
});

test("Owner can create, list, update progress/favorite/metadata, and delete book", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const booksRef = aliceDb.collection("users").doc(ALICE_UID).collection("books");
  const bookRef = booksRef.doc("book_demen");

  await assertSucceeds(bookRef.set(validBookPayload(ALICE_UID)));
  await assertSucceeds(booksRef.get());
  await assertSucceeds(bookRef.get());

  // Action 1: Reading progress update
  await assertSucceeds(
    bookRef.update({
      currentUnitIndex: 3,
      scrollOffset: 420,
      progressPercent: 35.5,
      lastReadAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Action 2: Toggle favorite
  await assertSucceeds(
    bookRef.update({
      favorite: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Action 3: Rename title / author
  await assertSucceeds(
    bookRef.update({
      title: "Dế Mèn Phiêu Lưu Ký (Bản Đẹp)",
      author: "Nhà văn Tô Hoài",
      updatedAt: new Date(Date.now() - 200),
    })
  );

  await assertSucceeds(bookRef.delete());
});

test("Rejects invalid book payloads, immutable edits, ghost fields, and out-of-range values", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const booksRef = aliceDb.collection("users").doc(ALICE_UID).collection("books");
  const bookRef = booksRef.doc("book_1");

  // Extra @DocumentId 'id' field rejected
  await assertFails(
    booksRef.doc("book_with_id").set(validBookPayload(ALICE_UID, { id: "book_with_id" }))
  );

  // Ghost field rejected
  await assertFails(
    booksRef.doc("book_ghost").set(validBookPayload(ALICE_UID, { isAdmin: true }))
  );

  // Invalid format enum rejected
  await assertFails(
    booksRef.doc("book_bad_fmt").set(validBookPayload(ALICE_UID, { format: "EXE" }))
  );

  // SEVEN_Z, RAR, MOBI, AZW3, and online Drive metadata accepted
  await assertSucceeds(
    booksRef.doc("book_7z").set(validBookPayload(ALICE_UID, { format: "SEVEN_Z", fileName: "truyen.7z" }))
  );
  await assertSucceeds(
    booksRef.doc("book_rar").set(validBookPayload(ALICE_UID, { format: "RAR", fileName: "truyen.rar" }))
  );
  await assertSucceeds(
    booksRef.doc("book_mobi").set(validBookPayload(ALICE_UID, { format: "MOBI", fileName: "truyen.mobi" }))
  );
  await assertSucceeds(
    booksRef.doc("book_azw3").set(validBookPayload(ALICE_UID, { format: "AZW3", fileName: "truyen.azw3" }))
  );
  await assertSucceeds(
    booksRef.doc("book_drive_online").set(
      validBookPayload(ALICE_UID, {
        format: "EPUB",
        fileName: "truyen_online.epub",
        fileHash: "drive_1234567890",
        sourceType: "DRIVE_FILE",
        driveFileId: "1234567890abcdef",
        sourceUrl: "",
        googleDoc: false,
      })
    )
  );
  await assertFails(
    booksRef.doc("book_bad_source").set(
      validBookPayload(ALICE_UID, { sourceType: "TORRENT" })
    )
  );

  // Future timestamp rejected
  await assertFails(
    booksRef
      .doc("book_future")
      .set(validBookPayload(ALICE_UID, { createdAt: new Date(Date.now() + 60000) }))
  );

  await assertSucceeds(bookRef.set(validBookPayload(ALICE_UID)));

  // Immutable createdAt mutation rejected
  await assertFails(
    bookRef.update({
      createdAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );

  // currentUnitIndex >= totalUnits rejected
  await assertFails(
    bookRef.update({
      currentUnitIndex: 10,
      scrollOffset: 0,
      progressPercent: 100.0,
      lastReadAt: new Date(Date.now() - 100),
      updatedAt: new Date(Date.now() - 100),
    })
  );
});

test("Cross-user isolation: Bob cannot read or mutate Alice's books, bookmarks, or preferences", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("books")
      .doc("alice_book")
      .set(validBookPayload(ALICE_UID));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("books")
      .doc("alice_book")
      .collection("bookmarks")
      .doc("bm_1")
      .set(validBookmarkPayload(ALICE_UID, "alice_book"));
    await db
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("reader")
      .set(validPrefsPayload(ALICE_UID));
  });

  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("books").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("books").doc("alice_book").get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("books")
      .doc("alice_book")
      .update({ favorite: true, updatedAt: new Date(Date.now() - 500) })
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("books")
      .doc("alice_book")
      .collection("bookmarks")
      .get()
  );
  await assertFails(
    bobDb
      .collection("users")
      .doc(ALICE_UID)
      .collection("preferences")
      .doc("reader")
      .get()
  );
});

test("Bookmarks enforce parent book existence and allow owner CRUD", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bookRef = aliceDb.collection("users").doc(ALICE_UID).collection("books").doc("book_2");
  const bmRef = bookRef.collection("bookmarks").doc("bm_1");

  // Orphan bookmark without parent book must fail
  await assertFails(bmRef.set(validBookmarkPayload(ALICE_UID, "book_2")));

  await assertSucceeds(bookRef.set(validBookPayload(ALICE_UID)));
  await assertSucceeds(bmRef.set(validBookmarkPayload(ALICE_UID, "book_2")));
  await assertSucceeds(bookRef.collection("bookmarks").get());

  // Update bookmark note
  await assertSucceeds(
    bmRef.update({
      note: "Ghi chú đã cập nhật",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject changing unitIndex on update
  await assertFails(
    bmRef.update({
      unitIndex: 9,
      updatedAt: new Date(Date.now() - 300),
    })
  );

  await assertSucceeds(bmRef.delete());
});

test("Reader preferences enforce doc id 'reader' and valid bounds", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const prefsCol = aliceDb.collection("users").doc(ALICE_UID).collection("preferences");

  // Only 'reader' document ID is allowed
  await assertFails(prefsCol.doc("other").set(validPrefsPayload(ALICE_UID)));

  // Out of bounds font size rejected
  await assertFails(
    prefsCol.doc("reader").set(validPrefsPayload(ALICE_UID, { fontSizeSp: 99 }))
  );

  // Valid create and update
  await assertSucceeds(prefsCol.doc("reader").set(validPrefsPayload(ALICE_UID)));
  await assertSucceeds(
    prefsCol.doc("reader").update({
      themeMode: "NIGHT",
      fontFamily: "LORA",
      fontSizeSp: 20,
      lineHeightPercent: 180,
      horizontalMarginDp: 24,
      warmFilterPercent: 25,
      updatedAt: new Date(Date.now() - 500),
    })
  );
});
