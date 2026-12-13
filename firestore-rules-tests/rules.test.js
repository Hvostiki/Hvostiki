const fs = require("fs");
const path = require("path");
const {
  initializeTestEnvironment,
  assertSucceeds,
  assertFails,
} = require("@firebase/rules-unit-testing");
const { doc, setDoc, updateDoc, deleteDoc, serverTimestamp, Timestamp } = require("firebase/firestore");

const HOST = "host-uid";
const GUEST = "guest-uid";
const STRANGER = "stranger-uid";
const PET = "pet-1";
const PAIR = "pair-1";

const stats = (over = {}) => ({
  hunger: 80, energy: 80, cleanliness: 80, happiness: 80,
  updated_at: Date.now(), ...over,
});
const petDoc = (over = {}) => ({
  profile: { name: "Test", owner_user_id: HOST, current_pair_id: null, created_at: Date.now(), abandoned_at: null },
  stats: stats({ version: serverTimestamp() }),
  life_state: { life_status: "NORMAL", death_cause: null },
  ...over,
});
const pairDoc = (over = {}) => ({
  user_id_1: HOST, user_id_2: null, status: "PENDING", name: "Pair",
  current_pet_id: PET, updated_at: Date.now(),
  invite_key: { code: "ABC123", expires_at: Date.now() + 300000 },
  ...over,
});

let env;
before(async () => {
  env = await initializeTestEnvironment({
    projectId: "hvostiki-test",
    firestore: {
      rules: fs.readFileSync(path.join(__dirname, "..", "app", "firestore.rules"), "utf8"),
      host: "127.0.0.1", port: 8080,
    },
  });
});
after(async () => { if (env) await env.cleanup(); });
beforeEach(async () => { await env.clearFirestore(); });

// ОДИН firestore() на контекст: harness не переживает повторный вызов
const seed = (writes) =>
  env.withSecurityRulesDisabled(async (c) => {
    const d = c.firestore();
    for (const [p, value] of writes) await setDoc(doc(d, p), value);
  });
const db = (uid) => env.authenticatedContext(uid).firestore();

describe("pets", () => {
  it("owner creates valid pet", async () => {
    await assertSucceeds(setDoc(doc(db(HOST), "pets", PET),
    petDoc({ stats: stats({ version : serverTimestamp() }) }) ));
  });
  it("rejects invalid pet name", async () => {
    await assertFails(setDoc(doc(db(HOST), "pets", PET),
      petDoc({ profile: { ...petDoc().profile, name: "x" },
       stats: stats({ version: serverTimestamp() }),
       }),
    ));
  });
  it("co-owner updates stats in ACTIVE pair", async () => {
    await seed([
      ["pets/" + PET, petDoc({ profile: { ...petDoc().profile, current_pair_id: PAIR } })],
      ["pairs/" + PAIR, pairDoc({ status: "ACTIVE", user_id_2: GUEST })],
    ]);
    await assertSucceeds(updateDoc(doc(db(GUEST), "pets", PET), {
      "stats.hunger": 60,
      "stats.version": serverTimestamp(),
    }));
  });
  it("stranger cannot update pet", async () => {
    await seed([["pets/" + PET, petDoc()]]);
    await assertFails(updateDoc(doc(db(STRANGER), "pets", PET), {
      "stats.hunger": 60,
      "stats.version": serverTimestamp(),
    }));
  });
  it("no resurrection DEAD to NORMAL", async () => {
    await seed([["pets/" + PET, petDoc({
      stats: stats({ hunger: 0 }),
      life_state: { life_status: "DEAD", death_cause: "HUNGER" },
    })]]);
    await assertFails(updateDoc(doc(db(HOST), "pets", PET), {
      life_state: { life_status: "NORMAL", death_cause: null },
      "stats.version": serverTimestamp(),
    }));
  });
  it("cannot delete pet in ACTIVE pair", async () => {
    await seed([
      ["pets/" + PET, petDoc({ profile: { ...petDoc().profile, current_pair_id: PAIR } })],
      ["pairs/" + PAIR, pairDoc({ status: "ACTIVE", user_id_2: GUEST })],
    ]);
    await assertFails(deleteDoc(doc(db(HOST), "pets", PET)));
  });
  it("host cannot create NEW link to ENDED pair", async () => {
    await seed([
      ["pets/" + PET, petDoc()],
      ["pairs/" + PAIR, pairDoc({ status: "ENDED", user_id_2: GUEST })],
    ]);
    await assertFails(updateDoc(doc(db(HOST), "pets", PET), {
      "profile.current_pair_id": PAIR,
      "stats.version": serverTimestamp(),
    }));
  });
  it("owner can update ENDED-linked pet when link unchanged (death write)", async () => {
    await seed([
      ["pets/" + PET, petDoc({ profile: { ...petDoc().profile, current_pair_id: PAIR } })],
      ["pairs/" + PAIR, pairDoc({ status: "ENDED", user_id_2: GUEST })],
    ]);
    await assertSucceeds(updateDoc(doc(db(HOST), "pets", PET), {
      "stats.hunger": 55,
      "stats.version": serverTimestamp(),
    }));
  });
  it("owner stats update with serverTimestamp version succeeds", async () => {
    await seed([["pets/" + PET, petDoc()]]);
    await assertSucceeds(updateDoc(doc(db(HOST), "pets", PET), {
      "stats.hunger": 60, "stats.version": serverTimestamp(),
    }));
  });
   it("forged literal version is rejected", async () => {
    await seed([["pets/" + PET, petDoc()]]);
    await assertFails(updateDoc(doc(db(HOST), "pets", PET), {
      "stats.hunger": 60, "stats.version": Timestamp.fromMillis(Date.now()),
    }));
  });
   it("legacy doc without version accepts first sentinel write", async () => {
    await seed([["pets/" + PET, petDoc()]]); // stats.version отсутствует
    await assertSucceeds(updateDoc(doc(db(HOST), "pets", PET), {
      "stats.energy": 70, "stats.version": serverTimestamp(),
    }));
  });
   it("owner renames pet with version sentinel", async () => {
    await seed([["pets/" + PET, petDoc()]]);
    await assertSucceeds(updateDoc(doc(db(HOST), "pets", PET), {
      "profile.name": "Renamed", "stats.version": serverTimestamp(),
    }));
  });
});

