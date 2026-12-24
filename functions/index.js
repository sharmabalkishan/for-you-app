const { onDocumentCreated } = require("firebase-functions/v2/firestore");
const { initializeApp } = require("firebase-admin/app");
const { getFirestore } = require("firebase-admin/firestore");
const { getMessaging } = require("firebase-admin/messaging");
const logger = require("firebase-functions/logger");
const { defineSecret } = require("firebase-functions/params");
const { onCall, HttpsError } = require("firebase-functions/v2/https");

initializeApp();

const db = getFirestore();

/**
 * Sends a push for every newly-created chat message in the shared canonical
 * chats/{chatId}/messages/{messageId} path. It deliberately supports both
 * current and older app payloads: receiverId is preferred, with participant
 * IDs from the message or parent chat as a fallback.
 *
 * No client/Admin credentials are stored in this repository. The Admin SDK
 * runs only in the trusted Firebase Functions environment.
 */
exports.notifyChatMessageCreated = onDocumentCreated(
  {
    document: "chats/{chatId}/messages/{messageId}",
    retry: true,
  },
  async (event) => {
    const message = event.data?.data();
    if (!message) return;

    const chatId = event.params.chatId;
    const senderId = typeof message.senderId === "string" ? message.senderId : "";
    if (!senderId) {
      logger.warn("Skipping chat push: message has no senderId", {
        chatId,
        messageId: event.params.messageId,
      });
      return;
    }

    const chatSnap = await db.collection("chats").doc(chatId).get();
    const chat = chatSnap.exists ? chatSnap.data() : {};
    const participantIds = [
      ...(Array.isArray(message.participantUids) ? message.participantUids : []),
      ...(Array.isArray(chat?.participantUids) ? chat.participantUids : []),
    ].filter((uid) => typeof uid === "string" && uid.length > 0);

    const explicitReceiver =
      typeof message.receiverId === "string" ? message.receiverId : "";
    const receiverIds = explicitReceiver && explicitReceiver !== senderId
      ? [explicitReceiver]
      : [...new Set(participantIds.filter((uid) => uid !== senderId))];

    if (receiverIds.length === 0) {
      logger.warn("Skipping chat push: no recipient could be resolved", {
        chatId,
        messageId: event.params.messageId,
      });
      return;
    }

    const senderSnap = await db.collection("users").doc(senderId).get();
    const sender = senderSnap.exists ? senderSnap.data() : {};
    const senderName =
      sender?.fullName || sender?.username || sender?.displayName || "New message";

    const preview = getMessagePreview(message);
    const tokens = new Set();

    for (const receiverId of receiverIds) {
      const userSnap = await db.collection("users").doc(receiverId).get();
      if (!userSnap.exists) continue;
      const user = userSnap.data() || {};

      // Current clients save fcmToken. fcmTokens is accepted for future
      // multi-device support without requiring old clients to be upgraded.
      if (typeof user.fcmToken === "string" && user.fcmToken.trim()) {
        tokens.add(user.fcmToken.trim());
      }
      if (Array.isArray(user.fcmTokens)) {
        for (const token of user.fcmTokens) {
          if (typeof token === "string" && token.trim()) tokens.add(token.trim());
        }
      }
    }

    if (tokens.size === 0) {
      logger.info("No registered FCM token for chat recipient", { chatId });
      return;
    }

    const tokenList = [...tokens];
    const result = await getMessaging().sendEachForMulticast({
      tokens: tokenList,
      data: {
        type: "chat_message",
        chatId,
        senderId,
        messageId: event.params.messageId,
        title: String(senderName).slice(0, 100),
        body: String(preview).slice(0, 300),
      },
      android: {
        priority: "high",
      },
    });

    const invalidTokens = [];
    result.responses.forEach((response, index) => {
      if (!response.success) {
        const code = response.error?.code || "";
        if (
          code === "messaging/registration-token-not-registered" ||
          code === "messaging/invalid-registration-token"
        ) {
          invalidTokens.push(tokenList[index]);
        } else {
          logger.warn("FCM delivery failed", { code, chatId });
        }
      }
    });

    // Remove only invalid tokens; never delete user accounts, profiles, chats,
    // messages, or other user-owned data.
    if (invalidTokens.length > 0) {
      for (const receiverId of receiverIds) {
        const userRef = db.collection("users").doc(receiverId);
        const snap = await userRef.get();
        if (!snap.exists) continue;
        const user = snap.data() || {};
        const patch = {};
        if (invalidTokens.includes(user.fcmToken)) patch.fcmToken = null;
        if (Array.isArray(user.fcmTokens)) {
          patch.fcmTokens = user.fcmTokens.filter((token) => !invalidTokens.includes(token));
        }
        if (Object.keys(patch).length > 0) await userRef.update(patch);
      }
    }

    logger.info("Chat push processed", {
      chatId,
      recipientCount: receiverIds.length,
      tokenCount: tokenList.length,
      successCount: result.successCount,
      failureCount: result.failureCount,
    });
  }
);

