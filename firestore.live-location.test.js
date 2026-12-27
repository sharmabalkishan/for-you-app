const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { test } = require('node:test');
const fs = require('node:fs');
const firebase = require('firebase/compat/app'); require('firebase/compat/firestore');
const fb=firebase.default||firebase;
const [host,portString]=(process.env.FIRESTORE_EMULATOR_HOST||'127.0.0.1:8086').split(':');
const port=Number(portString), A='alice_uid', B='bob_uid', E='eve_uid', pair=[A,B].sort().join('_');
const path='chats/'+pair+'/liveLocations/'+A;
const stamp=()=>fb.firestore.FieldValue.serverTimestamp();
const point=(over={})=>({ownerUid:A,recipientUid:B,sessionId:'session_1',latitudeE3:28612,longitudeE3:77220,startedAt:stamp(),updatedAt:stamp(),...over});
async function run(task, legacy=false){
 const env=await initializeTestEnvironment({projectId:legacy?'demo-live-legacy':'demo-live-staged',firestore:{host,port,rules:fs.readFileSync(legacy?'docs/production-v6-reference.rules':'firestore.rules','utf8')}});
 try{
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc('chats/'+pair).set({participantUids:[A,B],status:'active',theme:'Soft Love',createdAt:new Date(),updatedAt:new Date()}));
  const a=env.authenticatedContext(A).firestore(), b=env.authenticatedContext(B).firestore(), e=env.authenticatedContext(E).firestore(), un=env.unauthenticatedContext().firestore();
  await task(a,b,e,un,env);
 } finally {await env.cleanup();}
}
test('Only consenting owner and exact accepted recipient can start/get/update/delete; no list',()=>run(async(a,b,e,un)=>{
 await assertSucceeds(b.doc(path).get()); // listen for future session while absent
 await assertFails(e.doc(path).get());
 await assertFails(un.doc(path).get());
 await assertFails(b.doc(path).set(point()));
 await assertFails(a.doc(path).set(point({recipientUid:E})));
 await assertFails(a.doc(path).set(point({latitudeE3:28.123456})));
 await assertFails(a.doc(path).set(point({longitudeE3:181000})));
 await assertFails(a.doc(path).set(point({extra:'private'})));
 await assertSucceeds(a.doc(path).set(point()));
 await assertSucceeds(b.doc(path).get());
 await assertFails(e.doc(path).get());
 await assertFails(un.doc(path).get());
 await assertFails(b.collection('chats/'+pair+'/liveLocations').get());
 await assertFails(a.collection('chats/'+pair+'/liveLocations').get());
 await assertFails(b.doc(path).update({latitudeE3:113,updatedAt:stamp()}));
 await assertFails(b.doc(path).delete());
 await assertFails(a.doc(path).update({recipientUid:E,updatedAt:stamp()}));
 await assertFails(a.doc(path).update({startedAt:stamp(),updatedAt:stamp()}));
 await assertSucceeds(a.doc(path).update({latitudeE3:28700,updatedAt:stamp()}));
 await assertSucceeds(a.doc(path).delete());
 await assertSucceeds(b.doc(path).get());
}));
test('Expiry, stale point and blocked relationships prevent reads/continuation',()=>run(async(a,b,e,un,env)=>{
 const seed=async (p,extra)=>env.withSecurityRulesDisabled(async ctx=>{const d=ctx.firestore();await d.doc(path).set(p);if(extra)await extra(d);});
 const stale=new Date(Date.now()-91_000), pastHour=new Date(Date.now()-3_601_000), now=new Date();
 await seed(point({startedAt:stale,updatedAt:stale}));
 await assertFails(b.doc(path).get());
 await assertFails(a.doc(path).update({latitudeE3:1,updatedAt:stamp()}));
 await seed(point({startedAt:pastHour,updatedAt:now}));
 await assertFails(b.doc(path).get());
 await assertFails(a.doc(path).update({latitudeE3:1,updatedAt:stamp()}));
 await assertSucceeds(a.doc(path).set(point({sessionId:'new_consented_session'})));
 await assertSucceeds(b.doc(path).get());
 await seed(point({startedAt:now,updatedAt:now}),async d=>d.doc('users/'+B+'/blockedUsers/'+A).set({blockedUid:A}));
 await assertFails(b.doc(path).get());
 await assertFails(a.doc(path).set(point({sessionId:'blocked_new'})));
 await assertSucceeds(a.doc(path).delete());
 await env.withSecurityRulesDisabled(async ctx=>{const d=ctx.firestore();await d.doc('users/'+B+'/blockedUsers/'+A).delete();await d.doc('chats/'+pair).update({status:'request'});});
 await assertFails(a.doc(path).set(point()));
 await assertFails(b.doc(path).get());
}));
test('Legacy rules have no live sharing access; prior chat access is unchanged',()=>run(async(a,b,e,un)=>{
 await assertFails(a.doc(path).set(point()));
 await assertFails(b.doc(path).get());
 await assertSucceeds(a.doc('chats/'+pair).get());
},true));
