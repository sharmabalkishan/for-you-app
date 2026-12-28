import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { importPKCS8, createRemoteJWKSet, jwtVerify, SignJWT } from "https://deno.land/x/jose@v5.9.6/index.ts";

const PROJECT_ID = "for-you-f6027";
const FIREBASE_ISSUER = `https://securetoken.google.com/${PROJECT_ID}`;
const GOOGLE_JWKS = createRemoteJWKSet(new URL("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"));

function response(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "authorization, content-type",
      "Access-Control-Allow-Methods": "POST, OPTIONS"
    }
  });
}

async function accessToken(sa: Record<string, string>): Promise<string> {
  const key = await importPKCS8(sa.private_key, "RS256");
  const assertion = await new SignJWT({
    scope: "https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging"
  })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(sa.client_email)
    .setSubject(sa.client_email)
    .setAudience("https://oauth2.googleapis.com/token")
    .setIssuedAt()
    .setExpirationTime("1h")
    .sign(key);
  const form = new URLSearchParams({
    grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
    assertion
  });
  const tokenRes = await fetch("https://oauth2.googleapis.com/token", {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: form
  });
  const tokenData = await tokenRes.json();
  if (!tokenRes.ok || !tokenData.access_token) throw new Error("Google service authentication failed");
  return tokenData.access_token as string;
}

async function firestoreDoc(token: string, path: string) {
  const url = `https://firestore.googleapis.com/v1/projects/${PROJECT_ID}/databases/(default)/documents/${path}`;
  const res = await fetch(url, { headers: { Authorization: `Bearer ${token}` } });
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`Firestore read failed (${res.status})`);
  return await res.json();
}
function fields(doc: any) { return doc?.fields ?? {}; }
function str(v: any): string { return v?.stringValue ?? ""; }
function strings(v: any): string[] {
  return (v?.arrayValue?.values ?? [])
    .map((x: any) => x.stringValue)
    .filter((x: any) => typeof x === "string");
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return response(200, { ok: true });
  if (req.method !== "POST") return response(405, { error: "Method not allowed" });
  try {
    const authHeader = req.headers.get("authorization") ?? "";
    const match = authHeader.match(/^Bearer\s+(.+)$/i);
    if (!match) return response(401, { error: "Firebase ID token required" });

    const { payload } = await jwtVerify(match[1], GOOGLE_JWKS, {
      issuer: FIREBASE_ISSUER,
      audience: PROJECT_ID
    });
    const uid = typeof payload.sub === "string" ? payload.sub : "";
    if (!uid) return response(401, { error: "Invalid Firebase user" });

    const body = await req.json();
    const callId = typeof body.callId === "string" ? body.callId : "";
    if (!/^[A-Za-z0-9_-]{1,180}$/.test(callId)) return response(400, { error: "Invalid call ID" });

    const raw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON");
    if (!raw) return response(503, { error: "Push relay is not configured" });
    const sa = JSON.parse(raw);
    if (sa.project_id !== PROJECT_ID || !sa.client_email || !sa.private_key) {
      return response(503, { error: "Firebase service account configuration is invalid" });
    }

    const token = await accessToken(sa);
    const call = await firestoreDoc(token, `calls/${callId}`);
    if (!call) return response(404, { error: "Call not found" });
    const callFields = fields(call);
    const callerId = str(callFields.callerId);
    const receiverId = str(callFields.receiverId);
    const chatId = str(callFields.chatId);
    const participants = strings(callFields.participantUids);

    // Reject identity or payload mismatches, but do not treat a normal race
    // (receiver accepts/caller cancels before the best-effort push runs) as 403.
    if (
      callerId !== uid ||
      !receiverId ||
      receiverId === uid ||
      !chatId ||
      str(callFields.callType) !== "audio" ||
      participants.length !== 2 ||
      !participants.includes(uid) ||
      !participants.includes(receiverId)
    ) {
      return response(403, { error: "Not authorized to notify this call recipient" });
    }
    if (str(callFields.status) !== "ringing") {
      return response(200, { ok: true, sent: 0, reason: "Call is no longer ringing" });
    }

    const [recipientDoc, callerDoc] = await Promise.all([
      firestoreDoc(token, `users/${receiverId}`),
      firestoreDoc(token, `users/${uid}`)
    ]);
    if (!recipientDoc) return response(200, { ok: true, sent: 0, reason: "No recipient profile" });
    const recipientFields = fields(recipientDoc);
    const deviceTokens = [...new Set([
      str(recipientFields.fcmToken),
      ...strings(recipientFields.fcmTokens)
    ].filter((value) => value.length > 0))];
    if (deviceTokens.length === 0) {
      return response(200, { ok: true, sent: 0, reason: "No registered device tokens" });
    }

    const callerFields = fields(callerDoc);
    const callerName = (
      str(callerFields.fullName) ||
      str(callerFields.username) ||
      str(callerFields.displayName) ||
      "Your friend"
    ).slice(0, 100);

    let sent = 0;
    const failures: number[] = [];
    for (const deviceToken of deviceTokens) {
      const fcmRes = await fetch(`https://fcm.googleapis.com/v1/projects/${PROJECT_ID}/messages:send`, {
        method: "POST",
        headers: {
          Authorization: `Bearer ${token}`,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          message: {
            token: deviceToken,
            data: {
              type: "incoming_audio_call",
              callId,
              chatId,
              callerId: uid,
              recipientId: receiverId,
              callerName,
              title: "Incoming voice call",
              body: `${callerName} is calling you`
            },
            android: { priority: "HIGH", ttl: "60s" }
          }
        })
      });
      if (fcmRes.ok) sent++;
      else failures.push(fcmRes.status);
    }
    return response(200, { ok: true, sent, failed: failures.length });
  } catch (error) {
    console.error("send-call-push error", error);
    return response(500, { error: "Call push relay failed" });
  }
});