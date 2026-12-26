undefined

test("Activity proof prevents fabricated follows, likes, replies and duplicate delivery overwrite",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const digest=(s)=>"act_"+require("node:crypto").createHash("sha256").update(s).digest("hex");
  const item=(type,target,event)=>({recipientId:BOB,actorId:ALICE,actorName:"Alice",type,message:"Activity",targetId:target,eventId:event,read:false,createdAt:ts});
  const ref=(name)=>a.doc("users/"+BOB+"/notifications/"+digest(name));
  await assertFails(ref("follow").set(item("follow",ALICE,ALICE)));
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const db=ctx.firestore();
    await db.doc("users/"+BOB+"/followers/"+ALICE).set({createdAt:pastTs()});
    await db.doc("posts/activity_post").set({authorId:BOB,audience:"public"});
    await db.doc("posts/activity_post/comments/root").set({authorId:BOB,text:"Root"});
    await db.doc("posts/activity_post/comments/reply").set({authorId:ALICE,parentCommentId:"root",text:"Reply"});
  });
  await assertSucceeds(ref("follow").set(item("follow",ALICE,ALICE)));
  await assertFails(ref("follow").set(item("follow",ALICE,ALICE)));
  await assertFails(ref("like").set(item("post_like","activity_post","activity_post")));
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("posts/activity_post/likes/"+ALICE).set({userId:ALICE}));
  await assertSucceeds(ref("like").set(item("post_like","activity_post","activity_post")));
  await assertSucceeds(ref("reply").set(item("comment_reply","activity_post","reply")));
  await assertFails(ref("fakeReply").set(item("comment_reply","activity_post","root")));
  await assertFails(ref("commentLike").set(item("comment_like","activity_post","root")));
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("posts/activity_post/comments/root/likes/"+ALICE).set({userId:ALICE}));
  await assertSucceeds(ref("commentLike").set(item("comment_like","activity_post","root")));
  await assertFails(ref("read").set({...item("post_like","activity_post","activity_post"),read:true}));
  const received=b.doc("users/"+BOB+"/notifications/"+digest("like"));
  await assertSucceeds(received.update({read:true}));
  await assertFails(received.update({type:"follow"}));
  await assertFails(ref("like").get());
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("users/"+BOB+"/blockedUsers/"+ALICE).set({blockedUid:ALICE}));
  await assertFails(ref("blocked").set(item("post_like","activity_post","activity_post")));
});
