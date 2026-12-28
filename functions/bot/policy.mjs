import {validOverlay} from "./photo-overlay.mjs";
// The hour and schedule are deliberately defined in Asia/Kolkata, not the runner timezone.
export const BOTS = Object.freeze([{id:"sanvi",name:"Sanvi"},{id:"jordan",name:"Jordan"}]);
export const OFFICIAL_UIDS=Object.freeze({sanvi:"foryou_sanvi_official",jordan:"foryou_jordan_official"});
const OFFSET_MS=330*60_000;
const UID=/^[A-Za-z0-9_-]{1,128}$/;
export function validUid(value){return typeof value==="string"&&UID.test(value);}
export function hourBucket(date=new Date()){
  if(!Number.isFinite(date.getTime()))throw new Error("Invalid date");
  return new Date(date.getTime()+OFFSET_MS).toISOString().slice(0,13).replaceAll("-","_").replace("T","_");
}
export function greetingSlot(date=new Date()){
  if(!Number.isFinite(date.getTime()))throw new Error("Invalid date");
  const local=new Date(date.getTime()+OFFSET_MS);
  const minutes=local.getUTCHours()*60+local.getUTCMinutes();
  const windows=[["morning",540,600],["afternoon",780,840],["night",1350,1410]];
  const type=windows.find(([,start,end])=>minutes>=start&&minutes<end)?.[0];
  if(!type)return null;
  return {type,key:local.toISOString().slice(0,10).replaceAll("-","_")+"_"+type};
}
export function validMedia(item,botId,allowedHosts,bucket){
  function urlOk(value){
    if(typeof value!=="string"||value.length>350000)return false;
    try{const u=new URL(value);return u.protocol==="https:"&&!u.username&&!u.password&&allowedHosts.has(u.hostname.toLowerCase());}
    catch{return false;}
  }
  function inlinePhotoOk(value){
    if(typeof value!=="string"||value.length>90_000||!value.startsWith("data:image/jpeg;base64,"))return false;
    const payload=value.slice("data:image/jpeg;base64,".length);
    if(!/^[A-Za-z0-9+/]+={0,2}$/.test(payload)||payload.length%4!==0)return false;
    const bytes=Buffer.from(payload,"base64");
    return bytes.length>=512&&bytes.length<=65_000&&bytes[0]===0xff&&bytes[1]===0xd8&&
      bytes.at(-2)===0xff&&bytes.at(-1)===0xd9;
  }
  const lines=typeof item.caption==="string"?item.caption.trim().split(/\r?\n/).map(s=>s.trim()).filter(Boolean):[];
  return item.botId===botId && item.state==="ready" && item.approved===true &&
    item.rightsConfirmed===true && typeof item.rightsReference==="string" && item.rightsReference.trim().length>0 &&
    (item.used!==true||item.reuseAllowed===true)&&item.lastUsedBucket!==bucket &&
    lines.length>=2&&lines.length<=4&&item.caption.length<=1500&&
    (item.mediaType==="photo" && (inlinePhotoOk(item.mediaUrl)||urlOk(item.mediaUrl)) || item.mediaType==="video" && urlOk(item.mediaUrl) &&
      Number.isFinite(item.durationSec)&&item.durationSec>0&&item.durationSec<=15&&urlOk(item.thumbnailUrl));
}
export function chooseMedia(items,botId,allowedHosts,bucket){
  return items.filter(x=>validMedia(x.data(),botId,allowedHosts,bucket))
    .sort((a,b)=>String(a.data().lastUsedBucket||"").localeCompare(String(b.data().lastUsedBucket||""))||a.id.localeCompare(b.id))[0];
}
export function postData(item,bot,profile,uid,stamp,prepared=null){
  if(item.mediaType==="photo"&&(!prepared||!validOverlay(prepared.mediaUrl)||!prepared.poem||!prepared.sourceKey))throw new Error("Photo must contain rendered shayari");
  const data={authorId:uid,authorName:bot.name,authorUsername:String(profile.username).slice(0,40),
    authorPhotoUrl:String(profile.photoUrl||"").slice(0,150000),
    mediaType:item.mediaType,mediaUrls:[item.mediaType==="photo"?prepared.mediaUrl:item.mediaUrl],caption:item.mediaType==="photo"?"Like • Comment":item.caption.trim(),
    audience:"public",postType:"shayari",category:"Love",botPost:true,botId:bot.id,
    likesCount:0,commentsCount:0,shareCount:0,createdAt:stamp,updatedAt:stamp};
  if(item.mediaType==="photo"){Object.assign(data,{shayariText:prepared.poem,shayariOverlayVersion:1,photoSourceKey:prepared.sourceKey,photoSourceUrl:prepared.sourceUrl||"",photoLicense:prepared.license,photoCredit:prepared.creator||"",mediaWidth:720,mediaHeight:900});}
  if(item.mediaType==="video"){data.durationSec=item.durationSec;data.thumbnailUrl=item.thumbnailUrl;}
  return data;
}
export function greetingText(botId,type){
  const texts={
    sanvi:{morning:"Good Morning 🌸 Muskurate hue din ki shuruaat karo!",afternoon:"Good Afternoon ☀️ Thoda aaram karo aur apna khayal rakho.",night:"Good Night 🌙 Aaj ki thakan bhool jao, sweet dreams!"},
    jordan:{morning:"Good Morning! ☀️ Aaj ka din tumhare liye achha ho.",afternoon:"Good Afternoon! Lunch ho gaya? Apna khayal rakhna.",night:"Good Night! 🌙 Kal ek nayi shuruaat hogi. Aaram se sona."}
  };
  const message=texts[botId]?.[type];
  if(!message)throw new Error("Unknown greeting");
  return message;
}
export function eligibleGreetingUser(profile){
  return profile?.profileCompleted===true&&profile?.isBot!==true&&
    profile?.voiceScheduleEnabled===true&&profile?.voiceMuted!==true&&profile?.notificationsEnabled!==false;
}

// Existing app settings default greetings on; respect every explicit opt-out.
export function eligibleRealGreetingUser(profile,uid){
  return validUid(uid)&&!Object.values(OFFICIAL_UIDS).includes(uid)&&
    profile?.userId===uid&&profile.profileCompleted===true&&profile.isBot!==true&&
    !profile.botId&&profile.voiceScheduleEnabled!==false&&profile.voiceMuted!==true&&profile.notificationsEnabled!==false;
}
