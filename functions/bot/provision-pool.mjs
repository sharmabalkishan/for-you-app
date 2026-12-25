// One-time, idempotent setup for the two existing companion identities.
// No human account, existing chat, old post, Firebase rule, or billing setting is modified.
import fs from "node:fs";
import {initializeApp,applicationDefault} from "firebase-admin/app";
import {getAuth} from "firebase-admin/auth";
import {getFirestore,FieldValue} from "firebase-admin/firestore";
import {BOTS,OFFICIAL_UIDS,validMedia} from "./policy.mjs";
const app=initializeApp({projectId:"for-you-f6027",credential:applicationDefault()});
const db=getFirestore(app),auth=getAuth(app);
const pool=JSON.parse(fs.readFileSync(new URL("./original-media-pool.json",import.meta.url),"utf8"));
const time=()=>FieldValue.serverTimestamp();
const sameBot=(data,bot,uid)=>data?.isBot===true&&data?.userId===uid&&data?.botId===bot.id&&data?.fullName===bot.name;
async function findAuth(uid){
  try{return await auth.getUser(uid);}
  catch(e){if(e.code==="auth/user-not-found")return null;throw e;}
}
async function provision(bot){
  const uid=OFFICIAL_UIDS[bot.id],username=bot.id+".ai",friendCode="FY-"+bot.id.toUpperCase()+"-AI";
  const mark=db.collection("botProvisioning").doc(bot.id);
  const user=db.collection("users").doc(uid),directory=db.collection("directory").doc(uid);
  const known=await mark.get();
  const account=await findAuth(uid);
  // A pre-existing uid without our reservation is never adopted, even if the display name looks similar.
  if(account&&!known.exists)throw new Error("Existing Auth identity collision");
  if(account&&(account.email||account.phoneNumber||account.providerData.length>0||account.displayName!==bot.name||account.disabled))throw new Error("Existing Auth identity does not match the official bot reservation");
  await db.runTransaction(async tx=>{
    const [reservation,u,d,otherNames,otherUsernames]=await Promise.all([
      tx.get(mark),tx.get(user),tx.get(directory),
      tx.get(db.collection("directory").where("usernameLower","==",username).limit(5).select("userId")),
      tx.get(db.collection("users").where("username","==",username).limit(5).select("userId"))
    ]);
    if(reservation.exists&&(reservation.data().uid!==uid||reservation.data().botId!==bot.id))throw new Error("Reservation collision");
    if(u.exists&&!sameBot(u.data(),bot,uid))throw new Error("Profile collision");
    if(d.exists&&(!reservation.exists||d.data().userId!==uid||d.data().username!==username))throw new Error("Directory collision");
    if([...otherNames.docs,...otherUsernames.docs].some(doc=>doc.id!==uid))throw new Error("Username already in use");
    if(!reservation.exists)tx.create(mark,{uid,botId:bot.id,state:"reserved",createdAt:time()});
  });
  if(!account){
    try{await auth.createUser({uid,displayName:bot.name,disabled:false});}
    catch(e){
      if(e.code!=="auth/uid-already-exists")throw e;
      const existing=await findAuth(uid);
      if(!existing||existing.email||existing.phoneNumber||existing.providerData.length||existing.displayName!==bot.name||existing.disabled)throw new Error("Auth creation collision");
    }
  }
  const gender=bot.id==="sanvi"?"Girl":"Boy";
  const bio=bot.id==="sanvi"?"Existing Sanvi AI companion • official shayari posts":"Existing Jordan AI companion • official shayari posts";
  await db.runTransaction(async tx=>{
    const [reservation,u,d]=await Promise.all([tx.get(mark),tx.get(user),tx.get(directory)]);
    if(!reservation.exists||reservation.data().uid!==uid)throw new Error("Missing reservation");
    if(u.exists&&!sameBot(u.data(),bot,uid))throw new Error("Profile collision");
    if(d.exists&&(d.data().userId!==uid||d.data().username!==username))throw new Error("Directory collision");
    if(!u.exists)tx.create(user,{userId:uid,fullName:bot.name,username,gender,friendCode,bio,photoUrl:"",
      profileCompleted:true,privateProfile:false,isBot:true,botId:bot.id,aiInitialized:false,
      voiceScheduleEnabled:false,notificationsEnabled:false,voiceMuted:true,showOnline:false,showLastSeen:false,
      createdAt:time(),updatedAt:time()});
    if(!d.exists)tx.create(directory,{userId:uid,fullName:bot.name,username,usernameLower:username,fullNameLower:bot.name.toLowerCase(),gender,friendCode,bio,photoUrl:"",
      privateProfile:false,online:false,postsCount:0,friendsCount:0,createdAt:time(),updatedAt:time()});
    tx.update(mark,{state:"ready",updatedAt:time()});
  });
  let added=0,existingCount=0;
  for(let i=0;i<pool.photos.length;i++){
    const item={botId:bot.id,state:"ready",approved:true,rightsConfirmed:true,rightsReference:"Original AI-generated scenery created for and authorized by For You project owner, pool v1.",
      mediaType:"photo",mediaUrl:pool.photos[i],caption:pool.captions[bot.id][i],reuseAllowed:true};
    if(!validMedia(item,bot.id,new Set(),"provision"))throw new Error("Invalid seed photo");
    const ref=db.collection("botMediaQueue").doc("original_v1_"+bot.id+"_"+i);
    const created=await db.runTransaction(async tx=>{
      const old=await tx.get(ref);
      if(old.exists)return false; // do not overwrite existing queue or usage timestamps
      tx.create(ref,{...item,createdAt:time()});return true;
    });
    if(created)added++; else existingCount++;
  }
  console.log("PROVISION "+bot.name+" identity verified; original media added="+added+" existing="+existingCount);
}
let failures=0;
for(const bot of BOTS){
  try{await provision(bot);}
  catch(e){console.error("PROVISION "+bot.name+" failed: "+(e.code||e.name||"unknown")+" "+(e.code? "":String(e.message).slice(0,130)));failures++;}
}
if(failures)process.exitCode=1;
