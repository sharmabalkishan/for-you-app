import { createClient } from "npm:@supabase/supabase-js@2.49.4";
import { createRemoteJWKSet, jwtVerify } from "npm:jose@5.10.0";
import { kindsValid,slotNumber,objectName,exactRefs,byteLimit,mime,validBytes,inventoryReady,CAROUSEL_MAX_OBJECTS_PER_OWNER } from "./carousel-policy.ts";

const project = "for-you-f6027";
const bucket = "foryou-story-media-v2";
const jwks = createRemoteJWKSet(new URL("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"));
const storage = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {auth:{persistSession:false}}).storage;
const response = (status: number, data: unknown) => Response.json(data, {status,headers:{"Cache-Control":"no-store"}});
const idValid = (id: string) => /^[A-Za-z0-9_-]{1,128}$/.test(id);

async function cleanupExpired(limit: number, prefix="story", days=1): Promise<number> {
  const store=storage.from(bucket);
  const {data,error}=await store.list(prefix,{limit,sortBy:{column:"created_at",order:"asc"}});
  if(error)throw error;
  // Object creation follows draft creation: waiting 24h+5m never removes an active story.
  const stale=(data??[]).filter(x=>Number.isFinite(Date.parse(x.created_at))&&Date.now()-Date.parse(x.created_at)>days*24*3600000+300000).map(x=>prefix+"/"+x.name);
  if(stale.length){const result=await store.remove(stale);if(result.error)throw result.error}
  return stale.length;
}
function sameToken(a:string,b:string):boolean{
  if(!a||!b||a.length!==b.length)return false;
  let diff=0;for(let i=0;i<a.length;i++)diff|=a.charCodeAt(i)^b.charCodeAt(i);
  return diff===0;
}
Deno.serve(async (req) => {
  try {
    if(req.method !== "POST") return response(405,{error:"method"});
    const token = req.headers.get("authorization")?.match(/^Bearer (.+)$/i)?.[1];
    const requestedAction=new URL(req.url).searchParams.get("action");
    if(requestedAction==="cleanup"){
      const secret=Deno.env.get("STORY_CLEANUP_TOKEN")??"";
      if(!sameToken(token??"",secret))return response(401,{error:"authentication"});
      // Bounded batches prevent a large expired backlog from exceeding free-tier runtime limits.
      let removed=0;for(let i=0;i<4;i++){const count=await cleanupExpired(100);removed+=count;if(count<100)break}
      let archivesRemoved=0;for(let i=0;i<2;i++){const count=await cleanupExpired(100,"archive",30);archivesRemoved+=count;if(count<100)break}
      return response(200,{removed,archivesRemoved});
    }
    if(!token) return response(401,{error:"authentication"});
    let uid: string;
    try { const {payload}=await jwtVerify(token,jwks,{issuer:"https://securetoken.google.com/"+project,audience:project}); uid=payload.sub??""; if(!idValid(uid)) throw Error(); }
    catch { return response(401,{error:"authentication"}); }
    const url=new URL(req.url); const id=url.searchParams.get("id")??""; const action=url.searchParams.get("action"); const part=url.searchParams.get("part")??"media";
    const carouselAction=["carousel_upload","carousel_read","carousel_verify","carousel_delete"].includes(action??"");
    const slot=slotNumber(part);
    if(!idValid(id)||(!carouselAction&&!["media","thumbnail"].includes(part))||
      (carouselAction&&(["carousel_upload","carousel_read"].includes(action??"")?slot===null:part!=="media")))
      return response(400,{error:"invalid request"});
    // Firestore authorizes this exact Firebase identity; never use a privileged Firestore credential.
    const headers: Record<string,string> = {Authorization:"Bearer "+token};
    const appCheck=req.headers.get("x-firebase-appcheck");
    if(appCheck) headers["X-Firebase-AppCheck"]=appCheck;
    const root="https://firestore.googleapis.com/v1/projects/"+project+"/databases/(default)/documents/";
    const highlightAction=action==="highlight_read"||action==="highlight_delete";
    const postAction=["post_upload","post_read","post_delete"].includes(action??"");
    const archiveAction=["archive_read","archive_delete","highlight_from_archive"].includes(action??"");
    const doc=await fetch(root+((postAction||carouselAction)?(["post_read","carousel_read"].includes(action??"")?"posts/":"postVideoUploads/"):highlightAction?"storyHighlightsV2/":archiveAction?"storyArchiveV2/":"storiesV2/")+id,{headers});
    if(!doc.ok) return response(doc.status===404?404:403,{error:"unavailable"});
    const f=(await doc.json()).fields??{};
    const author=f.authorId?.stringValue??""; const state=f.state?.stringValue;
    if(!idValid(author)) return response(404,{error:"unavailable"});
    const ext=part==="media"&&f.mediaType?.stringValue==="video"?"mp4":"jpg";
    const prefix=highlightAction?"highlight/":archiveAction?"archive/":"story/";
    const path=prefix+author+"."+id+"."+part+"."+ext;
    const store=storage.from(bucket);
    if(carouselAction){
      const kinds=(f.mediaKinds?.arrayValue?.values??[]).map((v:{stringValue?:string})=>v.stringValue);
      if(!kindsValid(kinds))return response(403,{error:"invalid carousel"});
      const folder="post-carousel/";
      if(action==="carousel_read"){
        // The caller's Firestore token has already authorized the live post.
        const refs=(f.mediaUrls?.arrayValue?.values??[]).map((v:{stringValue?:string})=>v.stringValue);
        if(f.mediaType?.stringValue!=="carousel"||!exactRefs(id,kinds,refs)||slot===null||slot>=kinds.length)
          return response(403,{error:"invalid carousel slot"});
        const {data,error}=await store.createSignedUrl(folder+objectName(author,id,slot,kinds[slot]),60);
        return error||!data?response(404,{error:"media unavailable"}):response(200,{url:data.signedUrl});
      }
      if(author!==uid)return response(403,{error:"owner required"});
      if(action==="carousel_delete"){
        if(!["draft","deleting"].includes(state))return response(403,{error:"delete post first"});
        const {error}=await store.remove(kinds.map((kind,index)=>folder+objectName(author,id,index,kind)));
        return response(error?503:200,{ok:!error});
      }
      const age=Date.now()-Date.parse(f.createdAt?.timestampValue??"");
      if(state!=="draft"||!Number.isFinite(age)||age>900000||age< -60000)
        return response(403,{error:"fresh carousel draft required"});
      const {data,error}=await store.list("post-carousel",{limit:100,search:author+"."});
      if(error)return response(503,{error:"storage unavailable"});
      const owned=(data??[]).filter(x=>x.name.startsWith(author+"."));
      if(action==="carousel_verify"){
        return inventoryReady(author,id,kinds,owned.map(x=>({name:x.name,size:Number(x.metadata?.size)})))
          ?response(200,{ok:true}):response(409,{error:"carousel upload incomplete or too large"});
      }
      if(slot===null||slot>=kinds.length)return response(403,{error:"invalid carousel slot"});
      const kind=kinds[slot], name=objectName(author,id,slot,kind);
      // Idempotent retry of the immutable object for the same draft/slot.
      if(owned.some(x=>x.name===name))return response(200,{ok:true});
      if(owned.length>=CAROUSEL_MAX_OBJECTS_PER_OWNER)return response(409,{error:"carousel storage full"});
      const length=Number(req.headers.get("content-length")),type=req.headers.get("content-type");
      if(!Number.isInteger(length)||length<1||length>byteLimit(kind)||type!==mime(kind))
        return response(413,{error:"media size/type"});
      const bytes=new Uint8Array(await req.arrayBuffer());
      if(!validBytes(kind,bytes,length,type))return response(400,{error:"invalid media format"});
      const result=await store.upload(folder+name,bytes,{contentType:mime(kind),upsert:false,cacheControl:"0"});
      return response(result.error?503:200,{ok:!result.error});
    }
    if(postAction){
      if(f.mediaKinds)return response(403,{error:"use carousel action"});
      const path="post-video/"+author+"."+id+".mp4";
      if(action==="post_read"){
        // The Firestore GET above used the caller's Firebase token and enforces the current post audience.
        const media=f.mediaUrls?.arrayValue?.values??[];
        if(f.mediaType?.stringValue!=="video"||media.length!==1||media[0]?.stringValue!=="https://foryou.invalid/post-video/"+id)return response(403,{error:"invalid video reference"});
        const {data,error}=await store.createSignedUrl(path,60);
        return error||!data?response(404,{error:"video unavailable"}):response(200,{url:data.signedUrl});
      }
      if(author!==uid)return response(403,{error:"owner required"});
      if(action==="post_delete"){
        // State "deleting" is only available after the coupled post deletion.
        if(!["draft","deleting"].includes(state))return response(403,{error:"delete post first"});
        const {error}=await store.remove([path]);return response(error?503:200,{ok:!error});
      }
      const age=Date.now()-Date.parse(f.createdAt?.timestampValue??"");
      if(state!=="draft"||!Number.isFinite(age)||age>900000||age< -60000)return response(403,{error:"fresh upload draft required"});
      const length=Number(req.headers.get("content-length"));
      if(!Number.isInteger(length)||length<=0||length>15*1024*1024||req.headers.get("content-type")!=="video/mp4")return response(413,{error:"video size/type"});
      const bytes=new Uint8Array(await req.arrayBuffer());
      if(bytes.length!==length||bytes.length<13||String.fromCharCode(...bytes.slice(4,8))!=="ftyp")return response(400,{error:"invalid video"});
      const {data,error}=await store.list("post-video",{limit:100,search:author+"."});
      if(error)return response(503,{error:"storage unavailable"});
      const other=(data??[]).filter(x=>x.name.startsWith(author+".")&&x.name!==author+"."+id+".mp4");
      if(other.length>=20)return response(409,{error:"video storage full"});
      // A retry uses exactly the same immutable uploaded object. Never overwrite a published file.
      if((data??[]).some(x=>x.name===author+"."+id+".mp4"))return response(200,{ok:true});
      const result=await store.upload(path,bytes,{contentType:"video/mp4",upsert:false,cacheControl:"0"});
      return response(result.error?503:200,{ok:!result.error});
    }
    if(action==="archive_create"){
      if(author!==uid||state!=="active"||Date.parse(f.expiresAt?.timestampValue??"")<=Date.now())return response(403,{error:"owner and active story required"});
      const draft=await fetch(root+"storyArchiveV2/"+id,{headers});
      if(!draft.ok)return response(403,{error:"archive draft required"});
      const fields=(await draft.json()).fields??{};
      if(fields.authorId?.stringValue!==uid||fields.state?.stringValue!=="draft")return response(403,{error:"archive draft required"});
      // Bounded retention and an advisory per-account capacity check protect the free storage pool.
      await cleanupExpired(20,"archive",30).catch(()=>0);
      const {data,error}=await store.list("archive",{limit:100,search:author+"."});
      if(error)return response(503,{error:"archive unavailable"});
      const other=(data??[]).filter(x=>x.name.startsWith(author+".")&&!x.name.startsWith(author+"."+id+"."));
      if(other.length>=40)return response(409,{error:"archive full"});
      for(const item of ["media","thumbnail"]){
        const suffix=author+"."+id+"."+item+"."+(item==="media"&&f.mediaType?.stringValue==="video"?"mp4":"jpg");
        const target="archive/"+suffix;
        await store.remove([target]);
        const {error}=await store.copy("story/"+suffix,target);
        if(error)return response(503,{error:"archive copy failed"});
      }
      return response(200,{ok:true});
    }
    if(action==="archive_read"){
      const left=Date.parse(f.expiresAt?.timestampValue??"")-Date.now();
      if(author!==uid||state!=="active"||!Number.isFinite(left)||left<1000)return response(403,{error:"unavailable"});
      const {data,error}=await store.createSignedUrl(path,Math.min(60,Math.floor(left/1000)));
      return error||!data?response(404,{error:"unavailable"}):response(200,{url:data.signedUrl});
    }
    if(action==="archive_delete"){
      if(author!==uid)return response(403,{error:"owner required"});
      const {error}=await store.remove(["archive/"+author+"."+id+".media.jpg","archive/"+author+"."+id+".media.mp4","archive/"+author+"."+id+".thumbnail.jpg"]);
      return response(error?503:200,{ok:!error});
    }
    if(action==="highlight_create"||action==="highlight_from_archive"){
      if(author!==uid||state!=="active"||Date.parse(f.expiresAt?.timestampValue??"")<=Date.now()) return response(403,{error:"owner and active story required"});
      const draft=await fetch(root+"storyHighlightsV2/"+id,{headers});
      if(!draft.ok)return response(403,{error:"highlight draft required"});
      const fields=(await draft.json()).fields??{};
      if(fields.authorId?.stringValue!==uid||fields.state?.stringValue!=="draft") return response(403,{error:"highlight draft required"});
      for(const item of ["media","thumbnail"]){
        const suffix=author+"."+id+"."+item+"."+(item==="media"&&f.mediaType?.stringValue==="video"?"mp4":"jpg");
        const target="highlight/"+suffix;
        // Draft-only replacement allows safe retry; active highlights cannot be overwritten.
        await store.remove([target]);
        const {error}=await store.copy((action==="highlight_from_archive"?"archive/":"story/")+suffix,target);
        if(error)return response(503,{error:"highlight copy failed"});
      }
      return response(200,{ok:true});
    }
    if(action==="highlight_read"){
      if(state!=="active")return response(403,{error:"unavailable"});
      const {data,error}=await store.createSignedUrl(path,60);
      return error||!data?response(404,{error:"unavailable"}):response(200,{url:data.signedUrl});
    }
    if(action==="highlight_delete"){
      if(author!==uid)return response(403,{error:"owner required"});
      const {error}=await store.remove(["highlight/"+author+"."+id+".media.jpg","highlight/"+author+"."+id+".media.mp4","highlight/"+author+"."+id+".thumbnail.jpg"]);
      return response(error?503:200,{ok:!error});
    }
    if(action==="upload"){
      const age=Date.now()-Date.parse(f.createdAt?.timestampValue??"");
      if(author!==uid||state!=="draft"||!Number.isFinite(age)||age>900000||age< -60000) return response(403,{error:"draft required"});
      const mime=ext==="mp4"?"video/mp4":"image/jpeg"; const limit=ext==="mp4"?15*1024*1024:2*1024*1024;
      const length=Number(req.headers.get("content-length"));
      if(!Number.isInteger(length)||length<=0||length>limit||req.headers.get("content-type")!==mime) return response(413,{error:"media size/type"});
      const bytes=new Uint8Array(await req.arrayBuffer());
      if(bytes.length!==length||bytes.length>limit) return response(413,{error:"size"});
      const magic=ext==="jpg"?bytes[0]===255&&bytes[1]===216&&bytes[2]===255:bytes.length>12&&String.fromCharCode(...bytes.slice(4,8))==="ftyp";
      if(!magic) return response(400,{error:"invalid media format"});
      const {error}=await store.upload(path,bytes,{contentType:mime,upsert:true,cacheControl:"0"});
      if(error) return response(503,{error:"media unavailable"});
      // Opportunistic bounded cleanup: no media can be active 26 hours after upload.
      try {
        await cleanupExpired(20);
      } catch { /* cleanup must not fail uploads */ }
      return response(200,{ok:true});
    }
    if(action==="read"){
      const left=Date.parse(f.expiresAt?.timestampValue??"")-Date.now();
      if(state!=="active"||!Number.isFinite(left)||left<1000) return response(410,{error:"expired"});
      const {data,error}=await store.createSignedUrl(path,Math.min(60,Math.floor(left/1000)));
      if(error||!data) return response(404,{error:"unavailable"});
      return response(200,{url:data.signedUrl});
    }
    if(action==="delete"){
      if(author!==uid) return response(403,{error:"owner required"});
      const {error}=await store.remove(["story/"+author+"."+id+".media.jpg","story/"+author+"."+id+".media.mp4","story/"+author+"."+id+".thumbnail.jpg"]);
      return response(error?503:200,{ok:!error});
    }
    return response(400,{error:"invalid action"});
  } catch { return response(500,{error:"media service error"}); }
});
