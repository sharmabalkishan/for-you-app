import test from "node:test";
import assert from "node:assert/strict";
import {hourBucket,greetingSlot,validMedia,postData,greetingText,eligibleGreetingUser,BOTS} from "./policy.mjs";
import {publishBot,greetBot,runSchedule} from "./runner.mjs";
import fs from "node:fs";
const fixture=JSON.parse(fs.readFileSync(new URL("./original-media-pool.json",import.meta.url),"utf8")).photos[0];
const fakeRender=async()=>({mediaUrl:fixture,overlayVersion:1});
const hosts=new Set(["media.example.test"]);
const photo={botId:"sanvi",state:"ready",approved:true,rightsConfirmed:true,rightsReference:"owner-approved photo",mediaType:"photo",mediaUrl:"https://media.example.test/photo.jpg",caption:"दिल से मुस्कान आए,\nहर सुबह खुशियाँ लाए।",reuseAllowed:true};
const clip={...photo,botId:"jordan",mediaType:"video",mediaUrl:"https://media.example.test/video.mp4",thumbnailUrl:"https://media.example.test/thumb.jpg",durationSec:15};
const profile={userId:"alice",profileCompleted:true,voiceScheduleEnabled:true,voiceMuted:false,notificationsEnabled:true};
const stamp=()=>new Date("2026-12-26T03:30:00Z");

test("Hourly bucket uses IST boundary rather than UTC boundary",()=>{
  assert.equal(hourBucket(new Date("2026-12-26T03:29:59Z")),"2026_12_26_08");
  assert.equal(hourBucket(new Date("2026-12-26T03:30:00Z")),"2026_12_26_09");
  assert.equal(hourBucket(new Date("2026-12-26T04:29:59Z")),"2026_12_26_09");
});
test("Greeting windows are 09:00, 13:00, 22:30 IST; no backlog outside windows",()=>{
  const at=t=>greetingSlot(new Date("2026-12-26T"+t+"Z"));
  assert.equal(at("03:29:59"),null); assert.equal(at("03:30:00").type,"morning");
  assert.equal(at("04:30:00"),null); assert.equal(at("07:30:00").type,"afternoon");
  assert.equal(at("16:59:59"),null); assert.equal(at("17:00:00").type,"night");
  assert.equal(at("17:59:59").type,"night"); assert.equal(at("18:00:00"),null);
});
test("Only authorised photo or <=15s clip with 2–4 line shayari and matching bot",()=>{
  assert.equal(validMedia(photo,"sanvi",hosts,"h"),true);
  assert.equal(validMedia(clip,"jordan",hosts,"h"),true);
  for(const invalid of [{mediaType:"text"},{caption:""},{caption:"just text"},{approved:false},{rightsConfirmed:false},{rightsReference:""},{mediaUrl:"http://media.example.test/p"},{mediaUrl:"https://other.example/p"},{botId:"jordan"},{lastUsedBucket:"h"},{used:true,reuseAllowed:false}]){
    assert.equal(validMedia({...photo,...invalid},"sanvi",hosts,"h"),false);
  }
  assert.equal(validMedia({...clip,durationSec:16},"jordan",hosts,"h"),false);
  assert.equal(validMedia({...clip,thumbnailUrl:""},"jordan",hosts,"h"),false);
});
test("Posts preserve existing native media schema and visible bot identity",()=>{
  const p=postData(photo,BOTS[0],{username:"sanvi.ai"},"auth_sanvi",stamp(),{mediaUrl:fixture,poem:photo.caption,sourceKey:"test",license:"Owner-approved"});
  assert.equal(p.authorId,"auth_sanvi");assert.equal(p.botId,"sanvi");assert.equal(p.botPost,true);
  assert.equal(p.authorName,"Sanvi");assert.equal(p.mediaType,"photo");assert.equal(p.postType,"shayari");
  assert.deepEqual(p.mediaUrls,[fixture]);assert.equal(p.caption,"Like • Comment");assert.equal(p.shayariText,photo.caption); assert.equal(p.shayariOverlayVersion,1);assert.equal(p.likesCount,0);assert.equal(p.commentsCount,0);assert.equal(p.shareCount,0);
});
test("Greetings use existing AI role and settings eligibility",()=>{
  for(const b of BOTS)for(const [type,label] of [["morning","Good Morning"],["afternoon","Good Afternoon"],["night","Good Night"]])assert.ok(greetingText(b.id,type).startsWith(label));
  assert.equal(eligibleGreetingUser(profile),true);
  assert.equal(eligibleGreetingUser({...profile,voiceScheduleEnabled:false}),false);
  assert.equal(eligibleGreetingUser({...profile,voiceMuted:true}),false);
  assert.equal(eligibleGreetingUser({...profile,notificationsEnabled:false}),false);
});

