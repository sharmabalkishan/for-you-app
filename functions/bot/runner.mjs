import {BOTS,validUid,hourBucket,greetingSlot,chooseMedia,validMedia,postData,greetingText,eligibleGreetingUser,eligibleRealGreetingUser,OFFICIAL_UIDS} from "./policy.mjs";
import {approvedQueuePhoto,hash,photoBytes} from "./photo-source.mjs";
import {poemCandidates} from "./poems.mjs";
import {renderShayariPhoto,validOverlay} from "./photo-overlay.mjs";

/** One media post per bot per IST hour; transaction also rotates or consumes its approved queue. */
export async function publishBot({db,bot,uid,profile,allowedHosts,bucket,stamp,apply,findPhotos=null,render=async(candidate,poem,name)=>renderShayariPhoto(await photoBytes(candidate),poem,name)}){
  const id="hourly_"+bot.id+"_"+bucket;
  const lock=db.collection("botRuns").doc(id),post=db.collection("posts").doc(id);
  const queue=db.collection("botMediaQueue").where("botId","==",bot.id).where("state","==","ready").limit(100);
  const [prior,existing,items]=await Promise.all([lock.get(),post.get(),queue.get()]);
  if(prior.exists||existing.exists)return "already posted";
  const next=chooseMedia(items.docs,bot.id,allowedHosts,bucket);
  if(!apply)return next?"approved media available":findPhotos?"fresh CC0 source configured (no fetch in dry run)":"approved media pool empty";
  // Keep already-approved video behavior unchanged. The overlay is exclusively for photographs.
  if(next?.data()?.mediaType==="video"){
    return db.runTransaction(async tx=>{
      const [l,p,q]=await Promise.all([tx.get(lock),tx.get(post),tx.get(next.ref)]);
      if(l.exists||p.exists)return "already posted";
      const data=q.data();
      if(!q.exists||!validMedia(data,bot.id,allowedHosts,bucket)||data.mediaType!=="video")return "approved media pool empty";
      const time=stamp();
      tx.create(post,postData(data,bot,profile,uid,time));
      tx.create(lock,{botId:bot.id,hourBucket:bucket,postId:id,queueId:next.id,createdAt:time});
      tx.update(next.ref,data.reuseAllowed===true?{lastUsedBucket:bucket,lastUsedAt:time,lastPostId:id}:{state:"used",used:true,lastUsedBucket:bucket,lastUsedAt:time,lastPostId:id});
      return "published";
    });
  }
  // Prefer fresh licensed photographs; the owner's approved queue is a bounded offline fallback.
  let fresh=[];
  if(findPhotos){try{fresh=await findPhotos(bot,bucket);}catch(_){fresh=[];}}
  const fallback=items.docs.filter(d=>validMedia(d.data(),bot.id,allowedHosts,bucket)&&d.data().mediaType==="photo")
    .sort((a,b)=>String(a.data().lastUsedBucket||"").localeCompare(String(b.data().lastUsedBucket||""))||a.id.localeCompare(b.id))
    .map(d=>({...approvedQueuePhoto(d.data(),d.id),queueRef:d.ref,queueMedia:d.data().mediaUrl}));
  const photos=[...fresh.filter(c=>c?.sourceType==="commons-cc0"&&c.license==="https://creativecommons.org/publicdomain/zero/1.0/"),...fallback];
  let renderAttempts=0;
  for(const candidate of photos){
    if(!/^[a-f0-9]{64}$/.test(candidate.sourceKey)||renderAttempts>=3)continue;
    const photoClaim=db.collection("botPhotoUses").doc(candidate.sourceKey);
    if((await photoClaim.get()).exists)continue;
    let poem,poemClaim;
    for(const option of poemCandidates(bot.id,bucket)){
      const ref=db.collection("botPoemUses").doc(hash(option));
      if(!(await ref.get()).exists){poem=option;poemClaim=ref;break;}
    }
    if(!poem)return "fresh poem pool unavailable";
    let rendered;
    try{renderAttempts++;rendered=await render(candidate,poem,bot.name);}catch(_){continue;}
    if(!validOverlay(rendered?.mediaUrl))continue;
    const prepared={...candidate,...rendered,poem};
    const result=await db.runTransaction(async tx=>{
      const [l,p,photoUsed,poemUsed,q]=await Promise.all([tx.get(lock),tx.get(post),tx.get(photoClaim),tx.get(poemClaim),candidate.queueRef?tx.get(candidate.queueRef):Promise.resolve(null)]);
      if(l.exists||p.exists)return "already posted";
      if(photoUsed.exists||poemUsed.exists)return "candidate already used";
      if(q&&(!q.exists||!validMedia(q.data(),bot.id,allowedHosts,bucket)||q.data().mediaUrl!==candidate.queueMedia||q.data().mediaType!=="photo"))return "candidate already used";
      const time=stamp();
      tx.create(post,postData({mediaType:"photo"},bot,profile,uid,time,prepared));
      tx.create(lock,{botId:bot.id,hourBucket:bucket,postId:id,queueId:candidate.queueId||"",sourceKey:candidate.sourceKey,poemKey:hash(poem),createdAt:time});
      tx.create(photoClaim,{botId:bot.id,postId:id,hourBucket:bucket,sourceType:candidate.sourceType,createdAt:time});
      tx.create(poemClaim,{botId:bot.id,postId:id,hourBucket:bucket,createdAt:time});
      if(q){const data=q.data();tx.update(candidate.queueRef,data.reuseAllowed===true?{lastUsedBucket:bucket,lastUsedAt:time,lastPostId:id}:{state:"used",used:true,lastUsedBucket:bucket,lastUsedAt:time,lastPostId:id});}
      return "published";
    });
    if(result!=="candidate already used")return result;
  }
  return photos.length?"fresh photo unavailable (no repeat or unrendered post)":"approved media pool empty";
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

export async function runSchedule({db,verifyBot,allowedHosts,botUids,recipientUids,audience="explicit",mode="hourly",now=new Date(),stamp,applyPosts=false,applyGreetings=false,checkPosts=true,checkGreetings=true,log=console.log,notifyGreeting=null,findPhotos=null}){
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
          const outcome=await publishBot({db,bot,uid,profile,allowedHosts,bucket,stamp,apply:applyPosts,findPhotos});
          log(bot.name+" media: "+outcome);
          if(applyPosts&&!["published","already posted"].includes(outcome))failures++;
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
