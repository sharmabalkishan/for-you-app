import { classifyFcm } from "../_shared/chat-push-policy.ts";
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";
import { importPKCS8, createRemoteJWKSet, jwtVerify, SignJWT } from "https://deno.land/x/jose@v5.9.6/index.ts";

const PROJECT_ID = "for-you-f6027";
const FIREBASE_ISSUER = `https://securetoken.google.com/${PROJECT_ID}`;
const GOOGLE_JWKS = createRemoteJWKSet(new URL("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"));
const TOKEN_URL = "https://oauth2.googleapis.com/token";

function response(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: {
      "Content-Type": "application/json",
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Headers": "authorization, content-type",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Cache-Control": "no-store",
    },
  });
}
function fields(doc: any) { return doc?.fields ?? {}; }
function str(v: any): string { return typeof v?.stringValue === "string" ? v.stringValue : ""; }
function strings(v: any): string[] {
  return (v?.arrayValue?.values ?? []).map((x: any) => x?.stringValue).filter((x: any) => typeof x === "string" && x.length > 0);
}

async function accessToken(sa: Record<string, string>): Promise<string> {
  const key = await importPKCS8(sa.private_key, "RS256");
  const assertion = await new SignJWT({
    scope: "https://www.googleapis.com/auth/datastore https://www.googleapis.com/auth/firebase.messaging",
  })
    .setProtectedHeader({ alg: "RS256", typ: "JWT" })
    .setIssuer(sa.client_email)
    .setSubject(sa.client_email)
    .setAudience(TOKEN_URL)
    .setIssuedAt()
    .setExpirationTime("1h")
    .sign(key);
  const tokenRes = await fetch(TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  const tokenData = await tokenRes.json().catch(() => ({}));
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

async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function sendDataPush(accessToken: string, deviceToken: string, data: Record<string, string>) {
  const fcmRes = await fetch(`https://fcm.googleapis.com/v1/projects/${PROJECT_ID}/messages:send`, {
    method: "POST",
    headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" },
    body: JSON.stringify({
      message: {
        token: deviceToken,
        data,
        android: { priority: "HIGH", ttl: "86400s" },
      },
    }),
  });
  const fcmData = await fcmRes.json().catch(() => ({}));
  const result = classifyFcm(fcmRes.ok, fcmRes.status, fcmData);
  if (result === "retry") throw new Error(`FCM delivery failed (${fcmRes.status})`);
  return result;
}

Deno.serve(async (req: Request) => {
  if (req.method === "OPTIONS") return response(200, { ok: true });
  if (req.method !== "POST") return response(405, { error: "Method not allowed" });
  try {
    const authHeader = req.headers.get("authorization") ?? "";
    const match = authHeader.match(/^Bearer\s+(.+)$/i);
    if (!match) return response(401, { error: "Firebase ID token required" });

    let uid: string;
    try {
      const { payload } = await jwtVerify(match[1], GOOGLE_JWKS, {
        issuer: FIREBASE_ISSUER,
        audience: PROJECT_ID,
      });
      uid = typeof payload.sub === "string" ? payload.sub : "";
    } catch (error) {
      // Only known token validation failures are 401; key fetch outages must remain retryable.
      const code = (error as { code?: string })?.code;
      if (code && ["ERR_JWT_EXPIRED", "ERR_JWT_CLAIM_VALIDATION_FAILED", "ERR_JWT_INVALID", "ERR_JWS_INVALID", "ERR_JWS_SIGNATURE_VERIFICATION_FAILED", "ERR_JOSE_ALG_NOT_ALLOWED", "ERR_JWKS_NO_MATCHING_KEY"].includes(code)) {
        return response(401, { error: "Invalid Firebase ID token" });
      }
      throw error;
    }
    if (!uid) return response(401, { error: "Invalid Firebase user" });

    const body = await req.json();
    const chatId = typeof body.chatId === "string" ? body.chatId : "";
    const messageId = typeof body.messageId === "string" ? body.messageId : "";
    if (!/^[A-Za-z0-9_-]{1,180}$/.test(chatId) || !/^[A-Za-z0-9_-]{1,180}$/.test(messageId)) {
      return response(400, { error: "Invalid chat or message ID" });
    }

    const raw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON") ?? "";
    if (!raw) return response(503, { error: "Push relay is not configured" });
    const sa = JSON.parse(raw);
    if (sa.project_id !== PROJECT_ID || !sa.client_email || !sa.private_key) {
      return response(503, { error: "Firebase service account configuration is invalid" });
    }

    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    if (!supabaseUrl || !serviceRoleKey) return response(503, { error: "Push deduplication is not configured" });
    const admin = createClient(supabaseUrl, serviceRoleKey, { auth: { persistSession: false, autoRefreshToken: false } });

    const token = await accessToken(sa);
    const [chat, message] = await Promise.all([
      firestoreDoc(token, `chats/${chatId}`),
      firestoreDoc(token, `chats/${chatId}/messages/${messageId}`),
    ]);
    if (!chat || !message) return response(404, { error: "Chat or message not found" });

    const chatFields = fields(chat);
    const messageFields = fields(message);
    const participants = strings(chatFields.participantUids);
    const senderId = str(messageFields.senderId);
    const receiverId = str(messageFields.receiverId);
    if (!/^[A-Za-z0-9_-]{1,128}$/.test(uid) || !/^[A-Za-z0-9_-]{1,128}$/.test(receiverId) ||
        senderId !== uid || !participants.includes(uid) || !participants.includes(receiverId) || receiverId === uid) {
      return response(403, { error: "Not authorized to notify this chat recipient" });
    }
    if (strings(chatFields.mutedBy).includes(receiverId) || strings(messageFields.readBy).includes(receiverId)) {
      return response(200, { ok: true, sent: 0, reason: "Notification not needed" });
    }

    const recipientDoc = await firestoreDoc(token, `users/${receiverId}`);
    if (!recipientDoc) return response(200, { ok: true, sent: 0, reason: "No recipient profile" });
    const userFields = fields(recipientDoc);
    if (userFields.notificationsEnabled?.booleanValue === false) {
      return response(200, { ok: true, sent: 0, reason: "Notifications disabled" });
    }
    const [recipientBlock, senderBlock, preference] = await Promise.all([
      firestoreDoc(token, `users/${receiverId}/blockedUsers/${uid}`),
      firestoreDoc(token, `users/${uid}/blockedUsers/${receiverId}`),
      firestoreDoc(token, `users/${receiverId}/inboxPreferences/${chatId}`),
    ]);
    if (recipientBlock || senderBlock || (str(chatFields.status) === "request" && fields(preference).declinedRequest?.booleanValue === true)) {
      return response(200, { ok: true, sent: 0, reason: "Notification not eligible" });
    }
    const tokenList = [...new Set([str(userFields.fcmToken), ...strings(userFields.fcmTokens)].filter(Boolean))];
    if (tokenList.length === 0) return response(200, { ok: true, sent: 0, reason: "No registered device tokens" });

    const messagePath = `chats/${chatId}/messages/${messageId}`;
    const { data: existing, error: existingError } = await admin
      .from("legacy_push_deliveries")
      .select("token_hash")
      .eq("message_path", messagePath);
    if (existingError) throw new Error("Unable to read push delivery history");
    const delivered = new Set((existing ?? []).map((row: any) => row.token_hash));

    const senderDoc = await firestoreDoc(token, `users/${uid}`);
    const senderName = (str(fields(senderDoc).fullName) || str(fields(senderDoc).displayName) || str(fields(senderDoc).name) || "For You").slice(0, 80);
    const messageType = str(messageFields.type);
    const messageText = str(messageFields.text).trim();
    const fallback: Record<string, string> = {
      photo: "Sent a photo",
      video: "Sent a video",
      gif: "Sent a GIF",
      location: "Shared a location",
      meme: "Sent a meme",
      voice: "Sent a voice message",
      shared_post: "Shared a post",
      story_share: "Shared a story",
      story_reply: "Replied to your story",
    };
    const messageBody = (messageText || fallback[messageType] || "New message").slice(0, 180);

    let sent = 0;
    for (const deviceToken of tokenList) {
      const tokenHash = await sha256(deviceToken);
      if (delivered.has(tokenHash)) continue;
      const status = await sendDataPush(token, deviceToken, {
        chatId,
        messageId,
        senderId: uid,
        recipientId: receiverId,
        title: senderName,
        body: messageBody,
        type: "chat_message",
      });
      const { error: saveError } = await admin.from("legacy_push_deliveries").upsert({
        message_path: messagePath,
        token_hash: tokenHash,
        status,
      }, { onConflict: "message_path,token_hash", ignoreDuplicates: true });
      if (saveError) throw new Error("Unable to record push delivery");
      delivered.add(tokenHash);
      if (status === "sent") sent++;
    }

    return response(200, { ok: true, sent, skipped: tokenList.length - sent });
  } catch (error) {
    console.error("send-chat-push error", error);
    return response(500, { error: "Push relay failed" });
  }
});