// Tiny in-memory transaction double for runner behavior. Production Firestore transactions
// additionally retry on contention; deterministic IDs and create preconditions enforce uniqueness.
function memoryDb(initial={}){
  const rows=new Map(Object.entries(initial));
  const ref=path=>({path,id:path.split("/").at(-1),collection:name=>query(path+"/"+name),get:async()=>snap(path)});
  const snap=path=>({id:path.split("/").at(-1),ref:ref(path),exists:rows.has(path),data:()=>rows.get(path)});
  const query=(path,filters=[],max=Infinity)=>({path,doc:id=>ref(path+"/"+id),
    where:(field,_op,value)=>query(path,[...filters,[field,value]],max),limit:n=>query(path,filters,n),
    get:async()=>{const docs=[...rows.keys()].filter(p=>p.startsWith(path+"/")&&p.split("/").length===path.split("/").length+1&&filters.every(([k,v])=>rows.get(p)?.[k]===v)).slice(0,max).map(snap);return {docs,empty:docs.length===0};}});
  return {rows,collection:name=>query(name),runTransaction:async fn=>{
    const staged=[];const result=await fn({get:r=>r.get(),create:(r,v)=>{if(rows.has(r.path))throw Error("already exists");staged.push(()=>rows.set(r.path,v));},update:(r,v)=>staged.push(()=>rows.set(r.path,{...rows.get(r.path),...v}))});
    staged.forEach(f=>f());return result;
  }};
}
test("Both bots publish once per hour, rotate reusable assets, consume one-use items",async()=>{
  const db=memoryDb({"botMediaQueue/a":photo,"botMediaQueue/b":{...photo,mediaUrl:"https://media.example.test/b.jpg"},"botMediaQueue/c":{...clip,reuseAllowed:false}});
  const args={db,bot:BOTS[0],uid:"sanvi_uid",profile:{username:"sanvi.ai"},allowedHosts:hosts,bucket:"2026_12_26_09",stamp,apply:true,render:fakeRender};
  assert.equal(await publishBot(args),"published");
  assert.equal(await publishBot(args),"already posted");
  assert.equal(await publishBot({...args,bucket:"2026_12_26_10"}),"published");
  assert.equal(db.rows.get("botRuns/hourly_sanvi_2026_12_26_09").queueId,"a");
  assert.equal(db.rows.get("botRuns/hourly_sanvi_2026_12_26_10").queueId,"b");
  assert.equal(await publishBot({...args,bot:BOTS[1],uid:"jordan_uid",profile:{username:"jordan.ai"}}),"published");
  assert.equal(db.rows.get("botMediaQueue/c").state,"used");
  assert.equal(await publishBot({...args,bot:BOTS[1],bucket:"2026_12_26_10"}),"approved media pool empty");
  assert.equal([...db.rows.keys()].filter(k=>k.startsWith("posts/")).length,3);
});
test("Dry-run does not mutate posts or messages",async()=>{
  const db=memoryDb({"botMediaQueue/a":photo,"users/alice":profile,"users/alice/aiChats/sanvi/messages/user1":{role:"user"}});
  const before=db.rows.size;
  assert.equal(await publishBot({db,bot:BOTS[0],uid:"sanvi_uid",profile:{username:"sanvi"},allowedHosts:hosts,bucket:"h",stamp,apply:false}),"approved media available");
  assert.equal(await greetBot({db,bot:BOTS[0],uid:"alice",slot:{type:"morning",key:"2026_12_26_morning"},stamp,apply:false}),"eligible");
  assert.equal(db.rows.size,before);
});
test("Existing, opted-in chats receive one message per bot and slot, even after deletion",async()=>{
  const db=memoryDb({"users/alice":profile,"users/alice/aiChats/sanvi/messages/user1":{role:"user"},"users/alice/aiChats/jordan/messages/user2":{role:"user"},"users/bob":{...profile,voiceScheduleEnabled:false},"users/bob/aiChats/sanvi/messages/user1":{role:"user"},"users/charlie":profile});
  const slot={type:"morning",key:"2026_12_26_morning"};
  const args={db,bot:BOTS[0],uid:"alice",slot,stamp,apply:true};
  assert.equal(await greetBot(args),"sent");assert.equal(await greetBot(args),"already greeted");
  assert.equal(await greetBot({...args,bot:BOTS[1]}),"sent");
  const path="users/alice/aiChats/sanvi/messages/scheduled_"+slot.key;
  assert.equal(db.rows.get(path).role,"model");
  db.rows.delete(path);assert.equal(await greetBot(args),"already greeted");
  assert.equal(await greetBot({...args,uid:"bob"}),"ineligible");
  assert.equal(await greetBot({...args,uid:"charlie"}),"ineligible");
});
test("Night-only run never posts or scans bot accounts; no greeting outside time window",async()=>{
  const db=memoryDb({"users/alice":profile,"users/alice/aiChats/sanvi/messages/u":{role:"user"}});
  const args={db,verifyBot:()=>{throw Error("unexpected");},allowedHosts:hosts,botUids:{},recipientUids:["alice"],stamp,applyPosts:true,applyGreetings:true,mode:"night",log:()=>{}};
  assert.equal(await runSchedule({...args,now:new Date("2026-12-26T17:00:00Z")}),0);
  assert.equal(await runSchedule({...args,now:new Date("2026-12-26T18:00:00Z")}),0);
  assert.equal([...db.rows.keys()].filter(k=>k.startsWith("posts/")).length,0);
  assert.equal(db.rows.has("users/alice/aiChats/sanvi/messages/scheduled_2026_12_26_night"),true);
});


