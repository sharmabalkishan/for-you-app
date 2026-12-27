import {handleCarousel,type CarouselDoc,type CarouselStore} from "./carousel-handler.ts";
import {objectName,slotRef,CAROUSEL_MAX_BYTES} from "./carousel-policy.ts";
import {afterUploadDisposition,cleanupAllowed} from "./managed-upload-policy.ts";

const owner="alice",id="post_1",now=Date.parse("2026-12-27T05:00:00Z");
const jpeg=new Uint8Array([255,216,255,217]);
const video=new Uint8Array([0,0,0,20,102,116,121,112,0,0,0,0,0]);
function eq(actual:unknown,expected:unknown){if(actual!==expected)throw Error(`Expected ${expected}, got ${actual}`);}
function fixture(kinds:("image"|"video")[]=["image","video"]){
 const doc:CarouselDoc={author:owner,state:"draft",createdAt:new Date(now).toISOString(),kinds,refs:kinds.map((_,i)=>slotRef(id,i)),mediaType:"carousel"};
 const bytes=new Map<string,number>();
 let writes=0,signSeconds=0,afterWrite:string|undefined;
 const store:CarouselStore={
   list:async()=>Array.from(bytes,([path,size])=>({name:path.replace("post-carousel/",""),size})),
   sign:async(path,seconds)=>{signSeconds=seconds;return bytes.has(path)?"https://example.invalid/"+path:null;},
   upload:async(path,data)=>{writes++;bytes.set(path,data.length);if(afterWrite)doc.state=afterWrite;return true;},
   remove:async(paths)=>{paths.forEach(path=>bytes.delete(path));return true;},
   readMarkerState:async()=>doc.state??"unknown"
 };
 const call=(action:string,slot:number|null=null,uid=owner,payload:Uint8Array=jpeg,type="image/jpeg",time=now,d=doc)=>
  handleCarousel(action,uid,id,slot,d,new Request("https://example.invalid",{method:"POST",headers:{"Content-Type":type,"Content-Length":String(payload.length)},body:payload.buffer as ArrayBuffer}),store,time);
 return {doc,bytes,call,writes:()=>writes,signSeconds:()=>signSeconds,onWrite:(s:string)=>{afterWrite=s;}};
}
Deno.test("V25 handler: upload, immutable retry, verify, authorized read and delete",async()=>{
 const f=fixture();
 eq((await f.call("carousel_upload",0,"bob")).status,403);
 eq((await f.call("carousel_upload",0,owner,jpeg,"video/mp4")).status,413);
 eq((await f.call("carousel_upload",0,owner,new Uint8Array([1,2,3,4]))).status,400);
 eq((await f.call("carousel_upload",0)).status,200);
 eq((await f.call("carousel_verify")).status,409);
 eq((await f.call("carousel_upload",0)).status,200);eq(f.writes(),1);
 eq((await f.call("carousel_upload",0,owner,new Uint8Array([255,216,255,0,217]))).status,409);
 eq((await f.call("carousel_upload",1,owner,video,"video/mp4")).status,200);
 eq((await f.call("carousel_verify")).status,200);
 eq((await f.call("carousel_read",1,"bob",jpeg,"image/jpeg",now,{...f.doc,refs:[slotRef(id,1),slotRef(id,0)]})).status,403);
 eq((await f.call("carousel_read",2,"bob")).status,403);
 eq((await f.call("carousel_read",1,"bob")).body.url,"https://example.invalid/post-carousel/"+objectName(owner,id,1,"video"));eq(f.signSeconds(),60);
 f.doc.state="active";eq((await f.call("carousel_delete")).status,409);
 f.doc.state="deleting";eq((await f.call("carousel_delete",null,"bob")).status,403);
 eq((await f.call("carousel_delete")).status,200);eq(f.bytes.size,0);
 eq((await f.call("carousel_read",1,"bob")).status,404);
});
Deno.test("V25 handler: cancellation grace, late write removal, uncertain state preserves bytes",async()=>{
 const f=fixture();
 eq((await f.call("carousel_upload",0)).status,200);
 f.doc.state="cancelling";f.doc.cancelledAt=new Date(now).toISOString();
 eq((await f.call("carousel_upload",1,owner,video,"video/mp4")).status,403);
 eq((await f.call("carousel_verify")).status,403);
 eq((await f.call("carousel_delete",null,owner,jpeg,"image/jpeg",now+179999)).status,409);
 eq((await f.call("carousel_delete",null,owner,jpeg,"image/jpeg",now+180000)).status,200);
 const late=fixture();late.onWrite("cancelling");
 eq((await late.call("carousel_upload",0)).status,409);eq(late.bytes.size,0);
 const uncertain=fixture();uncertain.onWrite("unknown");
 eq((await uncertain.call("carousel_upload",0)).status,503);eq(uncertain.bytes.size,1);
 eq(cleanupAllowed("draft",undefined,now),false);eq(cleanupAllowed("draft",undefined,now,true),true);
 eq(afterUploadDisposition("active"),"keep");eq(afterUploadDisposition("missing"),"remove");
});
Deno.test("V25 handler: total album size cap is enforced before writing more bytes",async()=>{
 const f=fixture(["video","video","video","image"]);
 for(let i=0;i<3;i++)f.bytes.set("post-carousel/"+objectName(owner,id,i,"video"),CAROUSEL_MAX_BYTES/3);
 eq((await f.call("carousel_upload",3)).status,409);eq(f.writes(),0);
});
