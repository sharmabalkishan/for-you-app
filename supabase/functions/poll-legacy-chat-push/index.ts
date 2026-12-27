import { classifyFcm, legacyEligible } from "../_shared/chat-push-policy.ts";
import "jsr:@supabase/functions-js/edge-runtime.d.ts";
import { createClient } from "npm:@supabase/supabase-js@2";
import { importPKCS8, SignJWT } from "https://deno.land/x/jose@v5.9.6/index.ts";

const PROJECT_ID = "for-you-f6027";
const TOKEN_URL = "https://oauth2.googleapis.com/token";
const PAGE_SIZE = 100;
const MAX_CHATS_PER_RUN = 500;
const MAX_MESSAGE_PAGES_PER_CHAT = 5;
const CHAT_LOOKBACK_MS = 15 * 60 * 1000;

function json(status: number, body: Record<string, unknown>) {
  return new Response(JSON.stringify(body), {
    status,
    headers: { "Content-Type": "application/json", "Cache-Control": "no-store" },
  });
}
function fields(doc: any) { return doc?.fields ?? {}; }
function str(v: any): string { return typeof v?.stringValue === "string" ? v.stringValue : ""; }
function strings(v: any): string[] {
  return (v?.arrayValue?.values ?? []).map((x: any) => x?.stringValue).filter((x: any) => typeof x === "string" && x.length > 0);
}
function timestamp(v: any): string { return typeof v?.timestampValue === "string" ? v.timestampValue : ""; }

async function firebaseAccessToken(sa: Record<string, string>): Promise<string> {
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
  const response = await fetch(TOKEN_URL, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded" },
    body: new URLSearchParams({
      grant_type: "urn:ietf:params:oauth:grant-type:jwt-bearer",
      assertion,
    }),
  });
  const payload = await response.json().catch(() => ({}));
  if (!response.ok || !payload.access_token) throw new Error("Firebase service-account authentication failed");
  return payload.access_token as string;
}

async function runFirestoreQuery(token: string, parent: string, structuredQuery: Record<string, unknown>) {
  const response = await fetch(
    `https://firestore.googleapis.com/v1/projects/${PROJECT_ID}/databases/(default)/documents:runQuery`,
    {
      method: "POST",
      headers: { Authorization: `Bearer ${token}`, "Content-Type": "application/json" },
      body: JSON.stringify({ parent, structuredQuery }),
    },
  );
  const payload = await response.json().catch(() => ({}));
  if (!response.ok) {
    console.error("Firestore query failed", response.status, JSON.stringify(payload).slice(0, 400));
    throw new Error(`Firestore query failed (${response.status})`);
  }
  return Array.isArray(payload) ? payload.map((row: any) => row?.document).filter(Boolean) : [];
}

async function recentChats(token: string) {
  const cutoff = new Date(Date.now() - CHAT_LOOKBACK_MS).toISOString();
  const parent = `projects/${PROJECT_ID}/databases/(default)/documents`;
  const query = {
    from: [{ collectionId: "chats" }],
    where: {
      fieldFilter: {
        field: { fieldPath: "updatedAt" },
        op: "GREATER_THAN_OR_EQUAL",
        value: { timestampValue: cutoff },
      },
    },
    orderBy: [
      { field: { fieldPath: "updatedAt" }, direction: "ASCENDING" },
      { field: { fieldPath: "__name__" }, direction: "ASCENDING" },
    ],
    limit: MAX_CHATS_PER_RUN,
  };
  return await runFirestoreQuery(token, parent, query);
}

async function chatMessages(token: string, chatId: string, cursor: { last_created_at: string; last_document_name: string | null }) {
  const parent = `projects/${PROJECT_ID}/databases/(default)/documents/chats/${chatId}`;
  const query: Record<string, unknown> = {
    from: [{ collectionId: "messages" }],
    where: {
      fieldFilter: {
        field: { fieldPath: "createdAt" },
        op: "GREATER_THAN_OR_EQUAL",
        value: { timestampValue: cursor.last_created_at },
      },
    },
    orderBy: [
      { field: { fieldPath: "createdAt" }, direction: "ASCENDING" },
      { field: { fieldPath: "__name__" }, direction: "ASCENDING" },
    ],
    limit: PAGE_SIZE,
  };
  if (cursor.last_document_name) {
    query.startAt = {
      values: [
        { timestampValue: cursor.last_created_at },
        { referenceValue: cursor.last_document_name },
      ],
      before: false,
    };
  }
  return await runFirestoreQuery(token, parent, query);
}

async function sha256(value: string): Promise<string> {
  const digest = await crypto.subtle.digest("SHA-256", new TextEncoder().encode(value));
  return Array.from(new Uint8Array(digest)).map((b) => b.toString(16).padStart(2, "0")).join("");
}