test("Original offline JPEG pool validates for both companions with no external storage host",async()=>{
  const fs=await import("node:fs");
  const pool=JSON.parse(fs.readFileSync(new URL("./original-media-pool.json",import.meta.url),"utf8"));
  assert.equal(pool.photos.length,6);
  for(const bot of BOTS){
    for(let i=0;i<pool.photos.length;i++){
      const item={...photo,botId:bot.id,mediaUrl:pool.photos[i],caption:pool.captions[bot.id][i]};
      assert.equal(validMedia(item,bot.id,new Set(),"h"),true);
    }
  }
  assert.equal(validMedia({...photo,mediaUrl:"data:image/jpeg;base64,eA=="}, "sanvi",new Set(),"h"),false);
  assert.equal(validMedia({...clip,mediaUrl:pool.photos[0]}, "jordan",new Set(),"h"),false);
});


test("Owner-enabled all-real greeting mode honors existing app default, mute, opt-out and bot exclusion",async()=>{
  const {eligibleRealGreetingUser}=await import("./policy.mjs");
  const real={userId:"alice",profileCompleted:true};
  assert.equal(eligibleRealGreetingUser(real,"alice"),true);
  for(const changes of [{voiceScheduleEnabled:false},{voiceMuted:true},{notificationsEnabled:false},{isBot:true},{botId:"sanvi"},{profileCompleted:false},{userId:"other"}]){
    assert.equal(eligibleRealGreetingUser({...real,...changes},"alice"),false);
  }
  assert.equal(eligibleRealGreetingUser({...real,userId:"foryou_sanvi_official"},"foryou_sanvi_official"),false);
  const db=memoryDb({"users/alice":real,"users/bob":{...real,userId:"bob",voiceMuted:true},"users/charlie":{...real,userId:"charlie"},"users/charlie/blockedUsers/foryou_sanvi_official":{}});
  const args={db,bot:BOTS[0],uid:"alice",slot:{type:"afternoon",key:"2026_12_26_afternoon"},stamp,apply:true,audience:"all-real"};
  assert.equal(await greetBot(args),"sent");
  assert.equal(await greetBot(args),"already greeted");
  assert.equal(await greetBot({...args,bot:BOTS[1]}),"sent");
  assert.equal(await greetBot({...args,uid:"bob"}),"ineligible");
  assert.equal(await greetBot({...args,uid:"charlie"}),"ineligible");
  assert.equal([...db.rows.keys()].filter(k=>k.includes("/messages/scheduled_")).length,2);
});
test("Audience discovery verifies Firebase Auth, skips disabled/missing users, and refuses partial broadcasts",async()=>{
  const {findRealGreetingRecipients,MAX_REAL_RECIPIENTS}=await import("./greeting-audience.mjs");
  const profile=(id,extra={})=>({id,data:()=>({userId:id,profileCompleted:true,...extra})});
  const query=docs=>({collection:()=>({where:()=>({select:()=>({limit:()=>({get:async()=>({docs})})})})})});
  const docs=[profile("alice"),profile("bob"),profile("deleted"),profile("muted",{voiceMuted:true}),profile("bot",{isBot:true})];
  const auth={getUsers:async ids=>({users:ids.filter(i=>i.uid!=="deleted").map(({uid})=>({uid,disabled:uid==="bob"}))})};
  assert.deepEqual(await findRealGreetingRecipients(query(docs),auth),["alice"]);
  const many=Array.from({length:MAX_REAL_RECIPIENTS+1},(_,i)=>profile("user_"+i));
  await assert.rejects(findRealGreetingRecipients(query(many),auth),/no partial broadcast/);
});

