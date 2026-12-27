import { classifyFcm, legacyEligible } from "./chat-push-policy.ts";
function equal(actual: unknown, expected: unknown) { if (actual !== expected) throw new Error(`Expected ${expected}, got ${actual}`); }
Deno.test("only explicit FCM unregistered 404 is terminal", () => {
  equal(classifyFcm(true, 200, {}), "sent");
  equal(classifyFcm(false, 404, { error: { status: "NOT_FOUND", details: [{ "@type": "type.googleapis.com/google.firebase.fcm.v1.FcmError", errorCode: "UNREGISTERED" }] } }), "invalid_token");
  equal(classifyFcm(false, 404, { error: { status: "NOT_FOUND" } }), "retry");
  equal(classifyFcm(false, 400, { error: { status: "INVALID_ARGUMENT" } }), "retry");
  for (const status of [401, 403, 408, 429, 500, 503]) equal(classifyFcm(false, status, {}), "retry");
});
Deno.test("legacy push honors account preferences, both blocks and declined requests", () => {
  equal(legacyEligible(true, undefined, false, "active", false), true);
  equal(legacyEligible(false, true, false, "active", false), false);
  equal(legacyEligible(true, false, false, "active", false), false);
  equal(legacyEligible(true, true, true, "active", false), false);
  equal(legacyEligible(true, true, false, "request", true), false);
  equal(legacyEligible(true, true, false, "active", true), true);
});
