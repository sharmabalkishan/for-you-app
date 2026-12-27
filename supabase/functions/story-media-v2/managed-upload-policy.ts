export const CLEANUP_GRACE_MS=180_000;
export function cleanupAllowed(state:string|undefined,cancelledAt:string|undefined,now:number,legacyDraft=false):boolean{
  if(state==="deleting")return true;
  if(legacyDraft&&state==="draft")return true;
  if(state!=="cancelling")return false;
  const time=Date.parse(cancelledAt??"");
  return Number.isFinite(time)&&now>=time&&now-time>=CLEANUP_GRACE_MS;
}
export function afterUploadDisposition(state:string):"keep"|"remove"|"retry"{
  if(state==="draft"||state==="active")return "keep";
  if(["cancelling","deleting","missing"].includes(state))return "remove";
  // A denied/failed marker read is not proof that deleting a newly written object is safe.
  return "retry";
}
