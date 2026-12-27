import {kindsValid,objectName,exactRefs,byteLimit,mime,validBytes,inventoryReady,CAROUSEL_MAX_OBJECTS_PER_OWNER,CAROUSEL_MAX_BYTES} from "./carousel-policy.ts";
import {cleanupAllowed,afterUploadDisposition} from "./managed-upload-policy.ts";

export type StoredObject={name:string,size:number};
export type CarouselDoc={
  author:string; state?:string; createdAt?:string; cancelledAt?:string; mediaType?:string;
  kinds:unknown; refs:unknown[];
};
export type CarouselStore={
  list:(owner:string)=>Promise<StoredObject[]|null>;
  sign:(path:string,seconds:number)=>Promise<string|null>;
  upload:(path:string,bytes:Uint8Array,type:string)=>Promise<boolean>;
  remove:(paths:string[])=>Promise<boolean>;
  readMarkerState:()=>Promise<string>;
};
export type RelayResult={status:number,body:Record<string,unknown>};
const result=(status:number,body:Record<string,unknown>):RelayResult=>({status,body});
const unavailable=(status:number,error:string)=>result(status,{error});

/** Caller must have obtained the document with the caller's Firebase identity.
 * No Firestore privileges are substituted here. Private media paths are derived only from that document. */
export async function handleCarousel(action:string,uid:string,id:string,slot:number|null,doc:CarouselDoc,
    request:Request,store:CarouselStore,now:number):Promise<RelayResult>{
  const {author,state,kinds}=doc;
  if(!kindsValid(kinds))return unavailable(403,"invalid carousel");
  const folder="post-carousel/";
  if(action==="carousel_read"){
    if(doc.mediaType!=="carousel"||!exactRefs(id,kinds,doc.refs)||slot===null||!Number.isInteger(slot)||slot<0||slot>=kinds.length)
      return unavailable(403,"invalid carousel slot");
    const url=await store.sign(folder+objectName(author,id,slot,kinds[slot]),60);
    return url?result(200,{url}):unavailable(404,"media unavailable");
  }
  if(author!==uid)return unavailable(403,"owner required");
  if(action==="carousel_delete"){
    if(!cleanupAllowed(state,doc.cancelledAt,now))return unavailable(409,"cleanup requires a cancelled or deleted post");
    const ok=await store.remove(kinds.map((kind,index)=>folder+objectName(author,id,index,kind)));
    return result(ok?200:503,{ok});
  }
  const age=now-Date.parse(doc.createdAt??"");
  if(state!=="draft"||!Number.isFinite(age)||age>900000||age< -60000)
    return unavailable(403,"fresh carousel draft required");
  const all=await store.list(author);
  if(all===null)return unavailable(503,"storage unavailable");
  const owned=all.filter(x=>x.name.startsWith(author+"."));
  if(action==="carousel_verify")
    return inventoryReady(author,id,kinds,owned)?result(200,{ok:true}):unavailable(409,"carousel upload incomplete or too large");
  if(action!=="carousel_upload"||slot===null||!Number.isInteger(slot)||slot<0||slot>=kinds.length)
    return unavailable(403,"invalid carousel slot");
  const kind=kinds[slot], name=objectName(author,id,slot,kind);
  const length=Number(request.headers.get("content-length")),type=request.headers.get("content-type");
  if(!Number.isInteger(length)||length<1||length>byteLimit(kind)||type!==mime(kind))
    return unavailable(413,"media size/type");
  // Validate even on retry. A changed size must not acknowledge a previously uploaded object.
  const bytes=new Uint8Array(await request.arrayBuffer());
  if(!validBytes(kind,bytes,length,type))return unavailable(400,"invalid media format");
  const existing=owned.find(x=>x.name===name);
  if(existing)return existing.size===length?result(200,{ok:true}):unavailable(409,"slot media changed; reset draft");
  if(owned.length>=CAROUSEL_MAX_OBJECTS_PER_OWNER)return unavailable(409,"carousel storage full");
  const prefix=author+"."+id+".";
  const album=owned.filter(x=>x.name.startsWith(prefix));
  if(album.some(x=>!Number.isInteger(x.size)||x.size<=0)||
     album.reduce((sum,x)=>sum+x.size,0)+length>CAROUSEL_MAX_BYTES)
    return unavailable(409,"carousel exceeds storage limit");
  const path=folder+name;
  if(!await store.upload(path,bytes,mime(kind)))return unavailable(503,"upload failed");
  const disposition=afterUploadDisposition(await store.readMarkerState());
  if(disposition==="remove"){
    const removed=await store.remove([path]);
    return unavailable(removed?409:503,removed?"upload cancelled":"cancelled upload cleanup pending");
  }
  if(disposition==="retry")return unavailable(503,"could not confirm upload draft");
  return result(200,{ok:true});
}
