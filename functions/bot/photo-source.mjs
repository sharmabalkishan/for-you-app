import {createHash} from "node:crypto";
const AGENT="ForYouPhotoBot/1.0 (https://github.com/sharmabalkishan/for-you-app)";
const API="https://commons.wikimedia.org/w/api.php";
const LICENSE="https://creativecommons.org/publicdomain/zero/1.0/";
const MAX_PHOTO_BYTES=5_000_000;
export function hash(value){return createHash("sha256").update(value).digest("hex");}
function httpsHost(value,host){
  try{const u=new URL(value);return u.protocol==="https:"&&u.hostname===host&&!u.username&&!u.password&&!u.port?u.href:null;}catch{return null;}
}
// Wikimedia now returns generated thumbnails from thumb.wikimedia.org as well as
// upload.wikimedia.org. Accept only the Commons image paths on those exact HTTPS hosts.
function commonsImageUrl(value){
  const upload=httpsHost(value,"upload.wikimedia.org");
  if(upload&&new URL(upload).pathname.startsWith("/wikipedia/commons/"))return upload;
  const thumb=httpsHost(value,"thumb.wikimedia.org");
  if(thumb&&new URL(thumb).pathname.startsWith("/wikipedia/commons/thumb/"))return thumb;
  return null;
}
export function commonsPhoto(page){
  const ii=page?.imageinfo?.[0],m=ii?.extmetadata;
  if(!ii||!m||!Number.isSafeInteger(page.pageid)||page.pageid<=0||ii.mime!=="image/jpeg"||
     !Number.isFinite(ii.width)||!Number.isFinite(ii.height)||Math.min(ii.width,ii.height)<650)return null;
  // Keep only explicit CC0, not CC BY, NC, SA, uncertain or unlicensed files.
  const label=m.LicenseShortName?.value?.trim().toLowerCase(),license=m.LicenseUrl?.value?.trim();
  if(!["cc0","cc0 1.0","cc0 1.0 universal"].includes(label)||!/^https?:\/\/creativecommons\.org\/publicdomain\/zero\/1\.0\/(?:deed\.[a-zA-Z-]+)?$/.test(license||"")||
     (m.Restrictions?.value||"").trim())return null;
  const url=commonsImageUrl(ii.thumburl)||commonsImageUrl(ii.url),pageUrl=httpsHost(ii.descriptionurl,"commons.wikimedia.org");
  if(!url||!pageUrl||!/^File:/i.test(page.title||"")||/portrait|people|person|selfie|celebrity|logo|advert|trademark|screenshot|stamp|painting|poster|nude/i.test(page.title))return null;
  const originalSha=String(ii.sha1||"");
  if(!/^[a-z0-9]{20,64}$/i.test(originalSha))return null;
  return {sourceKey:hash("commons-original:"+originalSha),url,sourceUrl:pageUrl,license:LICENSE,creator:String(m.Artist?.value||"").replace(/<[^>]+>/g,"").slice(0,160),sourceType:"commons-cc0"};
}
async function readBounded(response,max){
  if(!response.ok)throw new Error("Media source HTTP "+response.status);
  const size=Number(response.headers.get("content-length"));
  if(Number.isFinite(size)&&size>max)throw new Error("Media source exceeds size limit");
  const reader=response.body.getReader();let total=0;const chunks=[];
  try{while(true){const {done,value}=await reader.read();if(done)break;total+=value.length;if(total>max)throw new Error("Media source exceeds size limit");chunks.push(Buffer.from(value));}}finally{await reader.cancel().catch(()=>{});}
  return Buffer.concat(chunks,total);
}
export async function freshCommonsPhotos(bot,bucket,{fetchImpl=fetch}={}){
  const hour=Math.floor(Date.UTC(...(()=>{const m=bucket.split("_").map(Number);return [m[0],m[1]-1,m[2],m[3]];})())/3600000);
  if(!Number.isFinite(hour))throw new Error("Invalid hour");
  const lane=bot.id==="jordan"?1:0;
  // Category listing does not depend on Commons' busy full-text search cluster.
  // The explicit license, dimensions and original SHA checks still run on every result.
  const prefixes=["Sunset","Sunrise","Mountain","Lake","Waterfall","Forest","Ocean","River","Wildflower","Rose flower","Clouds","Garden","Autumn forest","Snow mountains","Sea coast","Landscape","Beach","Flower","Valley","Rainbow","Meadow","Tree","Tulip","Lotus flower","Sunset sky","Morning sky","Pine forest","Sky clouds","Iris flower","Daisy flower"];
  const start=((hour*2+lane)%prefixes.length+prefixes.length)%prefixes.length;
  let list=[];
  for(let attempt=0;attempt<3&&list.length<12;attempt++){
    const prefix=prefixes[(start+attempt*7)%prefixes.length];
    const query=new URLSearchParams({action:"query",generator:"categorymembers",gcmtitle:"Category:CC-Zero",gcmtype:"file",gcmsort:"sortkey",gcmdir:"asc",gcmstartsortkeyprefix:prefix,gcmendsortkeyprefix:prefix+"\uffff",gcmlimit:"45",prop:"imageinfo",iiprop:"url|size|mime|sha1|extmetadata",iiurlwidth:"960",iiextmetadatafilter:"LicenseShortName|LicenseUrl|Copyrighted|Restrictions|Artist",format:"json",formatversion:"2"});
    try{
    const response=await fetchImpl(API+"?"+query,{headers:{"User-Agent":AGENT,"Accept":"application/json"},redirect:"error",signal:AbortSignal.timeout(12_000)});
    const data=JSON.parse((await readBounded(response,2_000_000)).toString("utf8"));
    if(data.error)throw new Error("Commons source unavailable: "+String(data.error.code||"unknown").slice(0,80));
    const pages=data.query?.pages||[];
    const candidates=pages.filter(page=>new RegExp("^File:"+prefix,"i").test(page.title||"")).map(commonsPhoto).filter(Boolean);
    if(process.env.BOT_TEST_LIVE_COMMONS==="true")console.log("Commons category diagnostic",JSON.stringify({prefix,pages:pages.length,accepted:candidates.length,metadata:pages.slice(0,3).map(p=>{const i=p.imageinfo?.[0];const m=i?.extmetadata;return {mime:i?.mime,dimensions:[i?.width,i?.height],license:m?.LicenseShortName?.value,licenseUrl:m?.LicenseUrl?.value,copyrighted:m?.Copyrighted?.value,restrictions:m?.Restrictions?.value,shaLength:i?.sha1?.length,thumbnail:!!i?.thumburl};})}));
    list.push(...candidates);
    }catch(error){console.warn("Commons candidate query unavailable:",error.name||"Error");}
  }
  list=[...new Map(list.map(x=>[x.sourceKey,x])).values()];
  // Deterministic order for the current hour and bot, not the same search result at the top forever.
  return list.sort((a,b)=>hash(bucket+bot.id+a.sourceKey).localeCompare(hash(bucket+bot.id+b.sourceKey))).slice(0,12);
}
export function approvedQueuePhoto(item,refId){
  const v=item.mediaUrl;
  const key=v.startsWith("data:image/jpeg;base64,")?hash(Buffer.from(v.split(",")[1],"base64")):hash(v);
  return {sourceKey:key,url:v,sourceUrl:v.startsWith("https:")?v:"",license:"Owner-approved",sourceType:"approved-queue",queueId:refId};
}
export async function photoBytes(candidate,{fetchImpl=fetch}={}){
  const v=candidate.url;
  if(v.startsWith("data:image/jpeg;base64,")){const b=Buffer.from(v.slice(23),"base64");if(b.length<512||b.length>65000)throw new Error("Invalid approved inline image");return b;}
  if(candidate.sourceType==="commons-cc0"&&!commonsImageUrl(v))throw new Error("Invalid photo host");
  const response=await fetchImpl(v,{headers:{"User-Agent":AGENT,"Accept":"image/jpeg"},redirect:"error",signal:AbortSignal.timeout(12_000)});
  if(!["image/jpeg","image/jpg"].includes(response.headers.get("content-type")?.split(";")[0].trim().toLowerCase()))throw new Error("Unexpected photo format");
  return readBounded(response,MAX_PHOTO_BYTES);
}