function getMessagePreview(message) {
  const type = typeof message.type === "string" ? message.type : "text";
  if (type === "photo") return "Sent a photo";
  if (type === "video") return "Shared a video";
  if (type === "gif") return "Sent a GIF";
  if (type === "location") return "Shared a location";
  if (type === "meme") return "Sent a meme";
  if (type === "voice" || type === "audio") return "Sent a voice message";
  if (type === "game_invite") return "Sent a game invite";
  const text = typeof message.text === "string" ? message.text.trim() : "";
  return text ? text.slice(0, 300) : "New message";
}


/**
 * Alerts the receiver when a voice-only call is created. The notification is
 * data-only so the Android client can open the correct chat and render its
 * incoming-call experience. No call media or credentials are sent in FCM.
 */
exports.notifyIncomingAudioCallCreated = onDocumentCreated(
  {
    document: "calls/{callId}",
    retry: true,
  },
  async (event) => {
    const call = event.data?.data();
    if (!call || call.callType !== "audio" || call.status !== "ringing") return;

    const receiverId = typeof call.receiverId === "string" ? call.receiverId : "";
    const callerId = typeof call.callerId === "string" ? call.callerId : "";
    const chatId = typeof call.chatId === "string" ? call.chatId : "";
    if (!receiverId || !callerId || !chatId || receiverId === callerId) {
      logger.warn("Skipping incoming-call push: invalid call participants", {
        callId: event.params.callId,
      });
      return;
    }

    const [receiverSnap, callerSnap] = await Promise.all([
      db.collection("users").doc(receiverId).get(),
      db.collection("users").doc(callerId).get(),
    ]);
    if (!receiverSnap.exists) return;

    const receiver = receiverSnap.data() || {};
    const caller = callerSnap.exists ? callerSnap.data() || {} : {};
    const tokens = new Set();
    if (typeof receiver.fcmToken === "string" && receiver.fcmToken.trim()) {
      tokens.add(receiver.fcmToken.trim());
    }
    if (Array.isArray(receiver.fcmTokens)) {
      for (const token of receiver.fcmTokens) {
        if (typeof token === "string" && token.trim()) tokens.add(token.trim());
      }
    }
    if (tokens.size === 0) {
      logger.info("No registered FCM token for incoming-call recipient", {
        callId: event.params.callId,
      });
      return;
    }

    const callerName = String(
      caller.fullName || caller.username || caller.displayName || "Your friend"
    ).slice(0, 100);
    const result = await getMessaging().sendEachForMulticast({
      tokens: [...tokens],
      data: {
        type: "incoming_audio_call",
        callId: event.params.callId,
        chatId,
        callerId,
        title: "Incoming voice call",
        body: callerName + " is calling you",
      },
      android: { priority: "high" },
    });

    logger.info("Incoming voice-call push processed", {
      callId: event.params.callId,
      tokenCount: tokens.size,
      successCount: result.successCount,
      failureCount: result.failureCount,
    });
  }
);


// Cloudflare TURN credentials are generated only on the trusted server.
// Never place TURN_KEY_ID or TURN_KEY_API_TOKEN in the Android app or source.
const turnKeyId = defineSecret("TURN_KEY_ID");
const turnKeyApiToken = defineSecret("TURN_KEY_API_TOKEN");

exports.getVoiceCallIceServers = onCall(
  {
    secrets: [turnKeyId, turnKeyApiToken],
    timeoutSeconds: 15,
    memory: "256MiB",
  },
  async (request) => {
    if (!request.auth?.uid) {
      throw new HttpsError("unauthenticated", "Sign in before requesting call credentials.");
    }

    const keyId = turnKeyId.value();
    const keySecret = turnKeyApiToken.value();
    if (!keyId || !keySecret) {
      logger.error("TURN credentials are not configured.");
      throw new HttpsError("failed-precondition", "Voice relay service is not configured.");
    }

    let response;
    try {
      response = await fetch(
        `https://rtc.live.cloudflare.com/v1/turn/keys/${encodeURIComponent(keyId)}/credentials/generate-ice-servers`,
        {
          method: "POST",
          headers: {
            Authorization: `Bearer ${keySecret}`,
            "Content-Type": "application/json",
          },
          body: JSON.stringify({ ttl: 3600 }),
          signal: AbortSignal.timeout(10000),
        }
      );
    } catch (error) {
      logger.warn("TURN credential provider request failed.", {
        uid: request.auth.uid,
        message: error?.message || "network error",
      });
      throw new HttpsError("unavailable", "Could not prepare secure voice-call networking.");
    }

    if (!response.ok) {
      logger.error("TURN provider rejected credential request.", {
        status: response.status,
        uid: request.auth.uid,
      });
      throw new HttpsError("unavailable", "Secure voice-call networking is temporarily unavailable.");
    }

    const payload = await response.json();
    if (!Array.isArray(payload?.iceServers) || payload.iceServers.length === 0) {
      logger.error("TURN provider returned an invalid ICE server response.");
      throw new HttpsError("internal", "Voice relay returned an invalid configuration.");
    }

    // Return only the short-lived ICE server configuration. The long-lived
    // Cloudflare key secret is never returned to the caller.
    return { iceServers: payload.iceServers, expiresInSeconds: 3600 };
  }
);
