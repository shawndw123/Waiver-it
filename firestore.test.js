const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";

const ADMIN_UID = "admin_uid_1";
const ADMIN_EMAIL = "shawndw123@gmail.com";

const SECOND_ADMIN_UID = "admin_uid_2";
const SECOND_ADMIN_EMAIL = "ops.admin@company.com";

const MEMBER_UID = "member_uid_1";
const MEMBER_EMAIL = "driver.one@gmail.com";

const OTHER_UID = "other_uid_2";
const OTHER_EMAIL = "unassigned@gmail.com";

const SAMPLE_HASH = "a".repeat(64);
const SAMPLE_SALT = "b".repeat(32);

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function verifiedCtx(uid, email) {
  return testEnv.authenticatedContext(uid, {
    email,
    email_verified: true,
  });
}

function unverifiedCtx(uid, email) {
  return testEnv.authenticatedContext(uid, {
    email,
    email_verified: false,
  });
}

const ADMIN_USERNAME = "PrimaryAdmin";
const MEMBER_USERNAME = "DriverOne";

async function seedUserProfile(uid, email, username) {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    await ctx.firestore().collection("userProfiles").doc(uid).set({
      uid,
      email: email.toLowerCase(),
      username,
      usernameLower: username.toLowerCase(),
      createdAt: past,
      updatedAt: past,
    });
  });
}

