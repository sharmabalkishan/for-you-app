// RFC-style HTTP status alone does not prove an FCM token is invalid.
export function classifyFcm(ok: boolean, status: number, payload: unknown): "sent" | "invalid_token" | "retry" {
  if (ok) return "sent";
  if (!payload || typeof payload !== "object") return "retry";
  const error = (payload as { error?: { status?: string; details?: unknown[] } }).error;
  const details = Array.isArray(error?.details) ? error.details : [];
  const unregistered = details.some((entry) => {
    if (!entry || typeof entry !== "object") return false;
    const detail = entry as Record<string, unknown>;
    return detail["@type"] === "type.googleapis.com/google.firebase.fcm.v1.FcmError" &&
      detail.errorCode === "UNREGISTERED";
  });
  return status === 404 && (unregistered || error?.status === "UNREGISTERED") ? "invalid_token" : "retry";
}
export function legacyEligible(recipientExists: boolean, enabled: boolean | undefined, blocked: boolean, status: string, declined: boolean): boolean {
  return recipientExists && enabled !== false && !blocked && !(status === "request" && declined);
}
