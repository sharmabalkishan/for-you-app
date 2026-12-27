import {kindsValid,slotNumber,slotRef,objectName,exactRefs,validBytes,inventoryReady,byteLimit} from "./carousel-policy.ts";
function check(value:unknown){if(!value)throw Error("assertion failed");}
Deno.test("exact ordered references and strict slot paths",()=>{
  const kinds=["image","video"] as const;
  const list=[...kinds];
  check(kindsValid(list));
  check(!kindsValid(["image"])); check(!kindsValid(Array(11).fill("video")));
  check(!kindsValid(["image","text"])); check(slotNumber("slot-9")===9);
  check(slotNumber("slot-01")===null); check(slotNumber("slot-10")===null);
  check(exactRefs("post_1",list,[slotRef("post_1",0),slotRef("post_1",1)]));
  check(!exactRefs("post_1",list,[slotRef("post_1",1),slotRef("post_1",0)]));
  check(!exactRefs("post_1",list,[slotRef("other",0),slotRef("post_1",1)]));
  check(objectName("owner","post_1",1,"video")==="owner.post_1.1.mp4");
});
Deno.test("JPEG or MP4 bytes must match declared size and kind",()=>{
  const jpeg=new Uint8Array([255,216,255,217]);
  check(validBytes("image",jpeg,4,"image/jpeg"));
  check(!validBytes("video",jpeg,4,"video/mp4"));
  check(!validBytes("image",jpeg,3,"image/jpeg"));
  const mp4=new Uint8Array([0,0,0,13,102,116,121,112,0,0,0,0,0]);
  check(validBytes("video",mp4,mp4.length,"video/mp4"));
  check(!validBytes("video",mp4,mp4.length,"image/jpeg"));
});
Deno.test("verify needs all expected immutable objects and bounded aggregate",()=>{
  const kinds=["image","video"] as const;const list=[...kinds];
  const rows=[{name:objectName("owner","p",0,"image"),size:100},{name:objectName("owner","p",1,"video"),size:1000}];
  check(inventoryReady("owner","p",list,rows));
  check(!inventoryReady("owner","p",list,rows.slice(0,1)));
  check(!inventoryReady("other","p",list,rows));
  check(!inventoryReady("owner","p",list,[rows[0],{...rows[1],size:byteLimit("video")+1}]));
  const all=Array(4).fill("video");
  check(!inventoryReady("owner","p",all,all.map((_,i)=>({name:objectName("owner","p",i,"video"),size:byteLimit("video")}))));
});