test("Only a committed new scheduled AI model message sends an account-scoped alert",async()=>{
  const {scheduledAiAlert,notifyScheduledAi}=await import("./scheduled-ai-alert.mjs");
  const real={userId:"alice",profileCompleted:true,notificationsEnabled:true,fcmToken:"test-token",fcmTokens:["test-token","second-token"]};
  const db=memoryDb({"users/alice":real});
  let delivered=0;
  const args={db,bot:BOTS[0],uid:"alice",slot:{type:"afternoon",key:"2026_12_26_afternoon"},stamp,apply:true,audience:"all-real",
    notify:async delivery=>{
      assert.equal(db.rows.get("users/alice/aiChats/sanvi/messages/scheduled_2026_12_26_afternoon").role,"model");
      assert.equal(delivery.uid,"alice");
      return notifyScheduledAi({send:async msg=>{
        assert.equal(msg.data.recipientId,"alice");assert.equal(msg.data.botId,"sanvi");
        assert.equal(msg.data.title,"Sanvi");assert.ok(msg.data.body.startsWith("Good Afternoon"));
        delivered++;
      }},delivery);
    }};
  assert.equal(await greetBot({...args,apply:false}),"eligible");assert.equal(delivered,0);
  assert.equal(await greetBot(args),"sent");assert.equal(delivered,2);
  assert.equal(await greetBot(args),"already greeted");assert.equal(delivered,2);
  assert.equal(scheduledAiAlert({uid:"alice",bot:BOTS[0],messageId:"scheduled_x",text:"Hello",profile:{...real,notificationsEnabled:false}}).length,0);
  assert.equal(scheduledAiAlert({uid:"alice",bot:BOTS[0],messageId:"scheduled_x",text:"Hello",profile:{...real,userId:"bob"}}).length,0);
});