async function seedBootstrappedEnterprise() {
  const past = new Date(Date.now() - 10000);
  await testEnv.withSecurityRulesDisabled(async (ctx) => {
    const db = ctx.firestore();
    await db.collection("enterprise").doc("status").set({
      configured: true,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("enterprise").doc("admin_security").set({
      accessCodeHash: SAMPLE_HASH,
      accessCodeSalt: SAMPLE_SALT,
      updatedByEmail: ADMIN_EMAIL,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("admins").doc(ADMIN_EMAIL).set({
      email: ADMIN_EMAIL,
      displayName: "Primary Admin",
      primaryAdmin: true,
      addedByEmail: ADMIN_EMAIL,
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("userProfiles").doc(ADMIN_UID).set({
      uid: ADMIN_UID,
      email: ADMIN_EMAIL,
      username: ADMIN_USERNAME,
      usernameLower: ADMIN_USERNAME.toLowerCase(),
      createdAt: past,
      updatedAt: past,
    });
    await db.collection("userProfiles").doc(MEMBER_UID).set({
      uid: MEMBER_UID,
      email: MEMBER_EMAIL,
      username: MEMBER_USERNAME,
      usernameLower: MEMBER_USERNAME.toLowerCase(),
      createdAt: past,
      updatedAt: past,
    });
  });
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

// 1. Unauthenticated & Email Spoofing Security Bounds
test("Unauthenticated and unverified-email users are denied everywhere", async () => {
  await seedBootstrappedEnterprise();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("enterprise").doc("status").get());
  await assertFails(unauthDb.collection("enterprise").doc("admin_security").get());
  await assertFails(unauthDb.collection("admins").get());
  await assertFails(unauthDb.collection("fleets").get());
  await assertFails(unauthDb.collection("vehicles").get());
  await assertFails(unauthDb.collection("waiverItems").get());

  // Spoofed admin email with email_verified: false MUST fail
  const spoofedDb = unverifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  await assertFails(spoofedDb.collection("enterprise").doc("admin_security").get());
  await assertFails(spoofedDb.collection("admins").get());
  await assertFails(spoofedDb.collection("fleets").get());
});

// 2. Atomic First-Run Enterprise Admin Bootstrap
test("First verified user can atomically bootstrap enterprise admin; second attempt is blocked", async () => {
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const now = new Date(Date.now() - 2000);

  // Non-atomic single write to admins without enterprise/status & admin_security fails
  await assertFails(
    adminDb.collection("admins").doc(ADMIN_EMAIL).set({
      email: ADMIN_EMAIL,
      displayName: "Shawn",
      primaryAdmin: true,
      addedByEmail: ADMIN_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Atomic WriteBatch creates status + admin_security + initial admin
  const batch = adminDb.batch();
  batch.set(adminDb.collection("enterprise").doc("status"), {
    configured: true,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(adminDb.collection("enterprise").doc("admin_security"), {
    accessCodeHash: SAMPLE_HASH,
    accessCodeSalt: SAMPLE_SALT,
    updatedByEmail: ADMIN_EMAIL,
    createdAt: now,
    updatedAt: now,
  });
  batch.set(adminDb.collection("admins").doc(ADMIN_EMAIL), {
    email: ADMIN_EMAIL,
    displayName: "Shawn",
    primaryAdmin: true,
    addedByEmail: ADMIN_EMAIL,
    createdAt: now,
    updatedAt: now,
  });
  await assertSucceeds(batch.commit());

  // Once configured, another user CANNOT self-bootstrap as admin
  const otherDb = verifiedCtx(OTHER_UID, OTHER_EMAIL).firestore();
  const hijackBatch = otherDb.batch();
  hijackBatch.set(otherDb.collection("admins").doc(OTHER_EMAIL), {
    email: OTHER_EMAIL,
    primaryAdmin: true,
    addedByEmail: OTHER_EMAIL,
    createdAt: now,
    updatedAt: now,
  });
  await assertFails(hijackBatch.commit());
});

// 3. PII & Admin Security Isolation + Multi-Admin Management & Transfer
test("Non-admins cannot read admin_security or list admins; admins can add/change admins and rotate code", async () => {
  await seedBootstrappedEnterprise();
  const memberDb = verifiedCtx(MEMBER_UID, MEMBER_EMAIL).firestore();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const secondAdminDb = verifiedCtx(SECOND_ADMIN_UID, SECOND_ADMIN_EMAIL).firestore();
  const now = new Date(Date.now() - 2000);

  // Non-admin can read non-PII enterprise/status and check own email path
  await assertSucceeds(memberDb.collection("enterprise").doc("status").get());
  await assertSucceeds(memberDb.collection("admins").doc(MEMBER_EMAIL).get());

  // Non-admin CANNOT read admin_security, CANNOT read another admin doc, CANNOT list admins
  await assertFails(memberDb.collection("enterprise").doc("admin_security").get());
  await assertFails(memberDb.collection("admins").doc(ADMIN_EMAIL).get());
  await assertFails(memberDb.collection("admins").get());

  // Admin CAN read admin_security, rotate admin access code, and add a second admin
  await assertSucceeds(adminDb.collection("enterprise").doc("admin_security").get());
  await assertSucceeds(
    adminDb.collection("enterprise").doc("admin_security").update({
      accessCodeHash: "c".repeat(64),
      accessCodeSalt: "d".repeat(32),
      updatedByEmail: ADMIN_EMAIL,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("admins").doc(SECOND_ADMIN_EMAIL).set({
      email: SECOND_ADMIN_EMAIL,
      displayName: "Ops Admin",
      primaryAdmin: false,
      addedByEmail: ADMIN_EMAIL,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Second admin can now list admins and read admin_security
  await assertSucceeds(secondAdminDb.collection("admins").get());
  await assertSucceeds(secondAdminDb.collection("enterprise").doc("admin_security").get());

  // Admin can transfer/remove previous admin
  await assertSucceeds(secondAdminDb.collection("admins").doc(ADMIN_EMAIL).delete());
  await assertFails(adminDb.collection("admins").get());
});

// 4. Admin-Only All-Fleet Visibility vs Assigned Google Account Isolation
test("Only admins see all fleets; assigned users see only their assigned fleets and vehicles", async () => {
  await seedBootstrappedEnterprise();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const memberDb = verifiedCtx(MEMBER_UID, MEMBER_EMAIL).firestore();
  const otherDb = verifiedCtx(OTHER_UID, OTHER_EMAIL).firestore();
  const now = new Date(Date.now() - 5000);

  // Admin creates two fleets: Fleet A assigned to MEMBER_EMAIL, Fleet B unassigned
  await assertSucceeds(
    adminDb.collection("fleets").doc("fleet_a").set({
      name: "North Logistics",
      nameLower: "north logistics",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [MEMBER_EMAIL],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("fleets").doc("fleet_b").set({
      name: "South Cargo",
      nameLower: "south cargo",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-admin CANNOT create or delete fleets
  await assertFails(
    memberDb.collection("fleets").doc("fleet_c").set({
      name: "Rogue Fleet",
      nameLower: "rogue fleet",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [MEMBER_EMAIL],
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(memberDb.collection("fleets").doc("fleet_a").delete());

  // Admin CAN list ALL fleets without filter
  await assertSucceeds(adminDb.collection("fleets").get());

  // Non-admin CANNOT list ALL fleets without filter
  await assertFails(memberDb.collection("fleets").get());
  await assertFails(otherDb.collection("fleets").get());

  // Non-admin CAN query fleets filtered by assignedEmails array-contains
  await assertSucceeds(
    memberDb
      .collection("fleets")
      .where("assignedEmails", "array-contains", MEMBER_EMAIL)
      .get()
  );

  // Non-admin CAN read assigned fleet_a, CANNOT read unassigned fleet_b
  await assertSucceeds(memberDb.collection("fleets").doc("fleet_a").get());
  await assertFails(memberDb.collection("fleets").doc("fleet_b").get());
  await assertFails(otherDb.collection("fleets").doc("fleet_a").get());

  // Assigned member CANNOT escalate or tamper with assignedEmails on fleet_a
  await assertFails(
    memberDb.collection("fleets").doc("fleet_a").update({
      assignedEmails: [MEMBER_EMAIL, OTHER_EMAIL],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Assigned member CAN update fleet name (matching Tier 2 rule)
  await assertSucceeds(
    memberDb.collection("fleets").doc("fleet_a").update({
      name: "North Logistics West",
      nameLower: "north logistics west",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

// 5. Vehicles & Waiver Items Parity, Parent Gate & Shadow Update Protection
test("Vehicles and waiver items enforce parent fleet assignment, schema bounds, and reject shadow updates", async () => {
  await seedBootstrappedEnterprise();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const memberDb = verifiedCtx(MEMBER_UID, MEMBER_EMAIL).firestore();
  const otherDb = verifiedCtx(OTHER_UID, OTHER_EMAIL).firestore();
  const now = new Date(Date.now() - 5000);

  await assertSucceeds(
    adminDb.collection("fleets").doc("fleet_a").set({
      name: "North Logistics",
      nameLower: "north logistics",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [MEMBER_EMAIL],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular assigned member CANNOT add a vehicle (only Fleet Admin or Enterprise Admin can)
  await assertFails(
    memberDb.collection("vehicles").doc("veh_member_denied").set({
      fleetId: "fleet_a",
      assignedEmails: [MEMBER_EMAIL],
      registrationNumber: "FL-4829M",
      serialNumber: "1FTBW2CM5MKA12340",
      make: "Ford",
      model: "Transit 250",
      year: 2024,
      qrCode: "WIT-FL4829M",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Enterprise Admin adds vehicle to fleet_a with synced assignedEmails
  await assertSucceeds(
    adminDb.collection("vehicles").doc("veh_1").set({
      fleetId: "fleet_a",
      assignedEmails: [MEMBER_EMAIL],
      registrationNumber: "FL-4829A",
      serialNumber: "1FTBW2CM5MKA12345",
      make: "Ford",
      model: "Transit 250",
      year: 2024,
      qrCode: "WIT-FL4829A",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject vehicle with @DocumentId `id` field or ghost field (Shadow Update Test)
  await assertFails(
    adminDb.collection("vehicles").doc("veh_ghost").set({
      id: "veh_ghost",
      fleetId: "fleet_a",
      assignedEmails: [MEMBER_EMAIL],
      registrationNumber: "FL-9999Z",
      serialNumber: "SN999",
      make: "Ford",
      model: "E-Transit",
      year: 2024,
      qrCode: "WIT-FL9999Z",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Reject future timestamp
  await assertFails(
    adminDb.collection("vehicles").doc("veh_future").set({
      fleetId: "fleet_a",
      assignedEmails: [MEMBER_EMAIL],
      registrationNumber: "FL-2099",
      serialNumber: "SN2099",
      make: "Ford",
      model: "Transit",
      year: 2024,
      qrCode: "WIT-FL2099",
      createdByUid: ADMIN_UID,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Unassigned user cannot read vehicle or query unfiltered vehicles
  await assertFails(otherDb.collection("vehicles").doc("veh_1").get());
  await assertFails(otherDb.collection("vehicles").get());
  await assertFails(memberDb.collection("vehicles").get());

  // Assigned member CAN query vehicles with array-contains filter; Admin can query all
  await assertSucceeds(
    memberDb
      .collection("vehicles")
      .where("assignedEmails", "array-contains", MEMBER_EMAIL)
      .get()
  );
  await assertSucceeds(adminDb.collection("vehicles").get());

  // Assigned member logs a non-safety waiver item on veh_1 with verified username
  await assertSucceeds(
    memberDb.collection("waiverItems").doc("waiver_1").set({
      vehicleId: "veh_1",
      fleetId: "fleet_a",
      assignedEmails: [MEMBER_EMAIL],
      category: "PAINT_SCUFF",
      areaLocation: "Rear bumper",
      description: "Minor 2-inch scuff on left corner",
      safetyVerified: true,
      resolved: false,
      createdByUid: MEMBER_UID,
      createdByUsername: MEMBER_USERNAME,
      recordedAt: now,
      updatedAt: now,
    })
  );

  // Safety verification must be true
  await assertFails(
    memberDb.collection("waiverItems").doc("waiver_unsafe").set({
      vehicleId: "veh_1",
      fleetId: "fleet_a",
      assignedEmails: [MEMBER_EMAIL],
      category: "OTHER",
      areaLocation: "Brakes",
      description: "Unsafe item",
      safetyVerified: false,
      resolved: false,
      createdByUid: MEMBER_UID,
      createdByUsername: MEMBER_USERNAME,
      recordedAt: now,
      updatedAt: now,
    })
  );

  // Assigned member marks waiver resolved (partial update)
  await assertSucceeds(
    memberDb.collection("waiverItems").doc("waiver_1").update({
      resolved: true,
      resolvedAt: new Date(Date.now() - 1000),
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Admin revokes MEMBER_EMAIL from fleet_a + veh_1 + waiver_1 in a batch
  const revokeBatch = adminDb.batch();
  const t2 = new Date(Date.now() - 500);
  revokeBatch.update(adminDb.collection("fleets").doc("fleet_a"), {
    assignedEmails: [OTHER_EMAIL],
    updatedAt: t2,
  });
  revokeBatch.update(adminDb.collection("vehicles").doc("veh_1"), {
    assignedEmails: [OTHER_EMAIL],
    updatedAt: t2,
  });
  revokeBatch.update(adminDb.collection("waiverItems").doc("waiver_1"), {
    assignedEmails: [OTHER_EMAIL],
    updatedAt: t2,
  });
  await assertSucceeds(revokeBatch.commit());

  // MEMBER_EMAIL immediately loses access; OTHER_EMAIL immediately gains access
  await assertFails(memberDb.collection("fleets").doc("fleet_a").get());
  await assertFails(memberDb.collection("vehicles").doc("veh_1").get());
  await assertFails(memberDb.collection("waiverItems").doc("waiver_1").get());

  await assertSucceeds(otherDb.collection("fleets").doc("fleet_a").get());
  await assertSucceeds(otherDb.collection("vehicles").doc("veh_1").get());
  await assertSucceeds(otherDb.collection("waiverItems").doc("waiver_1").get());
});

// 6. Three-phase example fleet catalog seeding (3 fleets x 3 vehicles x 1-2 waivers)
test("Verified admin can seed 3 example fleets in 3 sequential batches; non-admin is denied", async () => {
  await seedBootstrappedEnterprise();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const memberDb = verifiedCtx(MEMBER_UID, MEMBER_EMAIL).firestore();
  const now = new Date(Date.now() - 2000);

  // Non-admin cannot create sample fleets
  await assertFails(
    memberDb.collection("fleets").doc("sample_fleet_north").set({
      name: "North Region Logistics",
      nameLower: "north region logistics",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [MEMBER_EMAIL],
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Phase 1: Admin commits 3 starter fleets
  const fleetBatch = adminDb.batch();
  const fleets = [
    { id: "sample_fleet_north", name: "North Region Logistics", assigned: [ADMIN_EMAIL] },
    { id: "sample_fleet_metro", name: "Metro Express Delivery", assigned: [ADMIN_EMAIL] },
    { id: "sample_fleet_pacific", name: "Pacific Heavy Haul", assigned: [] },
  ];
  for (const f of fleets) {
    fleetBatch.set(adminDb.collection("fleets").doc(f.id), {
      name: f.name,
      nameLower: f.name.toLowerCase(),
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: f.assigned,
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
  }
  await assertSucceeds(fleetBatch.commit());

  // Phase 2: Admin commits 3 vehicles per fleet (9 vehicles total) with matching assignedEmails
  const vehicleBatch = adminDb.batch();
  const seededVehicles = [];
  for (const f of fleets) {
    for (let i = 1; i <= 3; i++) {
      const vehId = `${f.id}_veh_${i}`;
      seededVehicles.push({ vehId, fleetId: f.id, assigned: f.assigned, waiverCount: i === 2 ? 1 : 2 });
      vehicleBatch.set(adminDb.collection("vehicles").doc(vehId), {
        fleetId: f.id,
        assignedEmails: f.assigned,
        registrationNumber: `EX-${f.id.slice(-3).toUpperCase()}-${i}`,
        serialNumber: `1FTBW2CM0NKA1000${i}`,
        make: "Ford",
        model: "Transit 350",
        year: 2024,
        qrCode: `WIT-EX-${f.id.slice(-3).toUpperCase()}-${i}`,
        createdByUid: ADMIN_UID,
        createdAt: now,
        updatedAt: now,
      });
    }
  }
  await assertSucceeds(vehicleBatch.commit());

  // Phase 3: Admin commits 1-2 non-safety waiver items per vehicle
  const waiverBatch = adminDb.batch();
  for (const v of seededVehicles) {
    for (let w = 1; w <= v.waiverCount; w++) {
      const waiverId = `${v.vehId}_waiver_${w}`;
      waiverBatch.set(adminDb.collection("waiverItems").doc(waiverId), {
        vehicleId: v.vehId,
        fleetId: v.fleetId,
        assignedEmails: v.assigned,
        category: w === 1 ? "PAINT_SCUFF" : "MINOR_DENT",
        areaLocation: w === 1 ? "Rear bumper corner" : "Cargo door panel",
        description: "Minor cosmetic blemish verified non-safety.",
        safetyVerified: true,
        resolved: false,
        createdByUid: ADMIN_UID,
        createdByUsername: ADMIN_USERNAME,
        recordedAt: now,
        updatedAt: now,
      });
    }
  }
  await assertSucceeds(waiverBatch.commit());

  // Admin can query all 3 fleets, 9 vehicles, and 15 waiver items
  const fleetsSnap = await assertSucceeds(adminDb.collection("fleets").get());
  const vehiclesSnap = await assertSucceeds(adminDb.collection("vehicles").get());
  const waiversSnap = await assertSucceeds(adminDb.collection("waiverItems").get());
  if (fleetsSnap.size !== 3 || vehiclesSnap.size !== 9 || waiversSnap.size !== 15) {
    throw new Error(
      `Unexpected counts: fleets=${fleetsSnap.size}, vehicles=${vehiclesSnap.size}, waivers=${waiversSnap.size}`
    );
  }
});

// 7. Strict Cross-Fleet Isolation (North Region Logistics vs Metro Express Delivery)
test("User assigned to North Region Logistics cannot see or access Metro Express Delivery", async () => {
  await seedBootstrappedEnterprise();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const northUserEmail = "north.driver@company.com";
  const metroUserEmail = "metro.driver@company.com";
  const northDb = verifiedCtx("north_uid", northUserEmail).firestore();
  const metroDb = verifiedCtx("metro_uid", metroUserEmail).firestore();
  const now = new Date(Date.now() - 4000);

  // Admin creates North Region Logistics and Metro Express Delivery with separate assigned users
  await assertSucceeds(
    adminDb.collection("fleets").doc("north_fleet").set({
      name: "North Region Logistics",
      nameLower: "north region logistics",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [northUserEmail],
      fleetAdminEmails: [],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("fleets").doc("metro_fleet").set({
      name: "Metro Express Delivery",
      nameLower: "metro express delivery",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [metroUserEmail],
      fleetAdminEmails: [],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("vehicles").doc("north_veh_1").set({
      fleetId: "north_fleet",
      assignedEmails: [northUserEmail],
      registrationNumber: "NR-1042",
      serialNumber: "SN-NORTH-1",
      make: "Ford",
      model: "Transit 350",
      year: 2024,
      qrCode: "WIT-NR1042",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("vehicles").doc("metro_veh_1").set({
      fleetId: "metro_fleet",
      assignedEmails: [metroUserEmail],
      registrationNumber: "MX-4091",
      serialNumber: "SN-METRO-1",
      make: "Mercedes-Benz",
      model: "Sprinter",
      year: 2024,
      qrCode: "WIT-MX4091",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("waiverItems").doc("north_waiver_1").set({
      vehicleId: "north_veh_1",
      fleetId: "north_fleet",
      assignedEmails: [northUserEmail],
      category: "PAINT_SCUFF",
      areaLocation: "Rear bumper",
      description: "Cosmetic scuff",
      safetyVerified: true,
      resolved: false,
      createdByUid: ADMIN_UID,
      createdByUsername: ADMIN_USERNAME,
      recordedAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("waiverItems").doc("metro_waiver_1").set({
      vehicleId: "metro_veh_1",
      fleetId: "metro_fleet",
      assignedEmails: [metroUserEmail],
      category: "MINOR_DENT",
      areaLocation: "Cargo door",
      description: "Minor dent",
      safetyVerified: true,
      resolved: false,
      createdByUid: ADMIN_UID,
      createdByUsername: ADMIN_USERNAME,
      recordedAt: now,
      updatedAt: now,
    })
  );

  // North user can ONLY list their own assigned fleet, vehicle, and waiver
  const northFleets = await assertSucceeds(
    northDb.collection("fleets").where("assignedEmails", "array-contains", northUserEmail).get()
  );
  const northVehicles = await assertSucceeds(
    northDb.collection("vehicles").where("assignedEmails", "array-contains", northUserEmail).get()
  );
  const northWaivers = await assertSucceeds(
    northDb.collection("waiverItems").where("assignedEmails", "array-contains", northUserEmail).get()
  );
  if (northFleets.size !== 1 || northVehicles.size !== 1 || northWaivers.size !== 1) {
    throw new Error("North user should see exactly 1 fleet, 1 vehicle, and 1 waiver");
  }
  if (northFleets.docs[0].id !== "north_fleet") {
    throw new Error("North user received wrong fleet doc");
  }

  // North user CANNOT see Metro fleet, vehicles, or waivers by direct get OR tampered query
  await assertFails(northDb.collection("fleets").doc("metro_fleet").get());
  await assertFails(northDb.collection("vehicles").doc("metro_veh_1").get());
  await assertFails(northDb.collection("waiverItems").doc("metro_waiver_1").get());
  await assertFails(northDb.collection("fleets").get());
  await assertFails(northDb.collection("vehicles").get());
  await assertFails(northDb.collection("waiverItems").get());
  await assertFails(
    northDb.collection("fleets").where("assignedEmails", "array-contains", metroUserEmail).get()
  );

  // Metro user is symmetrically isolated from North
  await assertSucceeds(metroDb.collection("fleets").doc("metro_fleet").get());
  await assertFails(metroDb.collection("fleets").doc("north_fleet").get());
  await assertFails(metroDb.collection("vehicles").doc("north_veh_1").get());
  await assertFails(metroDb.collection("waiverItems").doc("north_waiver_1").get());
});

// 8. Two-Tier Admin Hierarchy: Enterprise Admins assign Fleet Admins; Fleet Admins manage only their fleet's members
test("Fleet Admin can add/remove members on their fleet only and cannot escalate roles or access other fleets", async () => {
  await seedBootstrappedEnterprise();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const fleetAdminEmail = "north.lead@company.com";
  const newDriverEmail = "new.driver@company.com";
  const fleetAdminDb = verifiedCtx("fleet_admin_uid", fleetAdminEmail).firestore();
  const newDriverDb = verifiedCtx("new_driver_uid", newDriverEmail).firestore();
  const memberDb = verifiedCtx(MEMBER_UID, MEMBER_EMAIL).firestore();
  const now = new Date(Date.now() - 4000);

  // Enterprise Admin creates North Fleet with FLEET_ADMIN_EMAIL designated as Fleet Admin,
  // and Metro Fleet where FLEET_ADMIN_EMAIL is NOT assigned.
  await assertSucceeds(
    adminDb.collection("fleets").doc("north_fleet").set({
      name: "North Region Logistics",
      nameLower: "north region logistics",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      fleetAdminEmails: [fleetAdminEmail],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("fleets").doc("metro_fleet").set({
      name: "Metro Express Delivery",
      nameLower: "metro express delivery",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [OTHER_EMAIL],
      fleetAdminEmails: [],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("vehicles").doc("north_veh_1").set({
      fleetId: "north_fleet",
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      registrationNumber: "NR-1042",
      serialNumber: "SN-NORTH-1",
      make: "Ford",
      model: "Transit 350",
      year: 2024,
      qrCode: "WIT-NR1042",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("waiverItems").doc("north_waiver_1").set({
      vehicleId: "north_veh_1",
      fleetId: "north_fleet",
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      category: "PAINT_SCUFF",
      areaLocation: "Rear bumper",
      description: "Cosmetic scuff",
      safetyVerified: true,
      resolved: false,
      createdByUid: ADMIN_UID,
      createdByUsername: ADMIN_USERNAME,
      recordedAt: now,
      updatedAt: now,
    })
  );

  // Seed userMemberships for fleetAdminEmail and MEMBER_EMAIL
  await assertSucceeds(
    adminDb.collection("userMemberships").doc(fleetAdminEmail).set({
      email: fleetAdminEmail,
      memberFleetIds: ["north_fleet"],
      adminFleetIds: ["north_fleet"],
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("userMemberships").doc(MEMBER_EMAIL).set({
      email: MEMBER_EMAIL,
      memberFleetIds: ["north_fleet"],
      adminFleetIds: [],
      updatedAt: now,
    })
  );

  // Enterprise Admin cannot set fleetAdminEmails that aren't in assignedEmails
  await assertFails(
    adminDb.collection("fleets").doc("north_fleet").update({
      fleetAdminEmails: [OTHER_EMAIL],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Fleet Admin CANNOT bypass userMemberships when adding a new member
  await assertFails(
    fleetAdminDb.collection("fleets").doc("north_fleet").update({
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL, newDriverEmail],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Fleet Admin CAN add newDriverEmail to north_fleet when atomically syncing userMemberships, vehicles & waiverItems
  const updatedAssigned = [fleetAdminEmail, MEMBER_EMAIL, newDriverEmail];
  const t1 = new Date(Date.now() - 2000);
  const addMemberBatch = fleetAdminDb.batch();
  addMemberBatch.update(fleetAdminDb.collection("fleets").doc("north_fleet"), {
    assignedEmails: updatedAssigned,
    updatedAt: t1,
  });
  addMemberBatch.set(fleetAdminDb.collection("userMemberships").doc(newDriverEmail), {
    email: newDriverEmail,
    memberFleetIds: ["north_fleet"],
    adminFleetIds: [],
    updatedAt: t1,
  });
  addMemberBatch.update(fleetAdminDb.collection("vehicles").doc("north_veh_1"), {
    assignedEmails: updatedAssigned,
    updatedAt: t1,
  });
  addMemberBatch.update(fleetAdminDb.collection("waiverItems").doc("north_waiver_1"), {
    assignedEmails: updatedAssigned,
    updatedAt: t1,
  });
  await assertSucceeds(addMemberBatch.commit());

  // Newly added member immediately sees north_fleet, vehicle, and waiver — never metro_fleet
  await assertSucceeds(newDriverDb.collection("fleets").doc("north_fleet").get());
  await assertSucceeds(newDriverDb.collection("vehicles").doc("north_veh_1").get());
  await assertSucceeds(newDriverDb.collection("waiverItems").doc("north_waiver_1").get());
  await assertFails(newDriverDb.collection("fleets").doc("metro_fleet").get());

  // Fleet Admin CAN remove regular member (MEMBER_EMAIL) from north_fleet
  const reducedAssigned = [fleetAdminEmail, newDriverEmail];
  const t2 = new Date(Date.now() - 1000);
  const removeMemberBatch = fleetAdminDb.batch();
  removeMemberBatch.update(fleetAdminDb.collection("fleets").doc("north_fleet"), {
    assignedEmails: reducedAssigned,
    updatedAt: t2,
  });
  removeMemberBatch.update(fleetAdminDb.collection("userMemberships").doc(MEMBER_EMAIL), {
    memberFleetIds: [],
    updatedAt: t2,
  });
  removeMemberBatch.update(fleetAdminDb.collection("vehicles").doc("north_veh_1"), {
    assignedEmails: reducedAssigned,
    updatedAt: t2,
  });
  removeMemberBatch.update(fleetAdminDb.collection("waiverItems").doc("north_waiver_1"), {
    assignedEmails: reducedAssigned,
    updatedAt: t2,
  });
  await assertSucceeds(removeMemberBatch.commit());
  await assertFails(memberDb.collection("fleets").doc("north_fleet").get());

  // Fleet Admin CANNOT modify fleetAdminEmails (cannot promote someone else or demote self via Tier 2)
  await assertFails(
    fleetAdminDb.collection("fleets").doc("north_fleet").update({
      fleetAdminEmails: [fleetAdminEmail, newDriverEmail],
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertFails(
    fleetAdminDb.collection("fleets").doc("north_fleet").update({
      fleetAdminEmails: [],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Fleet Admin CANNOT drop another Fleet Admin out of assignedEmails
  await assertFails(
    fleetAdminDb.collection("fleets").doc("north_fleet").update({
      assignedEmails: [newDriverEmail],
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Fleet Admin CANNOT access Metro fleet, delete North fleet, create new fleets, or touch Enterprise Admins
  await assertFails(fleetAdminDb.collection("fleets").doc("metro_fleet").get());
  await assertFails(fleetAdminDb.collection("fleets").get());
  await assertFails(fleetAdminDb.collection("fleets").doc("north_fleet").delete());
  await assertFails(fleetAdminDb.collection("admins").get());
  await assertFails(fleetAdminDb.collection("enterprise").doc("admin_security").get());

  // Regular assigned member (newDriver) CANNOT add anyone or modify fleetAdminEmails
  await assertFails(
    newDriverDb.collection("fleets").doc("north_fleet").update({
      assignedEmails: [fleetAdminEmail, newDriverEmail, OTHER_EMAIL],
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(
    newDriverDb.collection("fleets").doc("north_fleet").update({
      fleetAdminEmails: [fleetAdminEmail, newDriverEmail],
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

// 9. Self-Leave Fleet (Members & Fleet Admins can leave, cannot re-add themselves or remove others)
test("Assigned members and Fleet Admins can leave a fleet themselves but cannot add themselves back or remove others", async () => {
  await seedBootstrappedEnterprise();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const fleetAdminEmail = "lead.north@company.com";
  const fleetAdminDb = verifiedCtx("lead_uid", fleetAdminEmail).firestore();
  const memberDb = verifiedCtx(MEMBER_UID, MEMBER_EMAIL).firestore();
  const now = new Date(Date.now() - 4000);

  const seedBatch = adminDb.batch();
  seedBatch.set(adminDb.collection("fleets").doc("north_fleet"), {
    name: "North Region Logistics",
    nameLower: "north region logistics",
    passcodeHash: SAMPLE_HASH,
    passcodeSalt: SAMPLE_SALT,
    assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
    fleetAdminEmails: [fleetAdminEmail],
    createdByUid: ADMIN_UID,
    createdAt: now,
    updatedAt: now,
  });
  seedBatch.set(adminDb.collection("userMemberships").doc(fleetAdminEmail), {
    email: fleetAdminEmail,
    memberFleetIds: ["north_fleet"],
    adminFleetIds: ["north_fleet"],
    updatedAt: now,
  });
  seedBatch.set(adminDb.collection("userMemberships").doc(MEMBER_EMAIL), {
    email: MEMBER_EMAIL,
    memberFleetIds: ["north_fleet"],
    adminFleetIds: [],
    updatedAt: now,
  });
  await assertSucceeds(seedBatch.commit());

  await assertSucceeds(
    adminDb.collection("vehicles").doc("north_veh_1").set({
      fleetId: "north_fleet",
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      registrationNumber: "NR-1042",
      serialNumber: "SN-NORTH-1",
      make: "Ford",
      model: "Transit 350",
      year: 2024,
      qrCode: "WIT-NR1042",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("waiverItems").doc("north_waiver_1").set({
      vehicleId: "north_veh_1",
      fleetId: "north_fleet",
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      category: "PAINT_SCUFF",
      areaLocation: "Rear bumper",
      description: "Cosmetic scuff",
      safetyVerified: true,
      resolved: false,
      createdByUid: ADMIN_UID,
      createdByUsername: ADMIN_USERNAME,
      recordedAt: now,
      updatedAt: now,
    })
  );

  // Regular member CANNOT remove another user (fleetAdminEmail)
  await assertFails(
    memberDb.collection("fleets").doc("north_fleet").update({
      assignedEmails: [MEMBER_EMAIL],
      updatedAt: new Date(Date.now() - 2000),
    })
  );

  // Regular member CAN leave north_fleet atomically (fleet + userMembership + vehicle + waiver)
  const t1 = new Date(Date.now() - 2000);
  const memberLeaveBatch = memberDb.batch();
  memberLeaveBatch.update(memberDb.collection("fleets").doc("north_fleet"), {
    assignedEmails: [fleetAdminEmail],
    fleetAdminEmails: [fleetAdminEmail],
    updatedAt: t1,
  });
  memberLeaveBatch.update(memberDb.collection("userMemberships").doc(MEMBER_EMAIL), {
    memberFleetIds: [],
    adminFleetIds: [],
    updatedAt: t1,
  });
  memberLeaveBatch.update(memberDb.collection("vehicles").doc("north_veh_1"), {
    assignedEmails: [fleetAdminEmail],
    updatedAt: t1,
  });
  memberLeaveBatch.update(memberDb.collection("waiverItems").doc("north_waiver_1"), {
    assignedEmails: [fleetAdminEmail],
    updatedAt: t1,
  });
  await assertSucceeds(memberLeaveBatch.commit());

  // After leaving, regular member immediately loses access and CANNOT add themselves back
  await assertFails(memberDb.collection("fleets").doc("north_fleet").get());
  await assertFails(memberDb.collection("vehicles").doc("north_veh_1").get());
  await assertFails(
    memberDb.collection("fleets").doc("north_fleet").update({
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Fleet Admin CAN also leave north_fleet themselves (removes self from both assignedEmails & fleetAdminEmails)
  const t2 = new Date(Date.now() - 1000);
  const adminLeaveBatch = fleetAdminDb.batch();
  adminLeaveBatch.update(fleetAdminDb.collection("fleets").doc("north_fleet"), {
    assignedEmails: [],
    fleetAdminEmails: [],
    updatedAt: t2,
  });
  adminLeaveBatch.update(fleetAdminDb.collection("userMemberships").doc(fleetAdminEmail), {
    memberFleetIds: [],
    adminFleetIds: [],
    updatedAt: t2,
  });
  adminLeaveBatch.update(fleetAdminDb.collection("vehicles").doc("north_veh_1"), {
    assignedEmails: [],
    updatedAt: t2,
  });
  adminLeaveBatch.update(fleetAdminDb.collection("waiverItems").doc("north_waiver_1"), {
    assignedEmails: [],
    updatedAt: t2,
  });
  await assertSucceeds(adminLeaveBatch.commit());
  await assertFails(fleetAdminDb.collection("fleets").doc("north_fleet").get());
});

// 10. Role-Based Fleet Membership Caps (1 Fleet for Members, 3 Fleets for Fleet Admins, Unlimited for Enterprise Admins)
test("Membership limits enforce 1 fleet max for regular members, 3 fleets max for Fleet Admins, and unlimited for Enterprise Admins", async () => {
  await seedBootstrappedEnterprise();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const fleetAdminEmail = "regional.lead@company.com";
  const fleetAdminDb = verifiedCtx("regional_lead_uid", fleetAdminEmail).firestore();
  const now = new Date(Date.now() - 5000);

  // Enterprise Admin creates 4 fleets (f1..f4) and assigns ADMIN_EMAIL (Enterprise Admin) to all 4 -> SUCCEEDS (unlimited)
  const setupBatch = adminDb.batch();
  for (const id of ["f1", "f2", "f3", "f4"]) {
    setupBatch.set(adminDb.collection("fleets").doc(id), {
      name: `Fleet ${id}`,
      nameLower: `fleet ${id}`,
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: id === "f1" ? [ADMIN_EMAIL, fleetAdminEmail, MEMBER_EMAIL] : [ADMIN_EMAIL, fleetAdminEmail],
      fleetAdminEmails: id === "f1" || id === "f2" ? [fleetAdminEmail] : [],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    });
  }
  // Enterprise Admin assigned to all 4 fleets -> ALLOWED
  setupBatch.set(adminDb.collection("userMemberships").doc(ADMIN_EMAIL), {
    email: ADMIN_EMAIL,
    memberFleetIds: ["f1", "f2", "f3", "f4"],
    adminFleetIds: [],
    updatedAt: now,
  });
  // Regular member assigned to 1 fleet (f1) -> ALLOWED
  setupBatch.set(adminDb.collection("userMemberships").doc(MEMBER_EMAIL), {
    email: MEMBER_EMAIL,
    memberFleetIds: ["f1"],
    adminFleetIds: [],
    updatedAt: now,
  });
  // Fleet Admin assigned to 3 fleets (f1, f2, f3) -> ALLOWED
  setupBatch.set(adminDb.collection("userMemberships").doc(fleetAdminEmail), {
    email: fleetAdminEmail,
    memberFleetIds: ["f1", "f2", "f3"],
    adminFleetIds: ["f1", "f2"],
    updatedAt: now,
  });
  await assertSucceeds(setupBatch.commit());

  // Regular member (MEMBER_EMAIL) CANNOT be added to a 2nd fleet (f2) by Fleet Admin
  const t1 = new Date(Date.now() - 2000);
  const memberSecondFleetByLead = fleetAdminDb.batch();
  memberSecondFleetByLead.update(fleetAdminDb.collection("fleets").doc("f2"), {
    assignedEmails: [ADMIN_EMAIL, fleetAdminEmail, MEMBER_EMAIL],
    updatedAt: t1,
  });
  memberSecondFleetByLead.update(fleetAdminDb.collection("userMemberships").doc(MEMBER_EMAIL), {
    memberFleetIds: ["f1", "f2"],
    updatedAt: t1,
  });
  await assertFails(memberSecondFleetByLead.commit());

  // Regular member CANNOT be given 2 fleets in userMemberships even by Enterprise Admin
  await assertFails(
    adminDb.collection("userMemberships").doc(MEMBER_EMAIL).update({
      memberFleetIds: ["f1", "f2"],
      updatedAt: t1,
    })
  );

  // Fleet Admin CANNOT be assigned to a 4th fleet (f4)
  await assertFails(
    adminDb.collection("userMemberships").doc(fleetAdminEmail).update({
      memberFleetIds: ["f1", "f2", "f3", "f4"],
      adminFleetIds: ["f1", "f2"],
      updatedAt: t1,
    })
  );

  // Fleet Admin CANNOT be demoted to regular member while still assigned to >1 fleet
  await assertFails(
    adminDb.collection("userMemberships").doc(fleetAdminEmail).update({
      memberFleetIds: ["f1", "f2"],
      adminFleetIds: [],
      updatedAt: t1,
    })
  );

  // Non-admin / non-fleet-admin CANNOT list userMemberships or inspect another user's memberships
  const memberDb = verifiedCtx(MEMBER_UID, MEMBER_EMAIL).firestore();
  await assertFails(memberDb.collection("userMemberships").get());
  await assertFails(memberDb.collection("userMemberships").doc(fleetAdminEmail).get());
  await assertSucceeds(memberDb.collection("userMemberships").doc(MEMBER_EMAIL).get());
  await assertSucceeds(fleetAdminDb.collection("userMemberships").doc(MEMBER_EMAIL).get());
});

// 11. Mandatory User Profiles & Anti-Spoofing Waiver Username Attribution
test("User profiles are owner-scoped with validated usernames and waiver creation requires matching profile username", async () => {
  await seedBootstrappedEnterprise();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const otherDb = verifiedCtx(OTHER_UID, OTHER_EMAIL).firestore();
  const memberDb = verifiedCtx(MEMBER_UID, MEMBER_EMAIL).firestore();
  const now = new Date(Date.now() - 4000);

  // Seed fleet and vehicle assigned to OTHER_EMAIL and MEMBER_EMAIL
  await assertSucceeds(
    adminDb.collection("fleets").doc("fleet_u").set({
      name: "Urban Vans",
      nameLower: "urban vans",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [OTHER_EMAIL, MEMBER_EMAIL],
      fleetAdminEmails: [],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("vehicles").doc("veh_u1").set({
      fleetId: "fleet_u",
      assignedEmails: [OTHER_EMAIL, MEMBER_EMAIL],
      registrationNumber: "UV-100",
      serialNumber: "SN-UV-100",
      make: "Ford",
      model: "Transit",
      year: 2024,
      qrCode: "WIT-UV100",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Unauthenticated or cross-user access to userProfiles fails
  await assertFails(otherDb.collection("userProfiles").get());
  await assertFails(otherDb.collection("userProfiles").doc(MEMBER_UID).get());
  await assertFails(
    otherDb.collection("userProfiles").doc(MEMBER_UID).set({
      uid: MEMBER_UID,
      email: MEMBER_EMAIL,
      username: "HijackName",
      usernameLower: "hijackname",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Invalid usernames (too short, invalid char, leading space) fail
  await assertFails(
    otherDb.collection("userProfiles").doc(OTHER_UID).set({
      uid: OTHER_UID,
      email: OTHER_EMAIL,
      username: "ab",
      usernameLower: "ab",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    otherDb.collection("userProfiles").doc(OTHER_UID).set({
      uid: OTHER_UID,
      email: OTHER_EMAIL,
      username: "bad!name",
      usernameLower: "bad!name",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    otherDb.collection("userProfiles").doc(OTHER_UID).set({
      uid: OTHER_UID,
      email: OTHER_EMAIL,
      username: " LeadingSpace",
      usernameLower: " leadingspace",
      createdAt: now,
      updatedAt: now,
    })
  );

  // Waiver creation FAILS before OTHER_UID has created their userProfile
  await assertFails(
    otherDb.collection("waiverItems").doc("waiver_no_profile").set({
      vehicleId: "veh_u1",
      fleetId: "fleet_u",
      assignedEmails: [OTHER_EMAIL, MEMBER_EMAIL],
      category: "PAINT_SCUFF",
      areaLocation: "Side door",
      description: "Scuff",
      safetyVerified: true,
      resolved: false,
      createdByUid: OTHER_UID,
      createdByUsername: "UnregisteredUser",
      recordedAt: now,
      updatedAt: now,
    })
  );

  // OTHER_UID creates their own valid profile -> SUCCEEDS
  await assertSucceeds(
    otherDb.collection("userProfiles").doc(OTHER_UID).set({
      uid: OTHER_UID,
      email: OTHER_EMAIL,
      username: "Alex Rivera",
      usernameLower: "alex rivera",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(otherDb.collection("userProfiles").doc(OTHER_UID).get());

  // OTHER_UID cannot spoof a different username on waiver creation
  await assertFails(
    otherDb.collection("waiverItems").doc("waiver_spoof").set({
      vehicleId: "veh_u1",
      fleetId: "fleet_u",
      assignedEmails: [OTHER_EMAIL, MEMBER_EMAIL],
      category: "PAINT_SCUFF",
      areaLocation: "Side door",
      description: "Scuff",
      safetyVerified: true,
      resolved: false,
      createdByUid: OTHER_UID,
      createdByUsername: "PrimaryAdmin",
      recordedAt: now,
      updatedAt: now,
    })
  );

  // OTHER_UID creates waiver with their exact saved username -> SUCCEEDS
  await assertSucceeds(
    otherDb.collection("waiverItems").doc("waiver_valid").set({
      vehicleId: "veh_u1",
      fleetId: "fleet_u",
      assignedEmails: [OTHER_EMAIL, MEMBER_EMAIL],
      category: "PAINT_SCUFF",
      areaLocation: "Side door",
      description: "Scuff",
      safetyVerified: true,
      resolved: false,
      createdByUid: OTHER_UID,
      createdByUsername: "Alex Rivera",
      recordedAt: now,
      updatedAt: now,
    })
  );

  // Nobody can tamper with createdByUsername on an existing waiver update
  await assertFails(
    memberDb.collection("waiverItems").doc("waiver_valid").update({
      createdByUsername: "DriverOne",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Owner can update their own username; cannot delete profile
  await assertSucceeds(
    otherDb.collection("userProfiles").doc(OTHER_UID).update({
      username: "Alex.R",
      usernameLower: "alex.r",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
  await assertFails(otherDb.collection("userProfiles").doc(OTHER_UID).delete());
});

// 12. Fleet Admin+ Vehicle Creation and Deletion Enforcement
test("Only Fleet Admins of that fleet or Enterprise Admins can add or remove vehicles; regular members can still log waivers", async () => {
  await seedBootstrappedEnterprise();
  const adminDb = verifiedCtx(ADMIN_UID, ADMIN_EMAIL).firestore();
  const fleetAdminUid = "fa_veh_uid";
  const fleetAdminEmail = "fa.north@company.com";
  await seedUserProfile(fleetAdminUid, fleetAdminEmail, "NorthLead");
  const fleetAdminDb = verifiedCtx(fleetAdminUid, fleetAdminEmail).firestore();
  const memberDb = verifiedCtx(MEMBER_UID, MEMBER_EMAIL).firestore();
  const now = new Date(Date.now() - 4000);

  await assertSucceeds(
    adminDb.collection("fleets").doc("north_fleet").set({
      name: "North Fleet",
      nameLower: "north fleet",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      fleetAdminEmails: [fleetAdminEmail],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    adminDb.collection("fleets").doc("metro_fleet").set({
      name: "Metro Fleet",
      nameLower: "metro fleet",
      passcodeHash: SAMPLE_HASH,
      passcodeSalt: SAMPLE_SALT,
      assignedEmails: [fleetAdminEmail],
      fleetAdminEmails: [],
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Fleet Admin of north_fleet CAN add a vehicle to north_fleet
  await assertSucceeds(
    fleetAdminDb.collection("vehicles").doc("veh_fa_1").set({
      fleetId: "north_fleet",
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      registrationNumber: "NF-200",
      serialNumber: "SN-NF-200",
      make: "Ford",
      model: "Transit",
      year: 2024,
      qrCode: "WIT-NF200",
      createdByUid: fleetAdminUid,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Fleet Admin of north_fleet CANNOT add a vehicle to metro_fleet where they are only a regular member
  await assertFails(
    fleetAdminDb.collection("vehicles").doc("veh_metro_denied").set({
      fleetId: "metro_fleet",
      assignedEmails: [fleetAdminEmail],
      registrationNumber: "MF-200",
      serialNumber: "SN-MF-200",
      make: "Ford",
      model: "Transit",
      year: 2024,
      qrCode: "WIT-MF200",
      createdByUid: fleetAdminUid,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Enterprise Admin CAN add a vehicle to metro_fleet
  await assertSucceeds(
    adminDb.collection("vehicles").doc("veh_metro_1").set({
      fleetId: "metro_fleet",
      assignedEmails: [fleetAdminEmail],
      registrationNumber: "MF-100",
      serialNumber: "SN-MF-100",
      make: "Ford",
      model: "Transit",
      year: 2024,
      qrCode: "WIT-MF100",
      createdByUid: ADMIN_UID,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Regular member of north_fleet CANNOT add or delete vehicles, even on their assigned fleet
  await assertFails(
    memberDb.collection("vehicles").doc("veh_member_denied").set({
      fleetId: "north_fleet",
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      registrationNumber: "NF-999",
      serialNumber: "SN-NF-999",
      make: "Ford",
      model: "Transit",
      year: 2024,
      qrCode: "WIT-NF999",
      createdByUid: MEMBER_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertFails(memberDb.collection("vehicles").doc("veh_fa_1").delete());

  // Regular member CAN still log a waiver item on veh_fa_1
  await assertSucceeds(
    memberDb.collection("waiverItems").doc("waiver_member_ok").set({
      vehicleId: "veh_fa_1",
      fleetId: "north_fleet",
      assignedEmails: [fleetAdminEmail, MEMBER_EMAIL],
      category: "MINOR_DENT",
      areaLocation: "Left fender",
      description: "Small dent",
      safetyVerified: true,
      resolved: false,
      createdByUid: MEMBER_UID,
      createdByUsername: MEMBER_USERNAME,
      recordedAt: now,
      updatedAt: now,
    })
  );

  // Fleet Admin of north_fleet CANNOT delete metro_fleet's vehicle, but CAN delete north_fleet's vehicle
  await assertFails(fleetAdminDb.collection("vehicles").doc("veh_metro_1").delete());
  await assertSucceeds(fleetAdminDb.collection("vehicles").doc("veh_fa_1").delete());

  // Enterprise Admin CAN delete metro_fleet's vehicle
  await assertSucceeds(adminDb.collection("vehicles").doc("veh_metro_1").delete());
});




