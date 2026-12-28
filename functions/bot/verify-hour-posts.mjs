// Verify the current/just-completed IST hour without exposing captions, media, or user identifiers.
import {initializeApp,applicationDefault} from "firebase-admin/app";
import {getFirestore} from "firebase-admin/firestore";
import {BOTS,OFFICIAL_UIDS,hourBucket} from "./policy.mjs";
const db=getFirestore(initializeApp({projectId:"for-you-f6027",credential:applicationDefault()}));
const now=new Date(),buckets=[hourBucket(now),hourBucket(new Date(now.getTime()-60*60_000))];
let errors=0;
for(const bot of BOTS){
  let verified=false;
  for(const bucket of buckets){
    const id="hourly_"+bot.id+"_"+bucket;
    const [p,l]=await Promise.all([db.collection("posts").doc(id).get(),db.collection("botRuns").doc(id).get()]);
    const post=p.data(),lock=l.data();
    if(post?.authorId===OFFICIAL_UIDS[bot.id]&&post?.authorName===bot.name&&post?.botId===bot.id&&post?.botPost===true&&post?.mediaType==="photo"&&
       Array.isArray(post.mediaUrls)&&post.mediaUrls.length===1&&post.mediaUrls[0].startsWith("data:image/jpeg;base64,")&&
       post.caption==="Like • Comment"&&post.shayariOverlayVersion===1&&typeof post.shayariText==="string"&&post.shayariText.trim().split(/\r?\n/).filter(Boolean).length>=2&&typeof post.photoSourceKey==="string"&&lock?.postId===p.id&&lock?.botId===bot.id){
      verified=true;console.log("LIVE_POST_VERIFIED "+bot.name+" "+bucket+" media+shayari+lock");break;
    }
  }
  if(!verified){errors++;console.error("No matching recent verified media post: "+bot.name);}
}
if(errors)process.exitCode=1;
