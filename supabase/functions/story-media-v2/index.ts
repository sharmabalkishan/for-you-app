import { createClient } from "npm:@supabase/supabase-js@2.49.4";
import { createRemoteJWKSet, jwtVerify } from "npm:jose@5.10.0";

const project = "for-you-f6027";
const bucket = "foryou-story-media-v2";
const jwks = createRemoteJWKSet(new URL("https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com"));
const storage = createClient(Deno.env.get("SUPABASE_URL")!, Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, {auth:{persistSession:false}}).storage;
const response = (status: number, data: unknown) => Response.json(data, {status,headers:{"Cache-Control":"no-store"}});
const idValid = (id: string) => /^[A-Za-z0-9_-]{1,128}$/.test(id);

Deno.serve(async (req) => {
  try {
    if(req.method !== "POST") return response(405,{error:"method"});
    const token = req.headers.get("authorization")?.match(/^Bearer (.+)$/i)?.[1];
    if(!token) return response(401,{error:"authentication"});
    let uid: string;
    try { const {payload}=await jwtVerify(token,jwks,{issuer:"https://securetoken.google.com/"+project,audience:project}); uid=payload.sub??""; if(!idValid(uid)) throw Error(); }
    catch { return response(401,{error:"authentication"}); }
    const url=new URL(req.url); const id=url.searchParams.get("id")??""; const action=url.searchParams.get("action"); const part=url.searchParams.get("part")??"media";
    if(!idValid(id)||!["media","thumbnail"].includes(part)) return response(400,{error:"invalid request"});
    // Firestore authorizes this exact Firebase identity; never use a privileged Firestore credential.
    const headers: Record<string,string> = {Authorization:"Bearer "+token};
    const appCheck=req.headers.get("x-firebase-appcheck");
    if(appCheck) headers["X-Firebase-AppCheck"]=appCheck;
    const doc=await fetch("https://firestore.googleapis.com/v1/projects/"+project+"/databases/(default)/documents/storiesV2/"+id,{headers});
    if(!doc.ok) return response(doc.status===404?404:403,{error:"unavailable"});
    const f=(await doc.json()).fields??{};
    const author=f.authorId?.stringValue??""; const state=f.state?.stringValue;
    if(!idValid(author)) return response(404,{error:"unavailable"});
    const ext=part==="media"&&f.mediaType?.stringValue==="video"?"mp4":"jpg";
    const path=author+"__"+id+"__"+part+"."+ext;
    const store=storage.from(bucket);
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
        const {data}=await store.list("",{limit:20,sortBy:{column:"created_at",order:"asc"}});
        const expired=(data??[]).filter(x=>Date.now()-Date.parse(x.created_at)>26*3600000).map(x=>x.name);
        if(expired.length) await store.remove(expired);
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
      const {error}=await store.remove([author+"__"+id+"__media.jpg",author+"__"+id+"__media.mp4",author+"__"+id+"__thumbnail.jpg"]);
      return response(error?503:200,{ok:!error});
    }
    return response(400,{error:"invalid action"});
  } catch { return response(500,{error:"media service error"}); }
});
