import {initializeApp,applicationDefault} from "firebase-admin/app";
import {getAuth} from "firebase-admin/auth";
import {getFirestore,FieldValue} from "firebase-admin/firestore";
import {getMessaging} from "firebase-admin/messaging";
import {notifyScheduledAi} from "./scheduled-ai-alert.mjs";
import {runSchedule} from "./runner.mjs";
import {freshCommonsPhotos} from "./photo-source.mjs";
import {validUid,OFFICIAL_UIDS,greetingSlot} from "./policy.mjs";
import {findRealGreetingRecipients} from "./greeting-audience.mjs";

const projectId="for-you-f6027";
const parseList=value=>(value||"").split(",").map(v=>v.trim()).filter(Boolean);
const flags={
  applyPosts:process.env.BOT_APPLY_POSTS==="true",
  applyGreetings:process.env.BOT_APPLY_GREETINGS==="true",
};
const checkPosts=process.env.BOT_CHECK_POSTS==="true"||flags.applyPosts;
const checkGreetings=process.env.BOT_CHECK_GREETINGS==="true"||flags.applyGreetings;
const mode=process.env.BOT_RUN_MODE||"hourly";
if(!["hourly","night"].includes(mode))throw new Error("Invalid run mode");
const audience=process.env.BOT_GREETING_AUDIENCE||"explicit";
if(!["explicit","all-real"].includes(audience))throw new Error("Invalid greeting audience");
let recipientUids=[...new Set(parseList(process.env.BOT_GREETING_UIDS))];
if(recipientUids.length>50||recipientUids.some(uid=>!validUid(uid)))throw new Error("Greeting recipient list is invalid or exceeds the free-tier safety cap of 50");
if(flags.applyGreetings&&audience==="explicit"&&recipientUids.length===0)throw new Error("No opted-in greeting recipient configured");
const app=initializeApp({projectId,credential:applicationDefault()});
const db=getFirestore(app);
const verifyBot=async(bot,uid)=>{
  const [account,snapshot]=await Promise.all([getAuth(app).getUser(uid),db.collection("users").doc(uid).get()]);
  const profile=snapshot.data();
  if(account.disabled||profile?.userId!==uid||profile?.isBot!==true||
     (typeof profile.botId==="string"&&profile.botId!==bot.id)||
     (profile.fullName||"").trim().toLowerCase()!==bot.name.toLowerCase()||
     typeof profile.username!=="string"||!profile.username.trim())throw new Error("Dedicated matching bot account required");
  return profile;
};
try{
  const audit=process.env.BOT_AUDIT_GREETING_RECIPIENTS==="true",now=new Date();
  if(audit&&(flags.applyPosts||flags.applyGreetings))throw new Error("Recipient audit must not write");
  let audienceFailed=false;
  if(audience==="all-real"&&(audit||checkGreetings&&greetingSlot(now))){
    try{
      recipientUids=await findRealGreetingRecipients(db,getAuth(app));
      console.log("Verified real greeting recipients:",recipientUids.length);
    }catch(error){
      const safeMessage=/safety cap/.test(error.message||"")?error.message:(error.code||error.name||"unknown");
      console.error("Greeting audience unavailable:",safeMessage);
      audienceFailed=true;recipientUids=[];
    }
  }
  if(audit&&!audienceFailed)console.log("GREETING_AUDIENCE_AUDIT_OK");
  const failures=await runSchedule({
    db,verifyBot,botUids:{sanvi:process.env.SANVI_BOT_UID||OFFICIAL_UIDS.sanvi,jordan:process.env.JORDAN_BOT_UID||OFFICIAL_UIDS.jordan},
    allowedHosts:new Set(parseList(process.env.BOT_ALLOWED_MEDIA_HOSTS).map(v=>v.toLowerCase())),
    recipientUids,audience,mode,now,stamp:()=>FieldValue.serverTimestamp(),checkPosts,checkGreetings,notifyGreeting:delivery=>notifyScheduledAi(getMessaging(app),delivery),findPhotos:freshCommonsPhotos,...flags
  });
  if(failures||audienceFailed)process.exitCode=1;
}catch(error){
  console.error("Bot scheduling failed:",error.code||error.name||"unknown");
  process.exitCode=1;
}