async function sendDataPush(accessToken: string, deviceToken: string, data: Record<string, string>) {
  const response = await fetch(`https://fcm.googleapis.com/v1/projects/${PROJECT_ID}/messages:send`, {
    method: "POST",
    headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" },
    body: JSON.stringify({ message: { token: deviceToken, data, android: { priority: "HIGH", ttl: "86400s" } } }),
  });
  const payload = await response.json().catch(() => ({}));
  const result = classifyFcm(response.ok, response.status, payload);
  if (result === "retry") throw new Error(`FCM delivery failed (${response.status})`);
  return result;
}

Deno.serve(async (req: Request) => {
  if (req.method !== "POST") return json(405, { error: "POST required" });
  try {
    const cronSecret = req.headers.get("x-cron-secret") ?? "";
    if (cronSecret.length < 32) return json(401, { error: "Unauthorized" });

    const supabaseUrl = Deno.env.get("SUPABASE_URL") ?? "";
    const serviceRoleKey = Deno.env.get("SUPABASE_SERVICE_ROLE_KEY") ?? "";
    if (!supabaseUrl || !serviceRoleKey) return json(503, { error: "Database admin client is not configured" });
    const admin = createClient(supabaseUrl, serviceRoleKey, { auth: { persistSession: false, autoRefreshToken: false } });
    const { data: authorized, error: authError } = await admin.rpc("verify_legacy_push_cron_secret", { candidate: cronSecret });
    if (authError || authorized !== true) return json(401, { error: "Unauthorized" });

    const { data: locked, error: lockError } = await admin.rpc("acquire_legacy_push_lock");
    if (lockError) throw new Error("Unable to acquire notification worker lock");
    if (locked !== true) return json(200, { ok: true, busy: true });

    try {
      const raw = Deno.env.get("FIREBASE_SERVICE_ACCOUNT_JSON") ?? "";
      if (!raw) throw new Error("Firebase push service is not configured");
      const sa = JSON.parse(raw);
      if (sa.project_id !== PROJECT_ID || !sa.client_email || !sa.private_key) {
        throw new Error("Firebase service-account configuration is invalid");
      }
      const accessToken = await firebaseAccessToken(sa);
      const requestBody = await req.json().catch(() => ({}));
      if (requestBody?.action === "fcm-smoke") {
        const smoke = await fetch(`https://fcm.googleapis.com/v1/projects/${PROJECT_ID}/messages:send`, {
          method: "POST",
          headers: { Authorization: `Bearer ${accessToken}`, "Content-Type": "application/json" },
          body: JSON.stringify({
            message: {
              token: "for-you-invalid-fcm-smoke-token",
              data: { type: "diagnostic", title: "For You", body: "Connectivity check" },
              android: { priority: "HIGH", ttl: "60s" },
            },
          }),
        });
        const smokePayload = await smoke.json().catch(() => ({}));
        const fcmCode = smokePayload?.error?.status ?? "unknown";
        if (smoke.status === 404 || fcmCode === "UNREGISTERED" || fcmCode === "INVALID_ARGUMENT") {
          return json(200, { ok: true, firebaseOAuth: "accepted", fcmApi: "reachable", testTokenRejected: true });
        }
        if (smoke.status === 401 || smoke.status === 403) {
          return json(503, { ok: false, firebaseOAuth: "accepted", fcmApi: "permission-or-api-error", status: smoke.status, code: fcmCode });
        }
        return json(smoke.status, { ok: false, fcmApi: "unexpected-response", status: smoke.status, code: fcmCode });
      }
      const chats = await recentChats(accessToken);
      const cache = new Map<string, any | null>();
      const getCachedDoc = async (path: string) => {
        if (!cache.has(path)) {
          const url = `https://firestore.googleapis.com/v1/projects/${PROJECT_ID}/databases/(default)/documents/${path}`;
          const response = await fetch(url, { headers: { Authorization: `Bearer ${accessToken}` } });
          if (response.status === 404) cache.set(path, null);
          else if (!response.ok) throw new Error(`Firestore profile read failed (${response.status})`);
          else cache.set(path, await response.json());
        }
        return cache.get(path);
      };

      let chatsScanned = 0;
      let messagesProcessed = 0;
      let pushesSent = 0;
      let skipped = 0;

      for (const chat of chats) {
        const chatName = String(chat.name ?? "");
        const chatId = chatName.split("/documents/chats/")[1] ?? "";
        if (!/^[A-Za-z0-9_-]{1,180}$/.test(chatId)) continue;
        chatsScanned++;

        const chatFields = fields(chat);
        const participants = strings(chatFields.participantUids);
        if (participants.length !== 2) continue;

        const { data: savedCursor, error: cursorReadError } = await admin
          .from("legacy_push_chat_cursors")
          .select("last_created_at,last_document_name")
          .eq("chat_id", chatId)
          .maybeSingle();
        if (cursorReadError) throw new Error("Unable to read chat notification cursor");

        let cursor = savedCursor
          ? {
              last_created_at: savedCursor.last_created_at as string,
              last_document_name: (savedCursor.last_document_name as string | null) ?? null,
            }
          : {
              last_created_at: new Date(Date.now() - 5 * 60 * 1000).toISOString(),
              last_document_name: null,
            };

        const advance = async (createdAt: string, docName: string | null) => {
          cursor = { last_created_at: createdAt, last_document_name: docName };
          const { error } = await admin.from("legacy_push_chat_cursors").upsert({
            chat_id: chatId,
            last_created_at: createdAt,
            last_document_name: docName,
          }, { onConflict: "chat_id" });
          if (error) throw new Error("Unable to save chat notification cursor");
        };

        for (let page = 0; page < MAX_MESSAGE_PAGES_PER_CHAT; page++) {
          const docs = await chatMessages(accessToken, chatId, cursor);
          if (docs.length === 0) break;

          for (const doc of docs) {
            const docName = String(doc.name ?? "");
            const docPath = docName.split("/documents/")[1] ?? "";
            const createdAt = timestamp(fields(doc).createdAt);
            const messageId = docName.split("/").at(-1) ?? "";
            const mf = fields(doc);

            if (!createdAt || !messageId) {
              skipped++;
              continue;
            }

            const senderId = str(mf.senderId);
            const receiverId = str(mf.receiverId);
            if (!/^[A-Za-z0-9_-]{1,128}$/.test(senderId) || !/^[A-Za-z0-9_-]{1,128}$/.test(receiverId) || senderId === receiverId ||
                !participants.includes(senderId) || !participants.includes(receiverId) ||
                strings(chatFields.mutedBy).includes(receiverId) || strings(mf.readBy).includes(receiverId)) {
              await advance(createdAt, docName);
              skipped++;
              continue;
            }

            const [recipient, sender] = await Promise.all([
              getCachedDoc(`users/${receiverId}`),
              getCachedDoc(`users/${senderId}`),
            ]);
            const recipientFields = fields(recipient);
            if (!recipient || recipientFields.notificationsEnabled?.booleanValue === false) {
              await advance(createdAt, docName);
              skipped++;
              continue;
            }
            const [recipientBlock, senderBlock, preference] = await Promise.all([
              getCachedDoc(`users/${receiverId}/blockedUsers/${senderId}`),
              getCachedDoc(`users/${senderId}/blockedUsers/${receiverId}`),
              getCachedDoc(`users/${receiverId}/inboxPreferences/${chatId}`),
            ]);
            if (!legacyEligible(!!recipient, recipientFields.notificationsEnabled?.booleanValue,
              !!recipientBlock || !!senderBlock, str(chatFields.status), fields(preference).declinedRequest?.booleanValue === true)) {
              await advance(createdAt, docName);
              skipped++;
              continue;
            }
            const deviceTokens = [...new Set([
              str(recipientFields.fcmToken),
              ...strings(recipientFields.fcmTokens),
            ].filter(Boolean))];

            if (deviceTokens.length === 0) {
              await advance(createdAt, docName);
              skipped++;
              continue;
            }

            const { data: existing, error: existingError } = await admin
              .from("legacy_push_deliveries")
              .select("token_hash")
              .eq("message_path", docPath);
            if (existingError) throw new Error("Unable to read notification delivery history");
            const delivered = new Set((existing ?? []).map((row: any) => row.token_hash));

            const messageType = str(mf.type);
            const messageText = str(mf.text).trim();
            const fallback: Record<string, string> = {
              photo: "Sent a photo",
              video: "Sent a video",
              gif: "Sent a GIF",
              location: "Shared a location",
              meme: "Sent a meme",
              voice: "Sent a voice message",
            };
            const body = (messageText || fallback[messageType] || "New message").slice(0, 180);
            const senderFields = fields(sender);
            const title = (str(senderFields.fullName) || str(senderFields.displayName) || str(senderFields.name) || "For You").slice(0, 80);

            for (const deviceToken of deviceTokens) {
              const tokenHash = await sha256(deviceToken);
              if (delivered.has(tokenHash)) continue;
              const deliveryStatus = await sendDataPush(accessToken, deviceToken, {
                chatId,
                messageId,
                senderId,
                recipientId: receiverId,
                title,
                body,
                type: "chat_message",
              });
              const { error: insertError } = await admin.from("legacy_push_deliveries").upsert({
                message_path: docPath,
                token_hash: tokenHash,
                status: deliveryStatus,
              }, { onConflict: "message_path,token_hash", ignoreDuplicates: true });
              if (insertError) throw new Error("Unable to record notification delivery");
              delivered.add(tokenHash);
              if (deliveryStatus === "sent") pushesSent++;
            }

            await advance(createdAt, docName);
            messagesProcessed++;
          }
          if (docs.length < PAGE_SIZE) break;
        }
      }

      const { error: cleanupError } = await admin.from("legacy_push_deliveries")
        .delete()
        .lt("delivered_at", new Date(Date.now() - 30 * 24 * 60 * 60 * 1000).toISOString());
      if (cleanupError) console.error("Old notification history cleanup skipped");

      return json(200, { ok: true, chatsScanned, messagesProcessed, pushesSent, skipped });
    } finally {
      await admin.rpc("release_legacy_push_lock");
    }
  } catch (error) {
    console.error("legacy chat push worker failed", error);
    return json(500, { error: "Legacy chat push worker failed" });
  }
});