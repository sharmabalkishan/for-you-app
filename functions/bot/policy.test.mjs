import test from "node:test";
import assert from "node:assert/strict";
import {hourBucket,validMedia,postData} from "./policy.mjs";
const allowed=new Set(["media.example.test"]);
const good={state:"ready",approved:true,rightsConfirmed:true,rightsReference:"owner supplied licence",mediaType:"video",used:false,durationSec:15,mediaUrl:"https://media.example.test/clip.mp4",thumbnailUrl:"https://media.example.test/thumb.jpg",caption:"Movie-themed original clip"};
test("UTC bucket stable during hour and distinct next hour",()=>{
 assert.equal(hourBucket(new Date("2026-12-25T18:00:00Z")),hourBucket(new Date("2026-12-25T18:59:59Z")));
 assert.notEqual(hourBucket(new Date("2026-12-25T18:59:59Z")),hourBucket(new Date("2026-12-25T19:00:00Z")));
});
test("Only approved unused licensed short clips at allowed hosts",()=>{
 assert.equal(validMedia(good,allowed),true);
 for(const bad of [{approved:false},{rightsConfirmed:false},{rightsReference:""},{used:true},{durationSec:16},{mediaUrl:"https://unknown.example/clip"},{mediaUrl:"http://media.example.test/x"},{thumbnailUrl:""},{mediaType:"text"}])assert.equal(validMedia({...good,...bad},allowed),false);
});
test("Existing native media schema, bot UID and zero counters",()=>{
 const data=postData(good,{fullName:"For You AI",username:"foryou_ai"},"bot123","timestamp");
 assert.equal(data.authorId,"bot123");assert.equal(data.mediaType,"video");
 assert.deepEqual(data.mediaUrls,[good.mediaUrl]);assert.equal(data.likesCount,0);assert.equal(data.commentsCount,0);
});
