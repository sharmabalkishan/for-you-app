import {BOTS,validUid,hourBucket,greetingSlot,chooseMedia,postData,greetingText,eligibleGreetingUser,eligibleRealGreetingUser,OFFICIAL_UIDS} from "./policy.mjs";

/** One media post per bot per IST hour; transaction also rotates or consumes its approved queue. */
export async function publishBot({db,bot,uid,profile,allowedHosts,bucket,stamp,apply}){
  const id="hourly_"+bot.id+"_"+bucket;
  const lock=db.collection("botRuns").doc(id);
  const post=db.collection("posts").doc(id);
  const queue=db.collection("botMediaQueue").where("botId","==",bot.id).where("state","==","ready").limit(100);
  if(!apply){
    const [prior,existing,items]=await Promise.all([lock.get(),post.get(),queue.get()]);
    return prior.exists||existing.exists?"already posted":chooseMedia(items.docs,bot.id,allowedHosts,bucket)?"approved media available":"approved media pool empty";
  }
  return db.runTransaction(async tx=>{
    const [prior,existing]=await Promise.all([tx.get(lock),tx.get(post)]);
    if(prior.exists||existing.exists)return "already posted";
    const items=await tx.get(queue);
    const next=chooseMedia(items.docs,bot.id,allowedHosts,bucket);
    if(!next)return "approved media pool empty";
    const data=next.data(),time=stamp();
    tx.create(post,postData(data,bot,profile,uid,time));
    tx.create(lock,{botId:bot.id,hourBucket:bucket,postId:id,queueId:next.id,createdAt:time});
    tx.update(next.ref,data.reuseAllowed===true?
      {lastUsedBucket:bucket,lastUsedAt:time,lastPostId:id}:
      {state:"used",used:true,lastUsedBucket:bucket,lastUsedAt:time,lastPostId:id});
    return "published";
  });
}

/** Existing private AI inboxes only. All-real mode uses the app's greeting preference and verified Auth audience. */
export async function greetBot({db,bot,uid,slot,stamp,apply,audience="explicit",notify=null,log=console.log}){
  const user=db.collection("users").doc(uid);
  const messages=user.collection("aiChats").doc(bot.id).collection("messages");
  const messageId="scheduled_"+slot.key;
  const marker=db.collection("botGreetingRuns").doc(uid+"_"+bot.id+"_"+slot.key);
  const target=messages.doc(messageId);
  const allReal=audience==="all-real";
  const gate=allReal?user.collection("blockedUsers").doc(OFFICIAL_UIDS[bot.id]):messages.where("role","==","user").limit(1);
  const eligible=(profile,access)=>allReal?eligibleRealGreetingUser(profile,uid)&&!access.exists:eligibleGreetingUser(profile)&&!access.empty;
  if(!apply){
    const [profile,previous,existing,conversation]=await Promise.all([user.get(),marker.get(),target.get(),gate.get()]);
    if(!eligible(profile.data(),conversation))return "ineligible";
    return previous.exists||existing.exists?"already greeted":"eligible";
  }
  const result=await db.runTransaction(async tx=>{
    const [profile,previous,existing,conversation]=await Promise.all([
      tx.get(user),tx.get(marker),tx.get(target),tx.get(gate)
    ]);
    if(!eligible(profile.data(),conversation))return {outcome:"ineligible"};
    if(previous.exists||existing.exists)return {outcome:"already greeted"};
    const time=stamp(),text=greetingText(bot.id,slot.type);
    tx.create(target,{role:"model",text,createdAt:time});
    // Separate marker survives deleting chat history; the next retry cannot resend this slot.
    tx.create(marker,{botId:bot.id,slotKey:slot.key,createdAt:time});
    return {outcome:"sent",delivery:{uid,bot,messageId,text,profile:profile.data()}};
  });
  if(result.outcome==="sent"&&notify){
    // The write is already committed. FCM failures must not replay the AI message.
    try {
      const report=await notify(result.delivery);
      if(report?.failed)log("Greeting alert delivery incomplete; saved message retained.");
    }catch(_){log("Greeting alert unavailable; saved message retained.");}
  }
  return result.outcome;
}

export async function runSchedule({db,verifyBot,allowedHosts,botUids,recipientUids,audience="explicit",mode="hourly",now=new Date(),stamp,applyPosts=false,applyGreetings=false,checkPosts=true,checkGreetings=true,log=console.log,notifyGreeting=null}){
  let failures=0;
  const bucket=hourBucket(now),slot=greetingSlot(now);
  if(checkPosts&&mode==="hourly"){
    const uids=BOTS.map(bot=>botUids[bot.id]);
    if(uids.some(uid=>!validUid(uid))||new Set(uids).size!==2){
      log("Media posting skipped: configure two distinct verified bot accounts ; use approved inline photos or configured HTTPS media hosts.");
      if(applyPosts)failures++;
    }else{
      for(const bot of BOTS){
        try{
          const uid=botUids[bot.id],profile=await verifyBot(bot,uid);
          const outcome=await publishBot({db,bot,uid,profile,allowedHosts,bucket,stamp,apply:applyPosts});
          log(bot.name+" media: "+outcome);
          if(applyPosts&&outcome==="approved media pool empty")failures++;
        }catch(error){log(bot.name+" media failed: "+(error.code||error.name||"unknown"));failures++;}
      }
    }
  }
  if(checkGreetings&&slot){
    const totals={sent:0,eligible:0,"already greeted":0,ineligible:0};
    for(const uid of [...new Set(recipientUids)].filter(validUid)){
      for(const bot of BOTS){
        try{
          const outcome=await greetBot({db,bot,uid,slot,stamp,apply:applyGreetings,audience,notify:notifyGreeting,log});
          totals[outcome]++;
        }catch(error){log(bot.name+" greeting failed: "+(error.code||error.name||"unknown"));failures++;}
      }
    }
    log("Greeting "+slot.type+": "+JSON.stringify(totals));
  }
  return failures;
}
