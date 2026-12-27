const { initializeTestEnvironment, assertFails, assertSucceeds } = require('@firebase/rules-unit-testing');
const { test } = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const firebase = require('firebase/compat/app'); require('firebase/compat/firestore');
const fb=firebase.default||firebase;
const [host,portString]=(process.env.FIRESTORE_EMULATOR_HOST||'127.0.0.1:8085').split(':');
const port=Number(portString), ALICE='alice_uid', BOB='bob_uid', EVE='eve_uid', pair=[ALICE,BOB].sort().join('_');
const ts=()=>new Date(Date.now()-5000);
async function exercise(path, legacy){
 const env=await initializeTestEnvironment({projectId:legacy?'demo-foryou-last-deployed':'demo-foryou-v26-staged',firestore:{host,port,rules:fs.readFileSync(path,'utf8')}});
 try{
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async ctx=>{const d=ctx.firestore();const name='alice';const profile={userId:ALICE,fullName:'Alice',username:name,gender:'Girl',friendCode:'FY-ALICE123',createdAt:ts(),updatedAt:ts()};
   await d.doc('users/'+ALICE).set(profile);await d.doc('directory/'+ALICE).set({...profile,usernameLower:name,fullNameLower:'alice',privateProfile:false});
   await d.doc('chats/'+pair).set({participantUids:[ALICE,BOB],theme:'Soft Love',status:'active',lastMessage:'Hello',lastSenderId:BOB,unreadBy:[ALICE],unreadCounts:{[ALICE]:1,[BOB]:2},createdAt:ts(),updatedAt:ts()});
   await d.doc('chats/'+pair+'/messages/test_message').set({senderId:BOB,receiverId:ALICE,participantUids:[ALICE,BOB],type:'text',text:'Hello',readBy:[BOB],createdAt:ts()});
  });
  const a=env.authenticatedContext(ALICE).firestore(),b=env.authenticatedContext(BOB).firestore(),e=env.authenticatedContext(EVE).firestore();
  // Owner photo-only update must work even when profileHandles is not deployed yet.
  const photo='data:image/jpeg;base64,AA==';let batch=a.batch();
  batch.update(a.doc('users/'+ALICE),{photoUrl:photo,updatedAt:ts()});batch.update(a.doc('directory/'+ALICE),{photoUrl:photo,updatedAt:ts()});await assertSucceeds(batch.commit());
  await assertFails(b.doc('users/'+ALICE).get());await assertFails(b.doc('users/'+ALICE).update({photoUrl:photo,updatedAt:ts()}));
  // Old service denies optional data, not the legitimate chat query itself.
  await assertSucceeds(a.collection('chats').where('participantUids','array-contains',ALICE).get());
  const pref=a.collection('users/'+ALICE+'/inboxPreferences');
  if(legacy){await assertFails(a.doc('profileHandles/alice').get());await assertFails(pref.get());await assertFails(a.doc('users/'+ALICE).update({links:[],updatedAt:ts()}));}
  else {await assertSucceeds(a.doc('profileHandles/alice').get());await assertSucceeds(pref.get());await assertSucceeds(a.doc('users/'+ALICE).update({links:[],updatedAt:ts()}));await assertSucceeds(a.doc('users/'+ALICE+'/inboxPreferences/'+pair).set({markedUnread:false}));}
  await assertFails(e.doc('chats/'+pair).get());await assertFails(b.collection('users/'+ALICE+'/inboxPreferences').get());
  // Reset our unread badge independently of the optional sender-side thread readAt field.
  const ref=a.doc('chats/'+pair);const readAt={[`readAt.${ALICE}`]:fb.firestore.FieldValue.serverTimestamp()};
  if(legacy)await assertFails(ref.update({'unreadBy':fb.firestore.FieldValue.arrayRemove(ALICE),[`unreadCounts.${ALICE}`]:0,...readAt}));
  await assertSucceeds(ref.update({'unreadBy':fb.firestore.FieldValue.arrayRemove(ALICE),[`unreadCounts.${ALICE}`]:0}));
  const observed=(await ref.get()).data();assert.equal(observed.unreadCounts[ALICE],0);assert.equal(observed.unreadCounts[BOB],2);assert.ok(!observed.unreadBy.includes(ALICE));
  if(legacy)await assertFails(ref.update(readAt));else await assertSucceeds(ref.update(readAt));
  // Per-message read receipt is authorized only to actual participant, and can be skipped by UI privacy preference.
  await assertSucceeds(a.doc('chats/'+pair+'/messages/test_message').update({readBy:fb.firestore.FieldValue.arrayUnion(ALICE)}));
  await assertFails(e.doc('chats/'+pair+'/messages/test_message').update({readBy:fb.firestore.FieldValue.arrayUnion(EVE)}));
 } finally {await env.cleanup();}
}
test('Backward compatibility: last successfully deployed V6 rules',()=>exercise('docs/production-v6-reference.rules',true));
test('Forward compatibility: V26 staged rules',()=>exercise('firestore.rules',false));