test("Sanvi and Jordan cannot reuse an identical photo or poem on any later hour/day",async()=>{
  const {hash}=await import("./photo-source.mjs");
  const candidate={sourceType:"commons-cc0",sourceKey:hash("first original"),license:"https://creativecommons.org/publicdomain/zero/1.0/",url:"https://upload.wikimedia.org/photo.jpg",sourceUrl:"https://commons.wikimedia.org/wiki/File:Photo.jpg"};
  const second={...candidate,sourceKey:hash("second original")};
  const findPhotos=async()=>[candidate,second];
  const db=memoryDb({});
  const args={db,bot:BOTS[0],uid:"sanvi_uid",profile:{username:"sanvi"},allowedHosts:hosts,bucket:"2026_12_26_09",stamp,apply:true,render:fakeRender,findPhotos};
  assert.equal(await publishBot(args),"published");
  assert.equal(await publishBot({...args,bot:BOTS[1],uid:"jordan_uid"}),"published");
  const p=db.rows.get("posts/hourly_sanvi_2026_12_26_09"),q=db.rows.get("posts/hourly_jordan_2026_12_26_09");
  assert.notEqual(p.photoSourceKey,q.photoSourceKey);assert.notEqual(p.shayariText,q.shayariText);
  assert.equal(p.caption,"Like • Comment");assert.equal(q.caption,"Like • Comment");
  assert.match(await publishBot({...args,bucket:"2026_12_27_09"}),/fresh photo unavailable/);
  assert.equal(await publishBot({...args,bucket:"2026_12_27_09",findPhotos:async()=>[{...candidate,sourceKey:hash("third")}],render:async()=>{throw Error("bad render")}}),"fresh photo unavailable (no repeat or unrendered post)");
  assert.equal([...db.rows.keys()].filter(k=>k.startsWith("posts/")).length,2);
});

test("Commons thumbnail CDN supports strict CC0 photos and rejects lookalike hosts",async()=>{
  const {commonsPhoto,photoBytes,freshCommonsPhotos}=await import("./photo-source.mjs");
  const thumb="https://thumb.wikimedia.org/wikipedia/commons/thumb/a/ab/Sunset.jpg/960px-Sunset.jpg?utm_source=commons.wikimedia.org";
  const original="https://upload.wikimedia.org/wikipedia/commons/a/ab/Sunset.jpg";
  const meta={LicenseShortName:{value:"CC0"},LicenseUrl:{value:"https://creativecommons.org/publicdomain/zero/1.0/"},Restrictions:{value:""}};
  const page={pageid:123,title:"File:Sunset.jpg",imageinfo:[{width:2000,height:1400,mime:"image/jpeg",sha1:"a".repeat(40),url:original,thumburl:thumb,descriptionurl:"https://commons.wikimedia.org/wiki/File:Sunset.jpg",extmetadata:meta}]};
  const c=commonsPhoto(page);assert.ok(c);assert.equal(c.url,thumb);
  assert.equal(commonsPhoto({...page,imageinfo:[{...page.imageinfo[0],thumburl:"https://thumb.wikimedia.org.evil.example/wikipedia/commons/thumb/a.jpg",url:original}]}).url,original);
  assert.equal(commonsPhoto({...page,imageinfo:[{...page.imageinfo[0],thumburl:"https://thumb.wikimedia.org/non-commons/a.jpg",url:"https://evil.example/a.jpg"}]}),null);
  assert.equal(commonsPhoto({...page,imageinfo:[{...page.imageinfo[0],extmetadata:{...meta,LicenseShortName:{value:"CC BY"}}}]}),null);
  const bytes=Buffer.from(fixture.slice(23),"base64");
  assert.deepEqual(await photoBytes(c,{fetchImpl:async url=>{assert.equal(url,thumb);return new Response(bytes,{headers:{"content-type":"image/jpeg"}})}}),bytes);
  await assert.rejects(photoBytes({...c,url:"https://thumb.wikimedia.org.evil.example/wikipedia/commons/thumb/a.jpg"},{fetchImpl:()=>{throw Error("should not fetch")}}),/Invalid photo host/);
  let calls=0;
  const photos=await freshCommonsPhotos(BOTS[0],"2026_12_28_23",{fetchImpl:async url=>{
    calls++;if(calls===1)throw new Error("temporary network failure");
    const prefix=new URL(url).searchParams.get("gcmstartsortkeyprefix");
    return new Response(JSON.stringify({query:{pages:[{...page,pageid:calls,title:"File:"+prefix+".jpg",imageinfo:[{...page.imageinfo[0],sha1:String(calls).repeat(40)}]}]}}));
  }});
  assert.equal(calls,3);assert.equal(photos.length,2);
});
