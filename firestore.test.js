const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const BUYER_UID = "buyer_alice_123";
const SELLER_UID = "seller_raj_456";
const OTHER_SELLER_UID = "seller_vikram_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msOffset = 5000) {
  return new Date(Date.now() - msOffset);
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

test("Unauthenticated user: denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(BUYER_UID).get());
  await assertFails(unauthDb.collection("shops").where("active", "==", true).get());
  await assertFails(unauthDb.collection("products").where("available", "==", true).get());
  await assertFails(
    unauthDb.collection("shops").doc(SELLER_UID).set({
      ownerId: SELLER_UID,
      ownerName: "Raj",
      shopName: "Raj Store",
      shopAddress: "MG Road",
      mainCategory: "Groceries",
      latitude: 28.6139,
      longitude: 77.209,
      activePlan: "FREE_TRIAL",
      active: true,
      createdAt: pastDate(),
      updatedAt: pastDate(),
    })
  );
});

test("User profiles: owner create/update succeeds; cross-user and ghost fields fail", async () => {
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    buyerDb.collection("users").doc(BUYER_UID).set({
      userId: BUYER_UID,
      role: "BUYER",
      displayName: "Alice",
      email: "alice@example.com",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    buyerDb.collection("users").doc(BUYER_UID).update({
      displayName: "Alice Sharma",
      updatedAt: pastDate(1000),
    })
  );

  // Cross-user access denied
  await assertFails(sellerDb.collection("users").doc(BUYER_UID).get());
  await assertFails(
    sellerDb.collection("users").doc(BUYER_UID).update({ role: "SELLER", updatedAt: pastDate(500) })
  );

  // Ghost field & future timestamp rejected
  await assertFails(
    sellerDb.collection("users").doc(SELLER_UID).set({
      userId: SELLER_UID,
      role: "SELLER",
      displayName: "Raj",
      isAdmin: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    sellerDb.collection("users").doc(SELLER_UID).set({
      userId: SELLER_UID,
      role: "SELLER",
      displayName: "Raj",
      createdAt: new Date(Date.now() + 60000),
      updatedAt: ts,
    })
  );
});

test("Buyer private search history: buyer reads/writes own; sellers completely blocked", async () => {
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();

  await assertSucceeds(
    buyerDb.collection("users").doc(BUYER_UID).collection("search_history").doc("search_1").set({
      userId: BUYER_UID,
      queryText: "fresh Alphonso mangoes",
      category: "Groceries",
      searchType: "PHOTO",
      radiusKm: 5,
      createdAt: pastDate(),
    })
  );

  await assertSucceeds(
    buyerDb.collection("users").doc(BUYER_UID).collection("search_history").get()
  );

  // Seller cannot read or list customer's personal search info
  await assertFails(
    sellerDb.collection("users").doc(BUYER_UID).collection("search_history").get()
  );
  await assertFails(
    sellerDb.collection("users").doc(BUYER_UID).collection("search_history").doc("search_1").get()
  );
});

test("Seller subscriptions: owner manages 4 plans; other users blocked", async () => {
  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_SELLER_UID).firestore();
  const ts = pastDate(10000);

  await assertSucceeds(
    sellerDb.collection("users").doc(SELLER_UID).collection("subscriptions").doc("sub_current").set({
      userId: SELLER_UID,
      planId: "MONTHLY_99",
      planName: "Starter Monthly",
      priceInr: 99,
      durationLabel: "1 month",
      status: "ACTIVE",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    sellerDb.collection("users").doc(SELLER_UID).collection("subscriptions").doc("sub_current").update({
      planId: "LIFETIME_5999",
      planName: "Lifetime Founder",
      priceInr: 5999,
      durationLabel: "Lifetime",
      updatedAt: pastDate(1000),
    })
  );

  await assertFails(
    otherDb.collection("users").doc(SELLER_UID).collection("subscriptions").get()
  );
});

test("Shops, ratings, and anonymous owner-only shop stats", async () => {
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();
  const otherSellerDb = testEnv.authenticatedContext(OTHER_SELLER_UID).firestore();
  const ts = pastDate(10000);

  // Seller creates shop
  await assertSucceeds(
    sellerDb.collection("shops").doc(SELLER_UID).set({
      ownerId: SELLER_UID,
      ownerName: "Rajesh Verma",
      shopName: "Verma Fresh Mart",
      shopAddress: "14 Market Lane, Sector 12",
      mainCategory: "Groceries",
      latitude: 28.6139,
      longitude: 77.209,
      phone: "+91 9876543210",
      description: "Daily fresh fruits and vegetables",
      activePlan: "MONTHLY_99",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered buyer list succeeds; unfiltered list fails
  await assertSucceeds(buyerDb.collection("shops").where("active", "==", true).get());
  await assertFails(buyerDb.collection("shops").get());

  // Other seller cannot update Raj's shop
  await assertFails(
    otherSellerDb.collection("shops").doc(SELLER_UID).update({
      shopName: "Hijacked Mart",
      updatedAt: pastDate(1000),
    })
  );

  // Buyer can rate Raj's shop; Seller CANNOT rate own shop
  await assertSucceeds(
    buyerDb.collection("shops").doc(SELLER_UID).collection("ratings").doc(BUYER_UID).set({
      shopId: SELLER_UID,
      buyerId: BUYER_UID,
      buyerName: "Alice",
      stars: 5,
      comment: "Great fresh produce and quick service!",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(
    sellerDb.collection("shops").doc(SELLER_UID).collection("ratings").doc(SELLER_UID).set({
      shopId: SELLER_UID,
      buyerId: SELLER_UID,
      buyerName: "Rajesh",
      stars: 5,
      comment: "Self 5 stars",
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    buyerDb.collection("shops").doc(SELLER_UID).collection("ratings").where("shopId", "==", SELLER_UID).get()
  );

  // Buyer logs anonymous impression; ONLY Raj can read his shop stats
  await assertSucceeds(
    buyerDb.collection("shops").doc(SELLER_UID).collection("impressions").doc("imp_1").set({
      shopId: SELLER_UID,
      shopOwnerId: SELLER_UID,
      eventType: "SHOP_VIEW",
      createdAt: pastDate(1000),
    })
  );
  await assertSucceeds(
    sellerDb.collection("shops").doc(SELLER_UID).collection("impressions").where("shopOwnerId", "==", SELLER_UID).get()
  );
  await assertFails(
    otherSellerDb.collection("shops").doc(SELLER_UID).collection("impressions").where("shopOwnerId", "==", SELLER_UID).get()
  );
});

test("Products: seller owns CRUD; competitor seller blocked from single-doc get; buyer queries available", async () => {
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    const ts = pastDate(10000);
    await db.collection("users").doc(BUYER_UID).set({
      userId: BUYER_UID,
      role: "BUYER",
      displayName: "Alice",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(SELLER_UID).set({
      userId: SELLER_UID,
      role: "SELLER",
      displayName: "Raj",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("users").doc(OTHER_SELLER_UID).set({
      userId: OTHER_SELLER_UID,
      role: "SELLER",
      displayName: "Vikram",
      createdAt: ts,
      updatedAt: ts,
    });
    await db.collection("shops").doc(SELLER_UID).set({
      ownerId: SELLER_UID,
      ownerName: "Raj",
      shopName: "Verma Fresh Mart",
      shopAddress: "14 Market Lane",
      mainCategory: "Groceries",
      latitude: 28.6139,
      longitude: 77.209,
      activePlan: "MONTHLY_99",
      active: true,
      createdAt: ts,
      updatedAt: ts,
    });
  });

  const sellerDb = testEnv.authenticatedContext(SELLER_UID).firestore();
  const otherSellerDb = testEnv.authenticatedContext(OTHER_SELLER_UID).firestore();
  const buyerDb = testEnv.authenticatedContext(BUYER_UID).firestore();
  const ts = pastDate(5000);

  await assertSucceeds(
    sellerDb.collection("products").doc("prod_1").set({
      ownerId: SELLER_UID,
      shopId: SELLER_UID,
      shopName: "Verma Fresh Mart",
      shopAddress: "14 Market Lane",
      latitude: 28.6139,
      longitude: 77.209,
      name: "Alphonso Mangoes (1 kg)",
      description: "Sweet Ratnagiri mangoes",
      category: "Groceries",
      priceInr: 320,
      available: true,
      stockLabel: "IN_STOCK",
      photoUrls: ["data:image/jpeg;base64,/9j/4AAQ"],
      tags: ["mango", "fruit", "alphonso"],
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Seller updates own product price & availability
  await assertSucceeds(
    sellerDb.collection("products").doc("prod_1").update({
      priceInr: 299,
      stockLabel: "LIMITED",
      updatedAt: pastDate(1000),
    })
  );

  // Seller queries own products; Buyer queries available products; Unfiltered fails
  await assertSucceeds(sellerDb.collection("products").where("ownerId", "==", SELLER_UID).get());
  await assertSucceeds(buyerDb.collection("products").where("available", "==", true).get());
  await assertFails(buyerDb.collection("products").get());

  // Buyer can get product doc; Competitor seller CANNOT get Raj's product price doc
  await assertSucceeds(buyerDb.collection("products").doc("prod_1").get());
  await assertFails(otherSellerDb.collection("products").doc("prod_1").get());
});
