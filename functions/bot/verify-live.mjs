// Read-only production audit. Never write documents or log UIDs, URLs, chat contents or credentials.
import {initializeApp,applicationDefault} from "firebase-admin/app";
import {getAuth} from "firebase-admin/auth";
import {getFirestore} from "firebase-admin/firestore";
import {BOTS,OFFICIAL_UIDS,validUid,validMedia,hourBucket,eligibleGreetingUser} from "./policy.mjs";

const app=initializeApp({projectId:"for-you-f6027",credential:applicationDefault()});
const db=getFirestore(app);
const auth=getAuth(app);
const parseList=value=>(value||"").split(",").map(x=>x.trim()).filter(Boolean);
const hosts=new Set(parseList(process.env.BOT_ALLOWED_MEDIA_HOSTS).map(x=>x.toLowerCase()));
const optedIn=[...new Set(parseList(process.env.BOT_GREETING_UIDS))];
const uidByBot={sanvi:process.env.SANVI_BOT_UID||OFFICIAL_UIDS.sanvi,jordan:process.env.JORDAN_BOT_UID||OFFICIAL_UIDS.jordan};
const checks={project:"for-you-f6027",firestoreReadable:false,botPostingEnabled:process.env.BOT_POSTING_ENABLED==="true",
  botGreetingEnabled:process.env.BOT_GREETING_ENABLED==="true",allowedMediaHostsConfigured:hosts.size>0,
  distinctBotUidsConfigured:BOTS.every(b=>validUid(uidByBot[b.id]))&&uidByBot.sanvi!==uidByBot.jordan,
  configuredGreetingRecipients:optedIn.length,greetingRecipientListValid:optedIn.length<=50&&optedIn.every(validUid),bots:{}};
let failed=false;
try{
  // Only read the small dedicated bot subset; do not download ordinary user profiles.
  const candidates=await db.collection("users").where("isBot","==",true).limit(30)
    .select("userId","isBot","botId","fullName","username").get();
  checks.firestoreReadable=true;
  for(const bot of BOTS){
    const info={configuredUid:validUid(uidByBot[bot.id]),matchingBotProfiles:0,verifiedAuthAccount:false,readyPoolDocs:0,approvedUsablePoolDocs:0};
    checks.bots[bot.id]=info;
    const matching=candidates.docs.filter(d=>{
      const p=d.data();
      return p.isBot===true&&p.userId===d.id&&typeof p.fullName==="string"&&p.fullName.trim().toLowerCase()===bot.name.toLowerCase()&&
        (typeof p.botId!=="string"||p.botId===bot.id)&&typeof p.username==="string"&&p.username.trim().length>0;
    });
    info.matchingBotProfiles=matching.length;
    const configured=matching.find(d=>d.id===uidByBot[bot.id]);
    const candidate=configured||(matching.length===1?matching[0]:null);
    if(candidate){
      try{info.verifiedAuthAccount=!(await auth.getUser(candidate.id)).disabled;}
      catch(error){info.authCheckError=String(error.code||error.name||"unknown");}
    }
    info.configuredUidMatchesVerifiedProfile=Boolean(configured&&info.verifiedAuthAccount);
    const queue=await db.collection("botMediaQueue").where("botId","==",bot.id).where("state","==","ready").limit(100).get();
    info.readyPoolDocs=queue.size;
    info.approvedUsablePoolDocs=queue.docs.filter(d=>validMedia(d.data(),bot.id,hosts,hourBucket())).length;
  }
  if(checks.greetingRecipientListValid){
    const totals={eligibleSanviChats:0,eligibleJordanChats:0,invalidOrDisabledProfiles:0};
    for(const uid of optedIn){
      const p=await db.collection("users").doc(uid).get();
      if(!eligibleGreetingUser(p.data())){totals.invalidOrDisabledProfiles++;continue;}
      for(const bot of BOTS){
        // Check existence only, not message text. No personal identifiers in output.
        const q=await p.ref.collection("aiChats").doc(bot.id).collection("messages")
          .where("role","==","user").limit(1).select("role").get();
        if(!q.empty)totals[bot.id==="sanvi"?"eligibleSanviChats":"eligibleJordanChats"]++;
      }
    }
    checks.greetings=totals;
  }
}catch(error){
  checks.auditError=String(error.code||error.name||"unknown");
  failed=true;
}
const postReady=checks.firestoreReadable&&checks.distinctBotUidsConfigured&&BOTS.every(b=>checks.bots[b.id]?.configuredUidMatchesVerifiedProfile&&checks.bots[b.id]?.approvedUsablePoolDocs>0);
const greetingReady=checks.firestoreReadable&&checks.greetingRecipientListValid&&optedIn.length>0&&checks.greetings?.eligibleSanviChats>0&&checks.greetings?.eligibleJordanChats>0;
console.log("READ_ONLY_AUDIT "+JSON.stringify({...checks,postReady:Boolean(postReady),greetingReady:Boolean(greetingReady)}));
if(failed)process.exitCode=1;
