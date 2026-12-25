import {initializeApp,applicationDefault} from "firebase-admin/app";
import {getAuth} from "firebase-admin/auth";
import {getFirestore,FieldValue} from "firebase-admin/firestore";
import {hourBucket,validMedia,postData} from "./policy.mjs";

const projectId="for-you-f6027";
const uid=process.env.BOT_UID;
const allowedHosts=new Set((process.env.BOT_ALLOWED_MEDIA_HOSTS||"").split(",").map(x=>x.trim().toLowerCase()).filter(Boolean));
const apply=process.env.BOT_APPLY==="true";
if(!uid || !/^[A-Za-z0-9_-]{1,128}$/.test(uid) || !allowedHosts.size) {
  console.log("Bot configuration missing: set BOT_UID and BOT_ALLOWED_MEDIA_HOSTS. No data changed.");
  process.exit(0);
}
initializeApp({projectId,credential:applicationDefault()});
const db=getFirestore();
try {
  const authUser=await getAuth().getUser(uid);
  const profile=await db.collection("users").doc(uid).get();
  if(authUser.disabled || profile.data()?.isBot!==true || profile.data()?.userId!==uid) throw new Error("Verified dedicated bot account required");
  const bucket=hourBucket(),lock=db.collection("botRuns").doc(bucket);
  const post=db.collection("posts").doc("hourly_bot_"+bucket);
  const queue=db.collection("botMediaQueue").where("state","==","ready").limit(50);
  if(!apply){
    const [existing,items]=await Promise.all([lock.get(),queue.get()]);
    console.log(JSON.stringify({mode:"dry-run",alreadyPosted:existing.exists,approvedAvailable:items.docs.filter(d=>validMedia(d.data(),allowedHosts)).length}));
  }else{
    const result=await db.runTransaction(async tx=>{
      const [prior,existingPost]=await Promise.all([tx.get(lock),tx.get(post)]);
      if(prior.exists||existingPost.exists)return "already posted";
      const items=await tx.get(queue);
      const next=items.docs.find(d=>validMedia(d.data(),allowedHosts));
      if(!next)return "approved queue empty";
      const t=FieldValue.serverTimestamp();
      tx.create(post,postData(next.data(),profile.data(),uid,t));
      tx.create(lock,{hourBucket:bucket,postId:post.id,queueId:next.id,createdAt:t});
      tx.update(next.ref,{state:"used",used:true,usedAt:t,postId:post.id});
      return "one approved post published";
    });
    console.log(result);
  }
}catch(error){
  // Do not print media URLs, credentials, prompts, message text, or user IDs.
  console.error("Hourly bot job failed:",error.code||error.name||"unknown");
  process.exitCode=1;
}
