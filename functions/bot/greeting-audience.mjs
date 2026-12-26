import {eligibleRealGreetingUser} from "./policy.mjs";

// Bound daily spend: at most 250 real recipients × 6 greetings × 2 writes = 3,000 writes/day.
// Never silently send to a partial audience if a safety cap is exceeded.
export const MAX_REAL_RECIPIENTS=250;
export async function findRealGreetingRecipients(db,auth){
  const docs=(await db.collection("users").where("profileCompleted","==",true)
    .select("userId","profileCompleted","isBot","botId","voiceScheduleEnabled","voiceMuted","notificationsEnabled")
    .limit(1001).get()).docs;
  if(docs.length>1000)throw new Error("Greeting profile scan exceeds free-tier safety cap");
  const candidates=docs.filter(d=>eligibleRealGreetingUser(d.data(),d.id)).map(d=>d.id);
  const verified=[];
  for(let i=0;i<candidates.length;i+=100){
    const ids=candidates.slice(i,i+100);
    const {users}=await auth.getUsers(ids.map(uid=>({uid})));
    for(const u of users)if(!u.disabled&&ids.includes(u.uid))verified.push(u.uid);
  }
  if(verified.length>MAX_REAL_RECIPIENTS)throw new Error("Real greeting audience exceeds free-tier safety cap of 250; no partial broadcast");
  return [...new Set(verified)].sort();
}
