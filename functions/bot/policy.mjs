// Queue entries must be supplied by the app owner from an authorised media library.
export function hourBucket(date=new Date()) {
  if(!Number.isFinite(date.getTime())) throw new Error("Invalid hour");
  return date.toISOString().slice(0,13).replaceAll("-","_").replace("T","_");
}
export function validMedia(item, allowedHosts) {
  function urlOk(value){
    try{
      const url=new URL(value);
      return url.protocol==="https:"&&!url.username&&!url.password&&allowedHosts.has(url.hostname.toLowerCase());
    }catch{return false}
  }
  return item.state==="ready" && item.approved===true && item.used!==true &&
    item.rightsConfirmed===true && typeof item.rightsReference==="string" && item.rightsReference.trim().length>0 &&
    item.mediaType==="video" && Number.isFinite(item.durationSec) && item.durationSec>0 && item.durationSec<=15 &&
    urlOk(item.mediaUrl) && urlOk(item.thumbnailUrl) &&
    typeof item.caption==="string" && item.caption.length<=1800;
}
export function postData(item,bot,uid,stamp) {
  return {authorId:uid,authorName:String(bot.fullName||"For You AI").slice(0,80),
    authorUsername:String(bot.username||"foryou_ai").slice(0,40),authorPhotoUrl:String(bot.photoUrl||"").slice(0,150000),
    mediaType:"video",mediaUrls:[item.mediaUrl],caption:item.caption,thumbnailUrl:item.thumbnailUrl,
    durationSec:item.durationSec,audience:"public",postType:"post",botPost:true,botId:"official",
    likesCount:0,commentsCount:0,shareCount:0,createdAt:stamp,updatedAt:stamp};
}