describe("pairs", () => {
  it("host creates pair with live owned pet", async () => {
    await seed([["pets/" + PET, petDoc()]]);
    await assertSucceeds(setDoc(doc(db(HOST), "pairs", PAIR), pairDoc()));
  });
  it("rejects expired invite on create", async () => {
    await seed([["pets/" + PET, petDoc()]]);
    await assertFails(setDoc(doc(db(HOST), "pairs", PAIR), pairDoc({
      invite_key: { code: "ABC123", expires_at: Date.now() - 1000 },
    })));
  });
  it("host approves pending request (H)", async () => {
    await seed([
      ["pets/" + PET, petDoc()],
      ["pairs/" + PAIR, pairDoc({ pending_request: { guest_id: GUEST, requested_at: Date.now() } })],
    ]);
    await assertSucceeds(updateDoc(doc(db(HOST), "pairs", PAIR), {
      status: "ACTIVE", user_id_2: GUEST,
      pending_request: null, invite_key: null, updated_at: Date.now(),
    }));
  });
  it("guest cannot kick (C is host-only)", async () => {
    await seed([
      ["pets/" + PET, petDoc()],
      ["pairs/" + PAIR, pairDoc({ status: "ACTIVE", user_id_2: GUEST })],
    ]);
    await assertFails(updateDoc(doc(db(GUEST), "pairs", PAIR), {
      status: "PENDING", user_id_2: null,
      invite_key: { code: "NEW123", expires_at: Date.now() + 300000 },
      updated_at: Date.now(),
    }));
  });
  it("host kicks guest (C) succeeds within rules budget", async () => {
    await seed([
      ["pets/" + PET, petDoc()],
      ["pairs/" + PAIR, pairDoc({ status: "ACTIVE", user_id_2: GUEST })],
    ]);
    await assertSucceeds(updateDoc(doc(db(HOST), "pairs", PAIR), {
      status: "PENDING", user_id_2: null, pending_request: null,
      invite_key: { code: "NEW123", expires_at: Date.now() + 300000 },
      updated_at: Date.now(),
    }));
  });
  it("pair rename by member succeeds", async () => {
    await seed([
      ["pets/" + PET, petDoc()],
      ["pairs/" + PAIR, pairDoc({ status: "ACTIVE", user_id_2: GUEST })],
    ]);
    await assertSucceeds(updateDoc(doc(db(GUEST), "pairs", PAIR), {
      name: "Renamed pair", updated_at: Date.now(),
    }));
  });
   it("host regenerates invite (A) succeeds", async () => {
    await seed([
      ["pets/" + PET, petDoc()],
      ["pairs/" + PAIR, pairDoc()],
    ]);
    await assertSucceeds(updateDoc(doc(db(HOST), "pairs", PAIR), {
      invite_key: { code: "ZZZ999", expires_at: Date.now() + 300000 },
      updated_at: Date.now(),
    }));
  });
   it("guest leaves (D) succeeds", async () => {
    await seed([
      ["pets/" + PET, petDoc()],
      ["pairs/" + PAIR, pairDoc({ status: "ACTIVE", user_id_2: GUEST })],
    ]);
    await assertSucceeds(updateDoc(doc(db(GUEST), "pairs", PAIR), {
      status: "PENDING", user_id_2: null, invite_key: null, updated_at: Date.now(),
    }));
  });
});

describe("users", () => {
  it("rejects arbitrary new fields on update", async () => {
    await seed([["users/" + HOST, {
      uid: HOST, created_at: Date.now(), nickname: null,
      active_pet_id: null, active_pair_id: null,
    }]]);
    await assertFails(updateDoc(doc(db(HOST), "users", HOST), { junk: "x" }));
  });
});
