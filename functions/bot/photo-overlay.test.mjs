import test from "node:test";
import assert from "node:assert/strict";
import {readFile,mkdir,writeFile} from "node:fs/promises";
import {commonsPhoto,hash,freshCommonsPhotos,photoBytes} from "./photo-source.mjs";
import {renderShayariPhoto,validOverlay} from "./photo-overlay.mjs";
import {poemCandidates} from "./poems.mjs";
import {BOTS} from "./policy.mjs";
const pool=JSON.parse(await readFile(new URL("./original-media-pool.json",import.meta.url),"utf8"));
const source=(i)=>Buffer.from(pool.photos[i].slice(23),"base64");
const bucket="2026_12_28_12";
const sample={pageid:123,title:"File:Golden sunset.jpg",imageinfo:[{mime:"image/jpeg",width:1200,height:1000,url:"https://upload.wikimedia.org/sample.jpg",descriptionurl:"https://commons.wikimedia.org/wiki/File:Golden_sunset.jpg",sha1:"abcdef123456abcdef123456abcdef",extmetadata:{LicenseShortName:{value:"CC0"},LicenseUrl:{value:"https://creativecommons.org/publicdomain/zero/1.0/"},Copyrighted:{value:"False"}}}]};
test("CC0 candidate metadata and origin checks fail closed",()=>{
  assert.ok(commonsPhoto(sample));assert.equal(commonsPhoto(sample).sourceKey,hash("commons-original:"+sample.imageinfo[0].sha1));
  for(const value of ["CC BY-SA 4.0","Public domain","unknown"]){const bad=structuredClone(sample);bad.imageinfo[0].extmetadata.LicenseShortName.value=value;assert.equal(commonsPhoto(bad),null);}
  const bad=structuredClone(sample);bad.imageinfo[0].url="https://other.example/photo.jpg";assert.equal(commonsPhoto(bad),null);
  const restricted=structuredClone(sample);restricted.imageinfo[0].extmetadata.Restrictions={value:"personality rights"};assert.equal(commonsPhoto(restricted),null);
});
test("Both bot poem lanes are distinct, daily variation, no reuse within 60 days",()=>{
  const all=new Set();
  for(const bot of BOTS)for(let i=0;i<24*60;i++){
    const t=new Date(Date.UTC(2026,0,1)+i*3600000).toISOString().slice(0,13).replaceAll("-","_").replace("T","_");
    const poem=poemCandidates(bot.id,t,1)[0];
    assert.equal(poem.split("\n").length,2);
    assert.ok(!all.has(poem));all.add(poem);
  }
});
test("Real JPEG rendering creates readable-size portrait image on both distinct original photos",async()=>{
  await mkdir("qa-bot-photos",{recursive:true});
  for(let i=0;i<BOTS.length;i++){
    const bot=BOTS[i],poem=poemCandidates(bot.id,bucket,1)[0];
    const result=await renderShayariPhoto(source(i),poem,bot.name);
    assert.equal(result.width,720);assert.equal(result.height,900);
    assert.equal(result.overlayVersion,1);assert.ok(validOverlay(result.mediaUrl));
    assert.notEqual(result.mediaUrl,pool.photos[i]);
    await writeFile("qa-bot-photos/"+bot.id+".jpg",Buffer.from(result.mediaUrl.slice(23),"base64"));
  }
});
test("Photo source read-only smoke uses explicit CC0 only, no live post or credentials",async t=>{
  if(process.env.BOT_TEST_LIVE_COMMONS!=="true"){t.skip("offline policy run");return;}
  const used=new Set();
  for(const bot of BOTS){
    const candidates=await freshCommonsPhotos(bot,bucket);const c=candidates.find(x=>!used.has(x.sourceKey));
    assert.ok(c,"Distinct licensed photo not found");used.add(c.sourceKey);
    const image=await photoBytes(c);
    const result=await renderShayariPhoto(image,poemCandidates(bot.id,bucket,1)[0],bot.name);
    assert.ok(validOverlay(result.mediaUrl));
    await mkdir("qa-bot-photos",{recursive:true});
    await writeFile("qa-bot-photos/"+bot.id+"-fresh.jpg",Buffer.from(result.mediaUrl.slice(23),"base64"));
  }
});
