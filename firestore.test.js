const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE = "alice_uid";
const BOB = "bob_uid";
const CHARLIE = "charlie_uid";

const [host, portStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const port = parseInt(portStr, 10);

const pastTs = () => new Date(Date.now() - 5000);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: { rules, host, port },
  });
});

after(async () => {
  if (testEnv) await testEnv.cleanup();
});

beforeEach(async () => {
  if (testEnv) await testEnv.clearFirestore();
});

test("Unauthenticated users are blocked from all collections", async () => {
  const db = testEnv.unauthenticatedContext().firestore();
  await assertFails(db.collection("users").doc(ALICE).get());
  await assertFails(db.collection("directory").get());
  await assertFails(db.collection("posts").get());
  await assertFails(db.collection("chats").get());
  await assertFails(db.collection("games").get());
});

test("Private user profile is strictly owner-only and rejects shadow fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).set({
      userId: ALICE,
      fullName: "Alice Sharma",
      username: "alicesharma",
      email: "alice@example.com",
      gender: "Girl",
      friendCode: "FY-ALICE1",
      voiceOpenEnabled: true,
      voicePostTapEnabled: true,
      notificationsEnabled: true,
      privateProfile: false,
      aiInitialized: true,
      profileCompleted: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob cannot read Alice's private profile (email/DOB isolation)
  await assertFails(bobDb.collection("users").doc(ALICE).get());
  // Shadow field rejected
  await assertFails(
    aliceDb.collection("users").doc(ALICE).update({
      isAdmin: true,
      updatedAt: pastTs(),
    })
  );
  // Valid partial update succeeds
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).update({
      bio: "Soft Love vibes",
      updatedAt: pastTs(),
    })
  );
});

test("Public directory allows discovery without PII", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();

  await assertSucceeds(
    aliceDb.collection("directory").doc(ALICE).set({
      userId: ALICE,
      fullName: "Alice Sharma",
      username: "alicesharma",
      usernameLower: "alicesharma",
      fullNameLower: "alice sharma",
      gender: "Girl",
      friendCode: "FY-ALICE1",
      online: true,
      privateProfile: false,
      postsCount: 0,
      friendsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(bobDb.collection("directory").get());
  await assertFails(bobDb.collection("directory").doc(ALICE).update({ bio: "Hacked", updatedAt: pastTs() }));
});

test("Friend requests enforce sender/recipient transitions and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const now = pastTs();

  // The sender checks the deterministic request ID before creating it.
  // A missing document contains no private data, so signed-in users may read that absence.
  await assertSucceeds(aliceDb.collection("friendRequests").doc("req_new").get());

  await assertSucceeds(
    aliceDb.collection("friendRequests").doc("req_1").set({
      fromUid: ALICE,
      toUid: BOB,
      fromName: "Alice",
      fromUsername: "alice",
      toName: "Bob",
      toUsername: "bob",
      status: "pending",
      participantUids: [ALICE, BOB],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Charlie cannot read request
  await assertFails(charlieDb.collection("friendRequests").doc("req_1").get());
  // Bob accepts
  await assertSucceeds(
    bobDb.collection("friendRequests").doc("req_1").update({
      status: "accepted",
      updatedAt: pastTs(),
    })
  );
  // Filtered list query matches rule
  await assertSucceeds(
    aliceDb.collection("friendRequests").where("participantUids", "array-contains", ALICE).get()
  );
});

test("Posts enforce owner deletion, visibility, and safe counter updates", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();

  await assertSucceeds(
    aliceDb.collection("posts").doc("post_1").set({
      authorId: ALICE,
      authorName: "Alice",
      authorUsername: "alice",
      caption: "Moonlight evening",
      mediaType: "photo",
      mediaUrls: ["https://example.com/photo.jpg"],
      audience: "friends",
      likesCount: 0,
      commentsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Non-friends cannot read or mutate this post; even friends must write the marker atomically.
  const ref=bobDb.doc("posts/post_1"), ts=serverStamp();
  await assertFails(ref.get());
  await assertFails(ref.update({likesCount:1,updatedAt:ts}));
  await seedInboxFriendship();
  await assertSucceeds(ref.get());
  await assertFails(ref.update({likesCount:1,updatedAt:ts}));
  await assertSucceeds(writeLike(bobDb,"post_1",BOB,1));
  // Bob cannot delete Alice's post
  await assertFails(bobDb.collection("posts").doc("post_1").delete());
  // Owner can delete
  await assertSucceeds(aliceDb.collection("posts").doc("post_1").delete());
});

test("Private AI chats for Sanvi and Jordan are strictly owner-only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("aiChats").doc("sanvi").collection("messages").doc("m1").set({
      role: "user",
      text: "Hi Sanvi!",
      createdAt: now,
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE).collection("aiChats").doc("sanvi").collection("messages").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("aiChats").doc("otherbot").collection("messages").doc("m2").set({
      role: "user",
      text: "Bad bot",
      createdAt: now,
    })
  );
});

async function seedInboxFriendship() {
  const pair=[ALICE,BOB].sort().join("_");
  await testEnv.withSecurityRulesDisabled(async c=>{
    const db=c.firestore();
    await db.doc("friendships/"+pair).set({participantUids:[ALICE,BOB],createdAt:pastTs()});
    await db.doc("friendRequests/req_"+pair).set({participantUids:[ALICE,BOB],fromUid:ALICE,toUid:BOB,status:"accepted",createdAt:pastTs(),updatedAt:pastTs()});
  });
}
test("Two-account chat supports text, image, GIF, read receipts, and isolates third parties", async () => {
  await seedInboxFriendship();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const now = pastTs();
  const chatId = `${ALICE}_${BOB}`;

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).set({
      participantUids: [ALICE, BOB],
      theme: "Soft Love",
      status: "active",
      lastMessage: "Hey!",
      lastSenderId: ALICE,
      unreadBy: [BOB],
      mutedBy: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertFails(charlieDb.collection("chats").doc(chatId).get());
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).update({
      theme: "Purple",
      unreadBy: [],
      updatedAt: pastTs(),
    })
  );

  // Text message + delivered/read receipt update by Bob
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_text").set({
      senderId: ALICE,
      receiverId: BOB,
      participantUids: [ALICE, BOB],
      type: "text",
      text: "Namaste!",
      deliveredBy: [ALICE],
      readBy: [ALICE],
      createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_text").update({
      deliveredBy: [ALICE, BOB],
      readBy: [ALICE, BOB],
    })
  );

  // Photo sharing message
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("msg_photo").set({
      senderId: ALICE,
      receiverId: BOB,
      participantUids: [ALICE, BOB],
      type: "photo",
      text: "",
      mediaUrl: "https://example.com/photo.jpg",
      deliveredBy: [ALICE],
      readBy: [ALICE],
      createdAt: now,
    })
  );

  // GIF sharing message
  await assertSucceeds(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("msg_gif").set({
      senderId: BOB,
      receiverId: ALICE,
      participantUids: [ALICE, BOB],
      type: "gif",
      text: "",
      mediaUrl: "https://media.giphy.com/media/test/giphy.gif",
      deliveredBy: [BOB],
      readBy: [BOB],
      createdAt: now,
    })
  );

  await assertFails(charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_text").get());
  await assertFails(charlieDb.collection("chats").doc(chatId).collection("messages").doc("msg_gif").get());
});

test("Two-player partner games support all four modes and isolate third parties", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const now = pastTs();
  const chatId = `${ALICE}_${BOB}`;

  const gameTypes = [
    ["game_ttt", "tic_tac_toe", "---------"],
    ["game_ludo", "ludo", "0,0,0,0"],
    ["game_rps", "rock_paper_scissors", "none:none"],
    ["game_c4", "connect_four", ".".repeat(42)],
  ];

  for (const [gameId, gameType, boardState] of gameTypes) {
    await assertSucceeds(
      aliceDb.collection("games").doc(gameId).set({
        chatId,
        gameType,
        playerUids: [ALICE, BOB],
        playerNames: { [ALICE]: "Alice", [BOB]: "Bob" },
        status: "invited",
        currentTurnUid: ALICE,
        boardState,
        scores: { [ALICE]: 0, [BOB]: 0 },
        round: 1,
        movesCount: 0,
        createdAt: now,
        updatedAt: now,
      })
    );
    await assertFails(charlieDb.collection("games").doc(gameId).get());
    await assertSucceeds(
      bobDb.collection("games").doc(gameId).update({
        status: "active",
        movesCount: 1,
        updatedAt: pastTs(),
      })
    );
  }
});

test("User presence and ephemeral typing indicators are owner-write only", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();

  await assertSucceeds(
    aliceDb.collection("userPresence").doc(ALICE).set({
      userId: ALICE,
      online: true,
      showOnline: true,
      showLastSeen: false,
      typingInChatId: `${ALICE}_${BOB}`,
      typingUntilMillis: Date.now() + 5000,
      lastSeenAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("userPresence").doc(ALICE).get());
  await assertFails(
    bobDb.collection("userPresence").doc(ALICE).update({
      online: false,
      updatedAt: pastTs(),
    })
  );
});

test("Peer-to-peer call signaling is limited to the two chat participants", async () => {
  await seedInboxFriendship();
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE).firestore();
  const now = pastTs();
  const chatId = `${ALICE}_${BOB}`;
  const callId = "call_peer_01";

  await aliceDb.collection("chats").doc(chatId).set({
    participantUids: [ALICE, BOB], theme: "Soft Love", status: "active",
    createdAt: now, updatedAt: now,
  });

  const call = {
    chatId, callerId: ALICE, receiverId: BOB,
    participantUids: [ALICE, BOB], callType: "audio",
    status: "ringing", createdAt: now, updatedAt: now,
  };
  await assertFails(aliceDb.collection("calls").doc("call_video_rejected").set({
    ...call, callType: "video",
  }));
  await assertSucceeds(aliceDb.collection("calls").doc(callId).set(call));
  await assertSucceeds(bobDb.collection("calls").doc(callId).get());
  await assertSucceeds(
    bobDb.collection("calls")
      .where("participantUids", "array-contains", BOB)
      .get()
  );
  await assertFails(charlieDb.collection("calls").doc(callId).get());

  await assertSucceeds(
    aliceDb.collection("calls").doc(callId).collection("signals").doc("offer_1").set({
      senderId: ALICE, participantUids: [ALICE, BOB],
      type: "offer", payload: "v=0...", createdAt: now,
    })
  );
  await assertSucceeds(
    bobDb.collection("calls").doc(callId).collection("signals")
      .where("participantUids", "array-contains", BOB).get()
  );
  await assertFails(
    charlieDb.collection("calls").doc(callId).collection("signals")
      .where("participantUids", "array-contains", CHARLIE).get()
  );
  await assertFails(
    charlieDb.collection("calls").doc(callId).collection("signals").doc("fake").set({
      senderId: CHARLIE, participantUids: [ALICE, BOB],
      type: "candidate", payload: "candidate", createdAt: now,
    })
  );
  await assertSucceeds(bobDb.collection("calls").doc(callId).update({
    status: "accepted", updatedAt: pastTs(),
  }));

  // Only the caller may cancel/end; the receiver cannot impersonate the caller.
  await assertFails(bobDb.collection("calls").doc(callId).update({
    status: "cancelled", updatedAt: pastTs(),
  }));
  // The caller cannot accept/reject on behalf of the receiver.
  await assertFails(aliceDb.collection("calls").doc(callId).update({
    status: "rejected", updatedAt: pastTs(),
  }));
  // Call participants and media type are immutable after creation.
  await assertFails(bobDb.collection("calls").doc(callId).update({
    receiverId: CHARLIE, updatedAt: pastTs(),
  }));
  await assertFails(bobDb.collection("calls").doc(callId).update({
    callType: "video", updatedAt: pastTs(),
  }));
  // Signaling records are append-only and cannot be changed or removed.
  await assertFails(
    aliceDb.collection("calls").doc(callId).collection("signals").doc("offer_1")
      .update({ payload: "tampered" })
  );
  await assertFails(
    aliceDb.collection("calls").doc(callId).collection("signals").doc("offer_1").delete()
  );

  await assertSucceeds(aliceDb.collection("calls").doc(callId).update({
    status: "ended", updatedAt: pastTs(),
  }));
  await assertFails(charlieDb.collection("calls").doc(callId).update({
    status: "ended", updatedAt: pastTs(),
  }));
});

test("Blocked users cannot send messages", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();
  const chatId = `${ALICE}_${BOB}`;

  // Bob blocks Alice
  await assertSucceeds(
    bobDb.collection("users").doc(BOB).collection("blockedUsers").doc(ALICE).set({
      blockedUid: ALICE,
      blockedName: "Alice",
      createdAt: now,
    })
  );

  // Alice blocked from messaging Bob
  await assertFails(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("blocked_msg").set({
      senderId: ALICE,
      receiverId: BOB,
      participantUids: [ALICE, BOB],
      type: "text",
      text: "Hello?",
      createdAt: now,
    })
  );
});

test("Voice greeting history is strictly owner-only and validates slotType", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE).collection("greetingHistory").doc("2026_12_22_morning").set({
      slotKey: "2026_12_22_morning",
      slotType: "morning",
      dateKey: "2026-12-22",
      phrase: "Good morning jaan!",
      playedAt: now,
    })
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE).collection("greetingHistory").doc("2026_12_22_morning").get()
  );
  await assertFails(
    aliceDb.collection("users").doc(ALICE).collection("greetingHistory").doc("bad_slot").set({
      slotKey: "bad_slot",
      slotType: "afternoon",
      dateKey: "2026-12-22",
      phrase: "Invalid",
      playedAt: now,
    })
  );
});

test("Shayari posts and bot comments/replies enforce allowed fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();

  await assertSucceeds(
    aliceDb.collection("posts").doc("daily_sanvi_2026_12_22").set({
      authorId: ALICE,
      authorName: "Sanvi",
      authorUsername: "sanvi.ai",
      caption: "तेरी मुस्कान ही मेरी सुबह है।",
      mediaType: "photo",
      mediaUrls: ["https://example.com/photo.jpg"],
      audience: "public",
      postType: "shayari",
      category: "Romantic",
      botPost: true,
      botId: "sanvi",
      dailyKey: "daily_sanvi_2026_12_22",
      likesCount: 0,
      commentsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    writeComment(bobDb,"daily_sanvi_2026_12_22","bot_jordan",1,{
      authorId: BOB,
      authorName: "Jordan",
      text: "Wah! Bahut khoobsurat!",
      botComment: true,
      botId: "jordan",
      parentCommentId: "",
      createdAt: now,
    })
  );

  await assertSucceeds(
    writeComment(aliceDb,"daily_sanvi_2026_12_22","reply_1",2,{
      authorId: ALICE,
      authorName: "Alice",
      text: "Thank you Jordan!",
      botComment: false,
      botId: "",
      parentCommentId: "bot_jordan",
      createdAt: now,
    })
  );
});

test("Chat messages allow reply metadata and sender-only edit/delete", async () => {
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("chats/"+[ALICE,BOB].sort().join("_")).set({participantUids:[ALICE,BOB],theme:"Soft Love",status:"active",createdAt:pastTs(),updatedAt:pastTs()}));
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();
  const chatId = `${ALICE}_${BOB}`;

  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("reply_msg").set({
      senderId: ALICE,
      receiverId: BOB,
      participantUids: [ALICE, BOB],
      type: "text",
      text: "Original text",
      replyToMessageId: "parent_1",
      replyToText: "Hi Alice!",
      deliveredBy: [ALICE],
      readBy: [ALICE],
      createdAt: now,
    })
  );

  // Sender can edit
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("reply_msg").update({
      text: "Edited text",
      edited: true,
    })
  );

  // Recipient cannot edit sender's text
  await assertFails(
    bobDb.collection("chats").doc(chatId).collection("messages").doc("reply_msg").update({
      text: "Spoofed edit",
      edited: true,
    })
  );

  // Sender can soft-delete
  await assertSucceeds(
    aliceDb.collection("chats").doc(chatId).collection("messages").doc("reply_msg").update({
      text: "This message was deleted",
      deleted: true,
    })
  );
});

test("User Shayari posts support publishing, likes, comments, and private bookmarks", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE).firestore();
  const bobDb = testEnv.authenticatedContext(BOB).firestore();
  const now = pastTs();

  await assertSucceeds(
    aliceDb.collection("posts").doc("user_shayari_1").set({
      authorId: ALICE,
      authorName: "Alice",
      authorUsername: "alice",
      caption: "Tere bina adhoora hai har pal mera.",
      mediaType: "photo",
      mediaUrls: ["https://example.com/photo.jpg"],
      audience: "public",
      postType: "shayari",
      category: "Love",
      botPost: false,
      likesCount: 0,
      commentsCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );

  // Bob likes and comments atomically, with exactly one counter change.
  await assertSucceeds(writeLike(bobDb,"user_shayari_1",BOB,1));
  await assertSucceeds(writeComment(bobDb,"user_shayari_1","c_bob",1,{
      authorId:BOB,authorName:"Bob",text:"Bahut khoob!",createdAt:now
  }));

  // Bob bookmarks privately; Alice cannot read Bob's savedPosts
  await assertSucceeds(
    bobDb.collection("users").doc(BOB).collection("savedPosts").doc("user_shayari_1").set({
      postId: "user_shayari_1",
      createdAt: now,
    })
  );
  await assertFails(
    aliceDb.collection("users").doc(BOB).collection("savedPosts").doc("user_shayari_1").get()
  );
});



test("Shared post messages are readable by chat members only and reject missing/private posts", async () => {
  await seedInboxFriendship();
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const outsider = testEnv.authenticatedContext(CHARLIE).firestore();
  const chatId = ALICE + "_" + BOB;
  const now = pastTs();
  const chat = alice.collection("chats").doc(chatId);
  await assertSucceeds(chat.get());
  await assertSucceeds(chat.set({participantUids:[ALICE,BOB], theme:"Soft Love",status:"active",createdAt:now,updatedAt:now}));
  await assertSucceeds(alice.collection("posts").doc("shared_1").set({
    authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Hello",mediaType:"photo",mediaUrls:["https://example.com/photo.jpg"],audience:"public",likesCount:0,commentsCount:0,createdAt:now,updatedAt:now
  }));
  const payload = {messageId:"shared_msg",senderId:ALICE,receiverId:BOB,participantUids:[ALICE,BOB],type:"shared_post",text:"",
    sharedPost:{postId:"shared_1",authorId:ALICE,authorHandle:"@alice",authorAvatarUrl:"",thumbnailUrl:"",captionPreview:"Hello",mediaType:"image"},
    readBy:[ALICE],deliveredBy:[ALICE],createdAt:now};
  const batch = alice.batch();
  batch.set(chat.collection("messages").doc("shared_msg"),payload);
  batch.update(chat,{lastMessage:"Shared a post",lastSenderId:ALICE,updatedAt:now});
  await assertSucceeds(batch.commit());
  await assertSucceeds(bob.collection("chats").doc(chatId).collection("messages").doc("shared_msg").get());
  await assertFails(outsider.collection("chats").doc(chatId).collection("messages").doc("shared_msg").get());
  await assertFails(outsider.collection("chats").doc(chatId).collection("messages").doc("bad").set({...payload,messageId:"bad",senderId:CHARLIE,participantUids:[CHARLIE,BOB]}));
  await assertFails(chat.collection("messages").doc("missing").set({...payload,messageId:"missing",sharedPost:{...payload.sharedPost,postId:"no_such_post"}}));
  await assertSucceeds(alice.collection("posts").doc("shared_1").update({audience:"private",updatedAt:now}));
  await assertFails(chat.collection("messages").doc("private").set({...payload,messageId:"private"}));
  await assertSucceeds(alice.collection("posts").doc("shared_1").update({audience:"friends",updatedAt:now}));
  await assertFails(chat.collection("messages").doc("friends_leak").set({...payload,messageId:"friends_leak"}));
  await assertSucceeds(chat.collection("messages").doc("friends_ref").set({...payload,messageId:"friends_ref",sharedPost:{...payload.sharedPost,authorHandle:"",captionPreview:""}}));
});

test("Daily bot creation can check a missing deterministic post and cannot overwrite another author's post", async () => {
  const a = testEnv.authenticatedContext(ALICE).firestore();
  const b = testEnv.authenticatedContext(BOB).firestore();
  const id = "daily_sanvi_2026_12_25";
  const ref = a.collection("posts").doc(id);
  const now = pastTs();
  await assertSucceeds(ref.get());
  await assertFails(a.collection("posts").doc("random_missing_post").get());
  const post = {authorId:ALICE,authorName:"Sanvi",authorUsername:"sanvi.ai",caption:"A daily poem",mediaType:"photo",mediaUrls:["https://example.com/photo.jpg"],audience:"public",postType:"shayari",botPost:true,botId:"sanvi",dailyKey:id,likesCount:0,commentsCount:0,createdAt:now,updatedAt:now};
  await assertSucceeds(a.runTransaction(async t => { if (!(await t.get(ref)).exists) t.set(ref,post); }));
  const bobRef=b.collection("posts").doc(id);
  await assertSucceeds(bobRef.get());
  await assertFails(bobRef.set({...post,authorId:BOB}));
});

test("Story listener sees newly shared story metadata; unfriend marks accepted request without deleting chat or story", async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore();
  const b=testEnv.authenticatedContext(BOB).firestore();
  const now=pastTs();
  const request=a.collection("friendRequests").doc("req_"+[ALICE,BOB].sort().join("_"));
  await assertSucceeds(request.set({fromUid:ALICE,toUid:BOB,status:"pending",participantUids:[ALICE,BOB],createdAt:now,updatedAt:now}));
  const batch=b.batch();
  batch.update(b.collection("friendRequests").doc("req_"+[ALICE,BOB].sort().join("_")),{status:"accepted",updatedAt:now});
  batch.set(b.collection("friendships").doc(ALICE+"_"+BOB),{participantUids:[ALICE,BOB],createdAt:now});
  await assertSucceeds(batch.commit());
  const query=b.collection("stories").where("audience","in",["public","friends"]);
  let unsubscribe=()=>{};
  const event=new Promise((resolve,reject)=>{
    const timer=setTimeout(()=>reject(new Error("Story listener did not receive new story")),10000);
    unsubscribe=query.onSnapshot(snapshot=>{if(snapshot.docs.some(d=>d.id==="new_story")){clearTimeout(timer);resolve();}},error=>{clearTimeout(timer);reject(error);});
  });
  try {
    await assertSucceeds(a.collection("stories").doc("new_story").set({authorId:ALICE,authorName:"Alice",authorUsername:"alice",mediaUrl:"",caption:"Hello",audience:"friends",expiresAtMillis:Date.now()+86400000,createdAt:now}));
    await event;
  } finally { unsubscribe(); }
  const remove=b.batch();
  remove.delete(b.collection("friendships").doc(ALICE+"_"+BOB));
  remove.update(b.collection("friendRequests").doc("req_"+[ALICE,BOB].sort().join("_")),{status:"unfriended",updatedAt:now});
  await assertSucceeds(remove.commit());
  const snapshot=await assertSucceeds(request.get());
  if(snapshot.data().status!=="unfriended")throw new Error("Unfriend marker was not recorded");
  await assertSucceeds(a.collection("stories").doc("new_story").get());
});

test("Media-only posts reject text, empty or corrupt lists while preserving legacy records", async () => {
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const now = pastTs();
  const posts = alice.collection("posts");
  const base = {authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Optional caption",audience:"public",likesCount:0,commentsCount:0,createdAt:now,updatedAt:now};
  await assertFails(posts.doc("media_text").set({...base,mediaType:"text"}));
  await assertFails(posts.doc("media_missing").set({...base,mediaType:"photo"}));
  await assertFails(posts.doc("media_empty").set({...base,mediaType:"photo",mediaUrls:[]}));
  await assertFails(posts.doc("media_blank").set({...base,mediaType:"photo",mediaUrls:[""]}));
  await assertFails(posts.doc("media_bad_second").set({...base,mediaType:"photo",mediaUrls:["https://example.com/first.jpg",123]}));
  await assertFails(posts.doc("media_bad_third").set({...base,mediaType:"photo",mediaUrls:["https://example.com/first.jpg","https://example.com/second.jpg",""]}));
  await assertFails(posts.doc("media_too_many").set({...base,mediaType:"photo",mediaUrls:["https://example.com/1.jpg","https://example.com/2.jpg","https://example.com/3.jpg","https://example.com/4.jpg"]}));
  await assertSucceeds(posts.doc("media_photo").set({...base,mediaType:"photo",mediaUrls:["data:image/jpeg;base64,YWJj"]}));
  await assertSucceeds(posts.doc("media_album").set({...base,mediaType:"photo",mediaUrls:["https://example.com/first.jpg","https://example.com/second.jpg"]}));
  await assertSucceeds(posts.doc("media_video").set({...base,mediaType:"video",mediaUrls:["https://example.com/clip.mp4"]}));
  await assertFails(posts.doc("media_fake_video").set({...base,mediaType:"video",mediaUrls:["data:image/jpeg;base64,YWJj"]}));
  await assertFails(posts.doc("media_video_many").set({...base,mediaType:"video",mediaUrls:["https://example.com/1.mp4","https://example.com/2.mp4"]}));
  await testEnv.withSecurityRulesDisabled(async context => {
    await context.firestore().collection("posts").doc("media_legacy").set({...base,mediaType:"text"});
  });
  await assertSucceeds(posts.doc("media_legacy").get());
  await assertSucceeds(posts.doc("media_legacy").update({caption:"Legacy edit",updatedAt:now}));
});

/* Stories V2: all tests run against the emulator, not the production project. */
const v2Story = (authorId=ALICE,audience="followers",extra={}) => {
  const createdAt = new Date(Date.now()-10000);
  return { authorId,authorName:"Story author",authorUsername:"storyauthor",authorAvatar:"",
    mediaType:"image",fitMode:"contain",width:720,height:1280,durationSec:5,audience,state:"active",
    allowShare:true,allowReshare:false,mentionedUserIds:[],repostStoryId:"",viewCount:0,shareCount:0,
    createdAt,expiresAt:new Date(createdAt.getTime()+86400000),...extra };
};
async function seedV2(audience="followers",extra={}) {
  const data=v2Story(ALICE,audience,extra);
  await testEnv.withSecurityRulesDisabled(async c=>{
    const db=c.firestore();
    await db.collection("storiesV2").doc("story_1").set(data);
    const pair=[ALICE,BOB].sort().join("_");
    await db.collection("friendships").doc(pair).set({participantUids:[ALICE,BOB],createdAt:pastTs()});
    await db.collection("friendRequests").doc("req_"+pair).set({participantUids:[ALICE,BOB],fromUid:ALICE,toUid:BOB,status:"accepted",createdAt:pastTs(),updatedAt:pastTs()});
  });
  return data;
}
test("V2 friends-only and close-friends list/get enforce existing mutual friendship",async()=>{
  await seedV2();
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const charlie=testEnv.authenticatedContext(CHARLIE).firestore();
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(bob.doc("storiesV2/story_1").get());
  await assertSucceeds(bob.collection("storiesV2").where("state","==","active").where("authorId","==",ALICE).where("audience","==","followers").orderBy("expiresAt","desc").limit(20).get());
  await assertFails(charlie.doc("storiesV2/story_1").get());
  await assertFails(charlie.collection("storiesV2").where("state","==","active").where("authorId","==",ALICE).where("audience","==","followers").get());
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("storiesV2/story_1").update({audience:"close_friends"}));
  await assertFails(bob.doc("storiesV2/story_1").get());
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const compat=firebase.default||firebase;
  await assertSucceeds(alice.doc("users/"+ALICE+"/closeFriends/"+BOB).set({createdAt:compat.firestore.FieldValue.serverTimestamp()}));
  await assertSucceeds(bob.doc("storiesV2/story_1").get());
  await assertFails(charlie.doc("storiesV2/story_1").get());
});
test("V2 discovery and expired/deleted story direct reads",async()=>{
  await seedV2("public");
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const anon=testEnv.unauthenticatedContext().firestore();
  await assertSucceeds(bob.collection("storiesV2").where("state","==","active").where("audience","==","public").orderBy("expiresAt","desc").limit(60).get());
  await assertFails(anon.doc("storiesV2/story_1").get());
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("storiesV2/story_1").update({expiresAt:pastTs()}));
  await assertFails(bob.doc("storiesV2/story_1").get());
});
test("V2 view count requires a single atomic viewer marker and blocks forged increments",async()=>{
  await seedV2();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const ref=bob.doc("storiesV2/story_1");const view=ref.collection("views").doc(BOB);
  await assertFails(ref.update({viewCount:1}));
  await assertFails(view.set({viewerId:BOB,viewerName:"Bob",viewerAvatar:"",viewedAt:ts,reaction:""}));
  const batch=bob.batch();batch.set(view,{viewerId:BOB,viewerName:"Bob",viewerAvatar:"",viewedAt:ts,reaction:""});batch.update(ref,{viewCount:1});
  await assertSucceeds(batch.commit());
  await assertFails(ref.update({viewCount:2}));
  await assertFails(view.delete());
  await assertSucceeds(view.update({reaction:"❤️"}));
  await assertSucceeds(view.update({liked:true}));
  await assertSucceeds(view.update({liked:true}));
  await assertSucceeds(view.update({liked:false}));
  await assertFails(view.update({liked:"true"}));
  await assertFails(view.update({viewerName:"Forged"}));
  await assertFails(bob.collection("storiesV2/story_1/views").get());
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  await assertSucceeds(alice.collection("storiesV2/story_1/views").get());
});
test("V2 heart state remains private and cannot change expired stories or inflate view counts",async()=>{
  await seedV2("public");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  const charlie=testEnv.authenticatedContext(CHARLIE).firestore();
  const ref=bob.doc("storiesV2/story_1"),view=ref.collection("views").doc(BOB);
  const batch=bob.batch();batch.set(view,{viewerId:BOB,viewerName:"Bob",viewerAvatar:"",viewedAt:ts,reaction:""});batch.update(ref,{viewCount:1});
  await assertSucceeds(batch.commit());
  await assertSucceeds(view.update({liked:true}));
  await assertSucceeds(view.update({liked:true}));
  await assertSucceeds(view.update({liked:false}));
  require("node:assert/strict").equal((await ref.get()).data().viewCount,1);
  await assertSucceeds(alice.doc("storiesV2/story_1/views/"+BOB).get());
  await assertFails(charlie.doc("storiesV2/story_1/views/"+BOB).get());
  await assertFails(charlie.doc("storiesV2/story_1/views/"+BOB).update({liked:true}));
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("storiesV2/story_1").update({expiresAt:pastTs()}));
  await assertFails(view.update({liked:true}));
  await assertFails(ref.update({viewCount:2}));
});
test("V2 exact draft expiry and media dimensions",async()=>{
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  const draft=v2Story();delete draft.expiresAt;draft.state="draft";draft.createdAt=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const ref=alice.doc("storiesV2/draft1");
  await assertFails(alice.doc("storiesV2/bad").set({...draft,width:721}));
  await assertFails(alice.doc("storiesV2/badReply").set({...draft,allowReplies:"false"}));
  await assertSucceeds(alice.doc("storiesV2/privateReply").set({...draft,allowReplies:false}));
  await assertSucceeds(ref.set(draft));
  const snap=await ref.get();const created=snap.data().createdAt;
  await assertFails(ref.update({state:"active",expiresAt:new Date(created.toMillis()+172800000)}));
  const expiry=new (firebase.default||firebase).firestore.Timestamp(created.seconds+86400,created.nanoseconds);
  await assertSucceeds(ref.update({state:"active",expiresAt:expiry}));
});
test("V2 private DM share authorization is checked for recipient and sender",async()=>{
  const data=await seedV2("followers");
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const chatAB=[ALICE,BOB].sort().join("_"),chatAC=[ALICE,CHARLIE].sort().join("_");
  await testEnv.withSecurityRulesDisabled(async c=>{
    const db=c.firestore();for(const [id,peer] of [[chatAB,BOB],[chatAC,CHARLIE]]) await db.doc("chats/"+id).set({participantUids:[ALICE,peer],theme:"Soft Love",status:"active",createdAt:pastTs(),updatedAt:pastTs()});
  });
  const make=(id,peer)=>({messageId:id,senderId:ALICE,receiverId:peer,participantUids:[ALICE,peer],type:"story_share",text:"",createdAt:pastTs(),
    storyShare:{storyId:"story_1",storyAuthorId:ALICE,storyAuthorName:"",storyExpiresAt:data.expiresAt,audience:"followers"}});
  await assertSucceeds(alice.doc("chats/"+chatAB+"/messages/msg1").set(make("msg1",BOB)));
  await assertFails(alice.doc("chats/"+chatAC+"/messages/msg2").set(make("msg2",CHARLIE)));
  await assertSucceeds(bob.doc("chats/"+chatAB+"/messages/msg1").get());
  await assertFails(alice.doc("chats/"+chatAB+"/messages/msg3").set({...make("msg3",BOB),storyShare:{...make("msg3",BOB).storyShare,storyAuthorName:"leaked metadata"}}));
});

test("V2 story delivery atomically creates an authorized thread and reconciles a stable message ID",async()=>{
  const data=await seedV2("followers");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const field=(firebase.default||firebase).firestore.FieldValue;
  const ts=()=>field.serverTimestamp();
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  const equal=require("node:assert/strict").equal;
  async function send(db,peer,id,friend){
    const chat=db.doc("chats/"+[ALICE,peer].sort().join("_"));
    const msg=chat.collection("messages").doc(id);
    return db.runTransaction(async tx=>{
      const thread=await tx.get(chat);
      if(thread.exists){
        const previous=await tx.get(msg);
        if(previous.exists){
          equal(previous.data().senderId,ALICE);
          equal(previous.data().receiverId,peer);
          equal(previous.data().storyShare.storyId,"story_1");
          return false;
        }
        tx.update(chat,{lastMessage:"Shared a story",lastMessageType:"story_share",lastMessageTypeAt:ts(),lastSenderId:ALICE,
          unreadBy:field.arrayUnion(peer),["unreadCounts."+peer]:field.increment(1),updatedAt:ts()});
      }else{
        tx.set(chat,{participantUids:[ALICE,peer],theme:"Soft Love",status:friend?"active":"request",requestedBy:ALICE,
          lastMessage:"Shared a story",lastMessageType:"story_share",lastMessageTypeAt:ts(),lastSenderId:ALICE,
          unreadBy:[peer],unreadCounts:{[ALICE]:0,[peer]:1},mutedBy:[],createdAt:ts(),updatedAt:ts()});
      }
      tx.set(msg,{messageId:id,senderId:ALICE,receiverId:peer,participantUids:[ALICE,peer],type:"story_share",text:"hello",
        storyShare:{storyId:"story_1",storyAuthorId:ALICE,storyAuthorName:"",storyExpiresAt:data.expiresAt,audience:"followers"},
        deliveredBy:[ALICE],readBy:[ALICE],createdAt:ts()});
      return true;
    });
  }
  equal(await assertSucceeds(send(alice,BOB,"stable_story_1",true)),true);
  equal(await assertSucceeds(send(alice,BOB,"stable_story_1",true)),false);
  const ref=alice.doc("chats/"+[ALICE,BOB].sort().join("_"));
  equal((await ref.get()).data().unreadCounts[BOB],1);
  equal((await ref.collection("messages").get()).size,1);
  equal(await assertSucceeds(send(alice,BOB,"stable_story_2",true)),true);
  equal((await ref.get()).data().unreadCounts[BOB],2);
  equal((await ref.collection("messages").get()).size,2);
  // An unauthorized recipient must not acquire an empty chat as a side effect.
  await assertFails(send(alice,CHARLIE,"rejected_story",false));
  equal((await alice.doc("chats/"+[ALICE,CHARLIE].sort().join("_")).get()).exists,false);
  // Already-delivered IDs remain reconcilable after expiry; a new send is denied.
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("storiesV2/story_1").update({expiresAt:pastTs()}));
  equal(await assertSucceeds(send(alice,BOB,"stable_story_1",true)),false);
  await assertFails(send(alice,BOB,"expired_story",true));
  equal((await ref.get()).data().unreadCounts[BOB],2);
});
 
test("V2 cannot self-grant access by fabricating a friendship",async()=>{
  await seedV2("followers");
  const charlie=testEnv.authenticatedContext(CHARLIE).firestore();
  const pair=[ALICE,CHARLIE].sort().join("_");
  await assertFails(charlie.doc("friendships/"+pair).set({participantUids:[ALICE,CHARLIE],createdAt:pastTs()}));
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("friendships/"+pair).set({participantUids:[ALICE,CHARLIE],createdAt:pastTs()}));
  await assertFails(charlie.doc("storiesV2/story_1").get());
});

test("V2 highlight is explicit author-only retention with original audience",async()=>{
  const data=await seedV2("followers");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const charlie=testEnv.authenticatedContext(CHARLIE).firestore();
  const draft={authorId:ALICE,authorName:data.authorName,audience:"followers",mediaType:"image",state:"draft",createdAt:ts};
  const ref=alice.doc("storyHighlightsV2/story_1");
  await assertFails(bob.doc("storyHighlightsV2/story_1").set(draft));
  await assertFails(ref.set({...draft,audience:"public"}));
  await assertSucceeds(ref.set(draft));
  await assertFails(bob.doc("storyHighlightsV2/story_1").get());
  await assertSucceeds(ref.update({state:"active"}));
  await assertSucceeds(bob.doc("storyHighlightsV2/story_1").get());
  await assertFails(charlie.doc("storyHighlightsV2/story_1").get());
  await assertSucceeds(alice.doc("storiesV2/story_1").delete());
  await assertSucceeds(bob.doc("storyHighlightsV2/story_1").get());
  await assertSucceeds(ref.delete());
});


test("Inbox preferences are private to chat participants, and notes expire with exact lifetime",async()=>{
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const charlie=testEnv.authenticatedContext(CHARLIE).firestore();
  const pair=[ALICE,BOB].sort().join("_");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const fb=firebase.default||firebase;
  const ts=fb.firestore.FieldValue.serverTimestamp();
  await testEnv.withSecurityRulesDisabled(async c=>{
    const db=c.firestore();
    await db.doc("chats/"+pair).set({participantUids:[ALICE,BOB],theme:"Soft Love",status:"request",requestedBy:ALICE,createdAt:pastTs(),updatedAt:pastTs()});
    await db.doc("friendships/"+pair).set({participantUids:[ALICE,BOB],createdAt:pastTs()});
    await db.doc("friendRequests/req_"+pair).set({participantUids:[ALICE,BOB],fromUid:ALICE,toUid:BOB,status:"accepted",createdAt:pastTs(),updatedAt:pastTs()});
  });
  const path="users/"+ALICE+"/inboxPreferences/"+pair;
  await assertSucceeds(alice.doc(path).set({pinned:true,markedUnread:true}));
  await assertFails(bob.doc(path).get());
  await assertFails(charlie.doc("users/"+CHARLIE+"/inboxPreferences/"+pair).set({pinned:true}));
  await assertFails(alice.doc("chats/"+pair).update({status:"active",updatedAt:ts}));
  await assertSucceeds(bob.doc("chats/"+pair).update({status:"active",updatedAt:ts}));
  const note=alice.doc("inboxNotes/"+ALICE);
  await assertSucceeds(note.set({text:"Hello",track:"",artist:"",state:"draft",createdAt:ts}));
  await assertFails(bob.doc("inboxNotes/"+ALICE).get());
  const created=(await note.get()).data().createdAt;
  await assertFails(note.update({state:"active",expiresAt:new Date(created.toMillis()+172800000)}));
  await assertSucceeds(note.update({state:"active",expiresAt:new fb.firestore.Timestamp(created.seconds+86400,created.nanoseconds)}));
  await assertSucceeds(bob.doc("inboxNotes/"+ALICE).get());
  await assertFails(charlie.doc("inboxNotes/"+ALICE).get());
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("inboxNotes/"+ALICE).update({expiresAt:pastTs()}));
  await assertFails(bob.doc("inboxNotes/"+ALICE).get());
});

test("Non-friends cannot create active chats or spoof read receipts; only receiver accepts requests",async()=>{
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const id=[ALICE,BOB].sort().join("_");
  const chat=alice.doc("chats/"+id);
  const payload={participantUids:[ALICE,BOB],theme:"Soft Love",status:"active",requestedBy:ALICE,createdAt:pastTs(),updatedAt:pastTs()};
  await assertFails(chat.set(payload));
  await assertSucceeds(chat.set({...payload,status:"request"}));
  await assertFails(chat.update({status:"active",updatedAt:pastTs()}));
  await assertFails(bob.doc("chats/"+id+"/messages/reply").set({senderId:BOB,receiverId:ALICE,participantUids:[BOB,ALICE],type:"text",text:"not accepted",createdAt:pastTs()}));
  await assertSucceeds(bob.doc("chats/"+id).update({status:"active",updatedAt:pastTs()}));
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  await assertFails(chat.update({["readAt."+BOB]:ts}));
  await assertSucceeds(bob.doc("chats/"+id).update({["readAt."+BOB]:ts}));
});


test("Follow edges are atomic and private accounts require approval", async () => {
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const fb=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(fb.default||fb).firestore.FieldValue.serverTimestamp();
  await testEnv.withSecurityRulesDisabled(async c=>{
    await c.firestore().doc("directory/"+ALICE).set({userId:ALICE,privateProfile:false});
    await c.firestore().doc("directory/"+BOB).set({userId:BOB,privateProfile:false});
  });
  const a="users/"+ALICE+"/following/"+BOB, b="users/"+BOB+"/followers/"+ALICE;
  await assertFails(alice.doc(a).set({createdAt:ts}));
  let batch=alice.batch(); batch.set(alice.doc(a),{createdAt:ts}); batch.set(alice.doc(b),{createdAt:ts});
  await assertSucceeds(batch.commit());
  await assertFails(alice.doc(a).delete());
  batch=alice.batch();batch.delete(alice.doc(a));batch.delete(alice.doc(b));await assertSucceeds(batch.commit());
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("directory/"+BOB).update({privateProfile:true}));
  batch=alice.batch(); batch.set(alice.doc(a),{createdAt:ts}); batch.set(alice.doc(b),{createdAt:ts});
  await assertFails(batch.commit());
  const req="users/"+BOB+"/followRequests/"+ALICE;
  await assertSucceeds(alice.doc(req).set({createdAt:ts}));
  batch=bob.batch();batch.set(bob.doc(a),{createdAt:ts});batch.set(bob.doc(b),{createdAt:ts});batch.delete(bob.doc(req));
  await assertSucceeds(batch.commit());
});


test("Post shares and comment likes require matched per-user markers", async () => {
  const a=testEnv.authenticatedContext(ALICE).firestore();
  const b=testEnv.authenticatedContext(BOB).firestore();
  const fb=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(fb.default||fb).firestore.FieldValue.serverTimestamp();
  await testEnv.withSecurityRulesDisabled(async c => {
    const db=c.firestore();
    await db.doc("posts/p1").set({authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Photo",mediaType:"photo",mediaUrls:["https://example.com/photo.jpg"],audience:"public",likesCount:0,commentsCount:1,createdAt:pastTs(),updatedAt:pastTs()});
    await db.doc("posts/p1/comments/c1").set({authorId:ALICE,authorName:"Alice",text:"Hi",createdAt:pastTs()});
  });
  await assertFails(b.doc("posts/p1").update({shareCount:1,updatedAt:ts}));
  let batch=b.batch();batch.set(b.doc("posts/p1/shares/"+BOB),{userId:BOB,createdAt:ts});batch.update(b.doc("posts/p1"),{shareCount:1,updatedAt:ts});await assertSucceeds(batch.commit());
  await assertFails(b.doc("posts/p1").update({shareCount:2,updatedAt:ts}));
  const c=b.doc("posts/p1/comments/c1"), marker=b.doc("posts/p1/comments/c1/likes/"+BOB);
  await assertFails(c.update({likesCount:1}));
  batch=b.batch();batch.set(marker,{userId:BOB,createdAt:ts});batch.update(c,{likesCount:1});await assertSucceeds(batch.commit());
  await assertFails(c.update({likesCount:2}));
  batch=b.batch();batch.delete(marker);batch.update(c,{likesCount:0});await assertSucceeds(batch.commit());
  await assertFails(c.delete());
  await assertFails(a.doc("posts/p1/comments/c1").delete());
  await assertSucceeds(deleteComment(a,"p1","c1",0));
});


test("Story V2 opt-out blocks DM replies while legacy and sharing remain compatible",async()=>{
  const data=await seedV2("followers");
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const id=[ALICE,BOB].sort().join("_");
  await testEnv.withSecurityRulesDisabled(async c=>{
    const db=c.firestore();
    await db.doc("chats/"+id).set({participantUids:[ALICE,BOB],theme:"Soft Love",status:"active",createdAt:pastTs(),updatedAt:pastTs()});
    await db.doc("storiesV2/story_1").update({allowReplies:false});
  });
  const msg=(mid)=>({messageId:mid,senderId:BOB,receiverId:ALICE,participantUids:[BOB,ALICE],type:"story_reply",text:"Hello",createdAt:pastTs(),storyShare:{storyId:"story_1",storyAuthorId:ALICE,storyAuthorName:"",storyExpiresAt:data.expiresAt,audience:"followers"}});
  await assertFails(bob.doc("chats/"+id+"/messages/blocked").set(msg("blocked")));
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("storiesV2/story_1").update({allowReplies:true}));
  await assertSucceeds(bob.doc("chats/"+id+"/messages/enabled").set(msg("enabled")));
});


test("Profile handle claims require atomic owner and directory rename; WhatsApp stays private",async()=>{
 const alice=testEnv.authenticatedContext(ALICE).firestore(),bob=testEnv.authenticatedContext(BOB).firestore();
 const fb=require("firebase/compat/app");require("firebase/compat/firestore");const ts=(fb.default||fb).firestore.FieldValue.serverTimestamp();
 await testEnv.withSecurityRulesDisabled(async c=>{const db=c.firestore();for(const [uid,name] of [[ALICE,"alice"],[BOB,"bob"]]){
  const profile={userId:uid,fullName:name,username:name,gender:"Girl",friendCode:"FY-"+name,createdAt:pastTs(),updatedAt:pastTs()};
  await db.doc("users/"+uid).set(profile);await db.doc("directory/"+uid).set({...profile,usernameLower:name,privateProfile:false});
 }});
 await assertFails(alice.doc("users/"+ALICE).update({username:"newhandle",updatedAt:ts}));
 let batch=alice.batch();batch.set(alice.doc("profileHandles/newhandle"),{ownerId:ALICE,createdAt:ts});batch.update(alice.doc("users/"+ALICE),{username:"newhandle",links:["https://example.com"],whatsappPhone:"919876543210",banners:["Creator"],updatedAt:ts});batch.update(alice.doc("directory/"+ALICE),{username:"newhandle",usernameLower:"newhandle",links:["https://example.com"],banners:["Creator"],updatedAt:ts});await assertSucceeds(batch.commit());
 await assertFails(bob.doc("profileHandles/newhandle").set({ownerId:BOB,createdAt:ts}));
 await assertFails(bob.doc("users/"+ALICE).get());
 await assertFails(alice.doc("directory/"+ALICE).update({whatsappPhone:"919876543210",updatedAt:ts}));
 await assertFails(alice.doc("users/"+ALICE).update({links:["javascript:bad"],updatedAt:ts}));
 await assertFails(alice.doc("users/"+ALICE).update({banners:["1","2","3","4"],updatedAt:ts}));
});

test("Reposts must reference public posts and unique opens require an atomic viewer marker",async()=>{
 const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
 const fb=require("firebase/compat/app");require("firebase/compat/firestore");const ts=(fb.default||fb).firestore.FieldValue.serverTimestamp();
 await testEnv.withSecurityRulesDisabled(async c=>{const d=c.firestore();for(const [uid,name] of [[ALICE,"alice"],[BOB,"bob"]])await d.doc("directory/"+uid).set({userId:uid,privateProfile:false});
 const post={authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Hi",mediaType:"photo",mediaUrls:["https://example.com/photo.jpg"],audience:"public",likesCount:0,commentsCount:0,createdAt:pastTs(),updatedAt:pastTs()};await d.doc("posts/p1").set(post);await d.doc("posts/p2").set({...post,audience:"private"});
 });
 const mark=b.doc("users/"+BOB+"/reposts/p1"), pub=b.doc("posts/p1");
 await assertFails(mark.set({createdAt:ts,counted:true}));
 await assertFails(pub.update({repostCount:1,updatedAt:ts}));
 let repost=b.batch();repost.set(mark,{createdAt:ts,counted:true});repost.update(pub,{repostCount:1,updatedAt:ts});await assertSucceeds(repost.commit());
 await assertFails(mark.delete());
 await assertFails(pub.update({repostCount:2,updatedAt:ts}));
 await assertFails(a.doc("posts/p1").update({repostCount:99,updatedAt:ts}));
 let bad=b.batch();bad.set(b.doc("users/"+BOB+"/reposts/p2"),{createdAt:ts,counted:true});bad.update(b.doc("posts/p2"),{repostCount:1,updatedAt:ts});await assertFails(bad.commit());
 repost=b.batch();repost.delete(mark);repost.update(pub,{repostCount:0,updatedAt:ts});await assertSucceeds(repost.commit());
 // Legacy markers don't own any increment and must remain removable.
 await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("users/"+BOB+"/reposts/p1").set({createdAt:pastTs()}));
 await assertSucceeds(mark.delete());
 await assertFails(b.doc("posts/p1").update({viewCount:1,updatedAt:ts}));
 let batch=b.batch();batch.set(b.doc("posts/p1/uniqueOpens/"+BOB),{createdAt:ts});batch.update(b.doc("posts/p1"),{viewCount:1,updatedAt:ts});await assertSucceeds(batch.commit());
 await assertFails(a.doc("posts/p1/uniqueOpens/"+BOB).get());
 await assertFails(b.doc("posts/p1").update({viewCount:2,updatedAt:ts}));
 await assertFails(a.doc("posts/p1").update({taggedUserIds:[BOB,BOB],updatedAt:ts}));
 await assertSucceeds(a.doc("posts/p1").update({taggedUserIds:[BOB],updatedAt:ts}));
});


test("Profile analytics: paired daily count and opaque reach, no duplicates or private views",async()=>{
 const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore(),c=testEnv.authenticatedContext(CHARLIE).firestore();
 const fb=require("firebase/compat/app");require("firebase/compat/firestore");
 const F=(fb.default||fb).firestore.FieldValue, ts=F.serverTimestamp();
 const day=new Date();day.setUTCHours(0,0,0,0);const key=String(day.getTime());
 const tokenB="01234567-89ab-4cde-8123-0123456789ab",tokenC="11234567-89ab-4cde-8123-0123456789ab";
 await testEnv.withSecurityRulesDisabled(async ctx=>{
  const db=ctx.firestore();
  const post={authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Photo",mediaType:"photo",mediaUrls:["https://example.com/photo.jpg"],audience:"public",likesCount:0,commentsCount:0,createdAt:pastTs(),updatedAt:pastTs()};
  await db.doc("posts/first").set(post);await db.doc("posts/second").set(post);
  await db.doc("posts/privatepost").set({...post,audience:"private"});
  await db.doc("posts/textpost").set({...post,mediaType:"text",mediaUrls:[]});
 });
 const dayPath="users/"+ALICE+"/analyticsDays/"+key;
 const mapping=(viewer)=>"users/"+ALICE+"/analyticsViewerKeys/"+viewer;
 const reach=(token)=>"users/"+ALICE+"/analyticsReach/"+token;
 const marker=(post,viewer)=>"posts/"+post+"/dailyAnalyticsViewers/"+viewer;
 function event(db,viewer,post,token,createKey,dayStart=day){
  const dayKey=String(dayStart.getTime()), batch=db.batch();
  batch.set(db.doc(marker(post,viewer)),{dayKey,dayStart,token});
  batch.set(db.doc("users/"+ALICE+"/analyticsDays/"+dayKey),{dayStart,views:F.increment(1),lastPostId:post},{merge:true});
  if(createKey)batch.set(db.doc(mapping(viewer)),{token});
  batch.set(db.doc(reach(token)),{lastSeenAt:ts,lastPostId:post,dayKey});
  return batch.commit();
 }
 await assertFails(b.doc(dayPath).set({dayStart:day,views:100,lastPostId:"first"}));
 await assertFails(b.doc(marker("first",BOB)).set({dayKey:key,dayStart:day,token:tokenB}));
 await assertFails(b.doc(mapping(BOB)).set({token:tokenB}));
 await assertSucceeds(event(b,BOB,"first",tokenB,true));
 await assertFails(event(b,BOB,"first",tokenB,false));
 await assertSucceeds(event(b,BOB,"second",tokenB,false));
 await assertFails(event(c,CHARLIE,"first",tokenB,true));
 await assertSucceeds(event(c,CHARLIE,"first",tokenC,true));
 await assertFails(event(b,BOB,"privatepost",tokenB,false));
 await assertFails(event(b,BOB,"textpost",tokenB,false));
 await assertFails(event(a,ALICE,"first","21234567-89ab-4cde-8123-0123456789ab",true));
 await assertFails(event(b,BOB,"first",tokenB,false,new Date(day.getTime()-86400000)));
 const daily=await assertSucceeds(a.doc(dayPath).get());
 require("node:assert/strict").equal(daily.data().views,3);
 const reached=await assertSucceeds(a.collection("users/"+ALICE+"/analyticsReach").get());
 require("node:assert/strict").equal(reached.size,2);
 await assertFails(a.doc(mapping(BOB)).get());
 await assertFails(a.doc(marker("first",BOB)).get());
 await assertFails(b.doc(dayPath).get());
 await assertFails(b.doc(reach(tokenC)).get());
 await assertFails(b.doc(reach(tokenB)).update({lastSeenAt:ts}));
 await testEnv.withSecurityRulesDisabled(async ctx=>{
  await ctx.firestore().doc(marker("first",BOB)).update({dayStart:new Date(day.getTime()-86400000),dayKey:String(day.getTime()-86400000)});
 });
 await assertSucceeds(event(b,BOB,"first",tokenB,false));
});

test("Legacy signup cannot take a claimed handle, including case variants",async()=>{
 const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
 await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("profileHandles/claimed").set({ownerId:ALICE,createdAt:pastTs()}));
 const p={userId:BOB,fullName:"Bob",username:"Claimed",gender:"Boy",friendCode:"FY-BOB",createdAt:pastTs(),updatedAt:pastTs()};
 await assertFails(b.doc("users/"+BOB).set(p));
 await assertFails(b.doc("directory/"+BOB).set({...p,usernameLower:"claimed"}));
 await assertSucceeds(b.doc("users/"+BOB).set({...p,username:"bob"}));
 await assertSucceeds(b.doc("directory/"+BOB).set({...p,username:"bob",usernameLower:"bob"}));
});


// Test builders intentionally use the same atomic parent/child protocol as Android.
function serverStamp() {
  const fb=require("firebase/compat/app");require("firebase/compat/firestore");
  return (fb.default||fb).firestore.FieldValue.serverTimestamp();
}
function writeLike(db,postId,uid,count,adding=true) {
  const batch=db.batch(),post=db.doc("posts/"+postId),ref=post.collection("likes").doc(uid);
  if(adding)batch.set(ref,{userId:uid,createdAt:serverStamp()});else batch.delete(ref);
  batch.update(post,{likesCount:count,updatedAt:serverStamp()});return batch.commit();
}
function writeComment(db,postId,commentId,count,data) {
  const batch=db.batch(),post=db.doc("posts/"+postId);
  batch.set(post.collection("comments").doc(commentId),data);
  batch.update(post,{commentsCount:count,commentMutationId:commentId,updatedAt:serverStamp()});return batch.commit();
}
function deleteComment(db,postId,commentId,count) {
  const batch=db.batch(),post=db.doc("posts/"+postId);
  batch.delete(post.collection("comments").doc(commentId));
  batch.update(post,{commentsCount:count,commentMutationId:commentId,updatedAt:serverStamp()});return batch.commit();
}

test("Feed queries are audience scoped; friends-only posts and interactions reject outsiders, forged friends and blocks",async()=>{
 const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore(),c=testEnv.authenticatedContext(CHARLIE).firestore();
 const base={authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Media",mediaType:"photo",mediaUrls:["https://example.com/a.jpg"],audience:"friends",likesCount:1,commentsCount:1,createdAt:pastTs(),updatedAt:pastTs()};
 const pair=[ALICE,CHARLIE].sort().join("_");
 await testEnv.withSecurityRulesDisabled(async ctx=>{
  const db=ctx.firestore();
  await db.doc("posts/friends").set(base);await db.doc("posts/public").set({...base,audience:"public"});
  await db.doc("posts/private").set({...base,audience:"private"});
  await db.doc("posts/friends/comments/c1").set({authorId:ALICE,authorName:"Alice",text:"private comment",createdAt:pastTs()});
  await db.doc("posts/friends/likes/"+ALICE).set({userId:ALICE,createdAt:pastTs()});
  await db.doc("posts/friends/reactions/"+ALICE).set({userId:ALICE,emoji:"❤️",actorName:"Alice",createdAt:pastTs()});
  await db.doc("posts/friends/comments/c1/likes/"+CHARLIE).set({userId:CHARLIE,createdAt:pastTs()});
  await db.doc("friendships/"+pair).set({participantUids:[ALICE,CHARLIE],createdAt:pastTs()});
 });
 const publicQuery=db=>db.collection("posts").where("audience","==","public");
 const friendQuery=db=>db.collection("posts").where("audience","==","friends").where("authorId","==",ALICE);
 await assertSucceeds(publicQuery(c).get());
 await assertFails(c.collection("posts").where("audience","in",["public","friends"]).get());
 await assertFails(friendQuery(c).get());
 await assertFails(c.doc("posts/friends").get());
 await assertFails(c.doc("posts/friends/comments/c1").get());
 await assertFails(c.collection("posts/friends/comments").get());
 await assertFails(c.collection("posts/friends/likes").get());
 await assertFails(c.collection("posts/friends/reactions").get());
 await assertFails(c.doc("posts/friends/comments/c1/likes/"+CHARLIE).get());
 await assertFails(c.doc("posts/friends/reactions/"+CHARLIE).set({userId:CHARLIE,emoji:"❤️",actorName:"Charlie",createdAt:pastTs()}));
 await assertFails(writeLike(c,"friends",CHARLIE,2));
 await assertFails(writeComment(c,"friends","bad",2,{authorId:CHARLIE,authorName:"Charlie",text:"no",createdAt:pastTs()}));
 await assertSucceeds(a.collection("posts").where("authorId","==",ALICE).get());
 await seedInboxFriendship();
 await assertSucceeds(friendQuery(b).get());
 await assertSucceeds(b.doc("posts/friends").get());
 await assertSucceeds(b.collection("posts/friends/comments").get());
 await assertSucceeds(b.collection("posts/friends/likes").get());
 await assertSucceeds(b.collection("posts/friends/reactions").get());
 await assertFails(b.collection("posts").where("audience","==","friends").get());
 await assertFails(b.doc("posts/private").get());
 await assertSucceeds(writeLike(b,"friends",BOB,2));
 await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("users/"+ALICE+"/blockedUsers/"+BOB).set({blockedUid:BOB,createdAt:pastTs()}));
 await assertFails(friendQuery(b).get());
 await assertFails(b.collection("posts/friends/comments").get());
 await assertSucceeds(publicQuery(b).get());
 await testEnv.withSecurityRulesDisabled(async ctx=>{const db=ctx.firestore();await db.doc("users/"+ALICE+"/blockedUsers/"+BOB).delete();await db.doc("friendRequests/req_"+[ALICE,BOB].sort().join("_")).update({status:"unfriended"});});
 await assertFails(friendQuery(b).get());
});

test("Post counters cannot be forged by owners or outsiders; exactly one marker/comment per atomic mutation",async()=>{
 const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
 await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("posts/p").set({authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Media",mediaType:"photo",mediaUrls:["https://example.com/a.jpg"],audience:"public",likesCount:0,commentsCount:0,createdAt:pastTs(),updatedAt:pastTs()}));
 const post=b.doc("posts/p"),marker=post.collection("likes").doc(BOB),comment=post.collection("comments").doc("c1");
 const data={authorId:BOB,authorName:"Bob",text:"Hello",createdAt:pastTs()};
 await assertFails(a.doc("posts/p").update({likesCount:999,updatedAt:serverStamp()}));
 await assertFails(b.doc("posts/p").update({commentsCount:999,updatedAt:serverStamp()}));
 await assertFails(marker.set({userId:BOB,createdAt:serverStamp()}));
 await assertFails(writeLike(b,"p",BOB,100));
 await assertSucceeds(writeLike(b,"p",BOB,1));
 await assertFails(writeLike(b,"p",BOB,2));
 await assertFails(marker.delete());
 await assertSucceeds(writeLike(b,"p",BOB,0,false));
 await assertFails(comment.set(data));
 await assertFails(writeComment(b,"p","c1",5,data));
 let batch=b.batch();
 batch.set(comment,data);batch.set(post.collection("comments").doc("c2"),data);
 batch.update(post,{commentsCount:1,commentMutationId:"c1",updatedAt:serverStamp()});
 await assertFails(batch.commit());
 await assertSucceeds(writeComment(b,"p","c1",1,data));
 await assertFails(writeComment(b,"p","c1",2,data));
 await assertFails(comment.delete());
 await assertSucceeds(writeComment(b,"p","c2",2,{...data,parentCommentId:"c1"}));
 await assertSucceeds(deleteComment(b,"p","c2",1));
 await assertSucceeds(deleteComment(a,"p","c1",0));
 const final=await assertSucceeds(post.get());
 require("node:assert/strict").equal(final.data().commentsCount,0);
 require("node:assert/strict").equal(final.data().likesCount,0);
 // Existing drifted zero counts can be cleaned up without underflow.
 await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("posts/p/likes/"+BOB).set({userId:BOB,createdAt:pastTs()}));
 await assertSucceeds(writeLike(b,"p",BOB,0,false));
});

test("V2 story comments obey live audience, author identity, reply settings and moderation",async()=>{
  await seedV2("followers");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const alice=testEnv.authenticatedContext(ALICE).firestore(),bob=testEnv.authenticatedContext(BOB).firestore(),charlie=testEnv.authenticatedContext(CHARLIE).firestore();
  const path="storiesV2/story_1/comments/";
  await assertSucceeds(bob.doc(path+"c1").set({authorId:BOB,text:"Hello",createdAt:ts}));
  await assertSucceeds(alice.collection("storiesV2/story_1/comments").get());
  await assertFails(charlie.collection("storiesV2/story_1/comments").get());
  await assertFails(charlie.doc(path+"c2").set({authorId:CHARLIE,text:"No access",createdAt:ts}));
  await assertFails(bob.doc(path+"spoof").set({authorId:ALICE,text:"Forged",createdAt:ts}));
  await assertFails(bob.doc(path+"empty").set({authorId:BOB,text:"",createdAt:ts}));
  await assertFails(bob.doc(path+"large").set({authorId:BOB,text:"x".repeat(501),createdAt:ts}));
  await assertFails(bob.doc(path+"c1").update({text:"Edit"}));
  await assertFails(charlie.doc(path+"c1").delete());
  await assertSucceeds(alice.doc(path+"c1").delete());
  await assertSucceeds(bob.doc(path+"c3").set({authorId:BOB,text:"Own comment",createdAt:ts}));
  await assertSucceeds(bob.doc(path+"c3").delete());
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("storiesV2/story_1").update({allowReplies:false}));
  await assertFails(bob.doc(path+"disabled").set({authorId:BOB,text:"No",createdAt:ts}));
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("storiesV2/story_1").update({allowReplies:true,expiresAt:pastTs()}));
  await assertFails(bob.doc(path+"expired").set({authorId:BOB,text:"No",createdAt:ts}));
  await assertFails(alice.collection("storiesV2/story_1/comments").get());
});

const stickerZero={total:0,option0:0,option1:0,option2:0,option3:0,sliderSum:0};
const pollSticker={kind:"poll",prompt:"Tea or coffee?",options:["Tea","Coffee"],correctIndex:-1,url:"",endsAtMillis:0};
test("Interactive sticker drafts validate options, HTTPS links, timer and zero counters",async()=>{
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const a=testEnv.authenticatedContext(ALICE).firestore();
  const draft=v2Story(ALICE,"public");delete draft.expiresAt;draft.state="draft";draft.createdAt=ts;
  const make=(sticker,stats=stickerZero)=>({...draft,interactiveSticker:sticker,stickerStats:stats});
  await assertSucceeds(a.doc("storiesV2/poll_draft").set(make(pollSticker)));
  await assertFails(a.doc("storiesV2/bad_options").set(make({...pollSticker,options:["Tea",false]})));
  await assertFails(a.doc("storiesV2/duplicate_options").set(make({...pollSticker,options:["Tea","Tea"]})));
  await assertFails(a.doc("storiesV2/bad_quiz").set(make({...pollSticker,kind:"quiz",correctIndex:5})));
  await assertFails(a.doc("storiesV2/fake_stats").set(make(pollSticker,{...stickerZero,total:20})));
  const link={kind:"link",prompt:"Website",options:[],correctIndex:-1,url:"https://example.com",endsAtMillis:0};
  await assertSucceeds(a.doc("storiesV2/link_draft").set(make(link)));
  await assertFails(a.doc("storiesV2/unsafe_link").set(make({...link,url:"javascript:alert(1)"})));
  const countdown={...link,kind:"countdown",url:"",endsAtMillis:Date.now()+3600000};
  await assertSucceeds(a.doc("storiesV2/countdown_draft").set(make(countdown)));
  await assertFails(a.doc("storiesV2/expired_countdown").set(make({...countdown,endsAtMillis:Date.now()-3600000})));
});
test("Sticker votes enforce one atomic response, audience, integrity and expiry",async()=>{
  await seedV2("followers",{interactiveSticker:pollSticker,stickerStats:stickerZero});
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore(),c=testEnv.authenticatedContext(CHARLIE).firestore();
  const ref=b.doc("storiesV2/story_1"),mark=ref.collection("stickerResponses").doc(BOB);
  const choice={viewerId:BOB,kind:"poll",optionIndex:1,text:"",sliderValue:0,createdAt:ts};
  const next={...stickerZero,total:1,option1:1};
  await assertFails(mark.set(choice));await assertFails(ref.update({stickerStats:next}));
  let batch=b.batch();batch.set(mark,choice);batch.update(ref,{stickerStats:{...next,option1:2}});await assertFails(batch.commit());
  batch=b.batch();batch.set(mark,{...choice,viewerId:ALICE});batch.update(ref,{stickerStats:next});await assertFails(batch.commit());
  batch=b.batch();batch.set(mark,choice);batch.update(ref,{stickerStats:next});await assertSucceeds(batch.commit());
  await assertSucceeds(mark.get());await assertSucceeds(a.collection("storiesV2/story_1/stickerResponses").get());
  await assertFails(b.collection("storiesV2/story_1/stickerResponses").get());
  await assertFails(c.doc("storiesV2/story_1/stickerResponses/"+BOB).get());
  await assertFails(mark.update({optionIndex:0}));
  await assertFails(mark.delete());
  await assertFails(a.doc("storiesV2/story_1").update({stickerStats:{...next,total:99}}));
  const cref=c.doc("storiesV2/story_1");batch=c.batch();batch.set(cref.collection("stickerResponses").doc(CHARLIE),{...choice,viewerId:CHARLIE});batch.update(cref,{stickerStats:{...next,total:2,option1:2}});await assertFails(batch.commit());
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("storiesV2/story_1").update({expiresAt:pastTs()}));
  await assertFails(mark.get());
});
test("Question sticker answers remain private; slider aggregates are validated",async()=>{
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore(),c=testEnv.authenticatedContext(CHARLIE).firestore();
  const question={...pollSticker,kind:"question",options:[],prompt:"Tell me something"};
  await seedV2("public",{interactiveSticker:question,stickerStats:stickerZero});
  const ref=b.doc("storiesV2/story_1"),mark=ref.collection("stickerResponses").doc(BOB);
  let batch=b.batch();batch.set(mark,{viewerId:BOB,kind:"question",optionIndex:-1,text:"Private answer",sliderValue:0,createdAt:ts});batch.update(ref,{stickerStats:{...stickerZero,total:1}});await assertSucceeds(batch.commit());
  await assertSucceeds(a.doc("storiesV2/story_1/stickerResponses/"+BOB).get());await assertFails(c.doc("storiesV2/story_1/stickerResponses/"+BOB).get());
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("storiesV2/slider_story").set(v2Story(ALICE,"public",{interactiveSticker:{...question,kind:"slider"},stickerStats:stickerZero})));
  const slider=b.doc("storiesV2/slider_story");const score=slider.collection("stickerResponses").doc(BOB);
  batch=b.batch();batch.set(score,{viewerId:BOB,kind:"slider",optionIndex:-1,text:"",sliderValue:75,createdAt:ts});batch.update(slider,{stickerStats:{...stickerZero,total:1,sliderSum:100}});await assertFails(batch.commit());
  batch=b.batch();batch.set(score,{viewerId:BOB,kind:"slider",optionIndex:-1,text:"",sliderValue:75,createdAt:ts});batch.update(slider,{stickerStats:{...stickerZero,total:1,sliderSum:75}});await assertSucceeds(batch.commit());
});
test("Profile pins allow up to three owned public posts and hide stale private pins",async()=>{
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  await testEnv.withSecurityRulesDisabled(async c=>{const db=c.firestore();
    await db.doc("directory/"+ALICE).set({userId:ALICE,privateProfile:false});await db.doc("directory/"+BOB).set({userId:BOB,privateProfile:false});
    for(const id of ["p1","p2","p3","p4"])await db.doc("posts/"+id).set({authorId:ALICE,audience:"public"});
    await db.doc("posts/private1").set({authorId:ALICE,audience:"private"});
    await db.doc("posts/other1").set({authorId:BOB,audience:"public"});
  });
  const pin=a.doc("profilePins/"+ALICE);
  await assertFails(pin.set({postIds:["p1","p2","p3","p4"],updatedAt:ts}));
  await assertFails(pin.set({postIds:["other1"],updatedAt:ts}));await assertFails(pin.set({postIds:["private1"],updatedAt:ts}));
  await assertFails(pin.set({postIds:["p1","p1"],updatedAt:ts}));
  await assertSucceeds(pin.set({postIds:["p3","p1","p2"],updatedAt:ts}));
  await assertSucceeds(b.doc("profilePins/"+ALICE).get());
  await assertFails(b.doc("profilePins/"+ALICE).set({postIds:["p1"],updatedAt:ts}));
  await testEnv.withSecurityRulesDisabled(async c=>c.firestore().doc("posts/p3").update({audience:"private"}));
  await assertFails(b.doc("profilePins/"+ALICE).get());
  await assertSucceeds(pin.set({postIds:["p1","p2"],updatedAt:ts}));await assertSucceeds(b.doc("profilePins/"+ALICE).get());
  await assertSucceeds(pin.delete());
});

test("New follower-only stories and highlights use paired follows without widening legacy friends",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore(),c=testEnv.authenticatedContext(CHARLIE).firestore();
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const db=ctx.firestore();
    await db.doc("storiesV2/follow_story").set(v2Story(ALICE,"followers_only"));
    await db.doc("storiesV2/legacy_friend_story").set(v2Story(ALICE,"followers"));
    await db.doc("storyHighlightsV2/follow_highlight").set({authorId:ALICE,authorName:"Alice",mediaType:"image",audience:"followers_only",state:"active",createdAt:pastTs()});
    await db.doc("users/"+CHARLIE+"/following/"+ALICE).set({createdAt:pastTs()});
    await db.doc("users/"+BOB+"/following/"+ALICE).set({createdAt:pastTs()});
    await db.doc("users/"+ALICE+"/followers/"+BOB).set({createdAt:pastTs()});
  });
  await assertSucceeds(b.doc("storiesV2/follow_story").get());
  await assertSucceeds(b.collection("storiesV2").where("state","==","active").where("authorId","==",ALICE).where("audience","==","followers_only").orderBy("expiresAt","desc").limit(20).get());
  await assertFails(b.doc("storiesV2/legacy_friend_story").get());
  await assertFails(c.doc("storiesV2/follow_story").get());
  await assertSucceeds(b.doc("storyHighlightsV2/follow_highlight").get());
  await assertFails(c.doc("storyHighlightsV2/follow_highlight").get());
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("users/"+ALICE+"/blockedUsers/"+BOB).set({blockedUid:BOB,createdAt:pastTs()}));
  await assertFails(b.doc("storiesV2/follow_story").get());
  await assertFails(b.doc("storyHighlightsV2/follow_highlight").get());
  await assertSucceeds(a.doc("storiesV2/follow_story").get());
});

test("Follower-only story DM payload allows authorized cards and rejects forged or unrelated fields",async()=>{
  const data=v2Story(ALICE,"followers_only");
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  const ac=[ALICE,CHARLIE].sort().join("_"),ab=[ALICE,BOB].sort().join("_");
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const db=ctx.firestore();
    await db.doc("storiesV2/follow_share").set(data);
    await db.doc("users/"+BOB+"/following/"+ALICE).set({createdAt:pastTs()});
    await db.doc("users/"+ALICE+"/followers/"+BOB).set({createdAt:pastTs()});
    for(const [id,peer] of [[ab,BOB],[ac,CHARLIE]])await db.doc("chats/"+id).set({participantUids:[ALICE,peer],theme:"Soft Love",status:"active",createdAt:pastTs(),updatedAt:pastTs()});
  });
  const card=(id,sender,receiver,type="story_share")=>({messageId:id,senderId:sender,receiverId:receiver,participantUids:[sender,receiver],type,text:"Hello",createdAt:pastTs(),deliveredBy:[sender],readBy:[sender],storyShare:{storyId:"follow_share",storyAuthorId:ALICE,storyAuthorName:"",storyExpiresAt:data.expiresAt,audience:"followers_only"}});
  await assertSucceeds(a.doc("chats/"+ab+"/messages/authorized").set(card("authorized",ALICE,BOB)));
  await assertSucceeds(b.doc("chats/"+ab+"/messages/reply").set(card("reply",BOB,ALICE,"story_reply")));
  await assertFails(a.doc("chats/"+ac+"/messages/unauthorized").set(card("unauthorized",ALICE,CHARLIE)));
  await assertFails(a.doc("chats/"+ab+"/messages/bad").set({...card("bad",ALICE,BOB),mediaUrl:"https://example.com/private"}));
});


test("Story archive strictly owner-only, exact expiry, immutable audience, and highlight from expired source",async()=>{
  const original=await seedV2("followers");
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore(),c=testEnv.authenticatedContext(CHARLIE).firestore();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const fb=firebase.default||firebase;const ts=fb.firestore.FieldValue.serverTimestamp();
  const ref=a.doc("storyArchiveV2/story_1");const source=(await a.doc("storiesV2/story_1").get()).data();
  const exact=new fb.firestore.Timestamp(source.createdAt.seconds+30*86400,source.createdAt.nanoseconds);
  const draft={authorId:ALICE,authorName:source.authorName,mediaType:source.mediaType,audience:source.audience,state:"draft",originalCreatedAt:source.createdAt,expiresAt:exact,createdAt:ts};
  await assertFails(b.doc("storyArchiveV2/story_1").set(draft));
  await assertFails(ref.set({...draft,audience:"public"}));
  await assertFails(ref.set({...draft,expiresAt:new Date(exact.toMillis()+10000)}));
  await assertSucceeds(ref.set(draft));await assertFails(b.doc("storyArchiveV2/story_1").get());
  await assertFails(ref.update({state:"active",audience:"public"}));
  await assertSucceeds(ref.update({state:"active"}));
  await assertSucceeds(a.collection("storyArchiveV2").where("authorId","==",ALICE).limit(100).get());
  await assertFails(b.collection("storyArchiveV2").where("authorId","==",ALICE).get());
  await assertFails(b.doc("storyArchiveV2/story_1").get());
  await assertFails(b.doc("storyArchiveV2/story_1").delete());
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("storiesV2/story_1").update({expiresAt:pastTs()}));
  await assertFails(b.doc("storiesV2/story_1").get());
  const hl=a.doc("storyHighlightsV2/story_1");
  const hd={authorId:ALICE,authorName:source.authorName,mediaType:source.mediaType,audience:source.audience,state:"draft",createdAt:ts,album:"Travel"};
  await assertFails(hl.set({...hd,audience:"public"}));
  await assertSucceeds(hl.set(hd));await assertSucceeds(hl.update({state:"active"}));
  await assertFails(b.doc("storyHighlightsV2/story_1").update({album:"Forged"}));
  await assertFails(hl.update({audience:"public"}));await assertFails(hl.update({album:"x".repeat(41)}));
  await assertSucceeds(hl.update({album:"Memories"}));
  await assertSucceeds(b.doc("storyHighlightsV2/story_1").get());
  await assertFails(c.doc("storyHighlightsV2/story_1").get());
  await assertSucceeds(ref.delete());
  await assertSucceeds(b.doc("storyHighlightsV2/story_1").get());
});

test("Expired or forged archive cannot create a Highlight",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore();
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    await ctx.firestore().doc("storyArchiveV2/expired_archive").set({authorId:ALICE,authorName:"Alice",mediaType:"image",audience:"public",state:"active",originalCreatedAt:pastTs(),createdAt:pastTs(),expiresAt:pastTs()});
  });
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  await assertFails(a.doc("storyHighlightsV2/expired_archive").set({authorId:ALICE,authorName:"Alice",mediaType:"image",audience:"public",state:"draft",createdAt:ts,album:"Old"}));
});


test("Notes can explicitly target mutual accepted follows without widening legacy friends-only notes",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore(),c=testEnv.authenticatedContext(CHARLIE).firestore();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const fb=firebase.default||firebase;const ts=fb.firestore.FieldValue.serverTimestamp();
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const db=ctx.firestore();
    for(const [from,to] of [[ALICE,BOB],[BOB,ALICE],[CHARLIE,ALICE]]){
      await db.doc("users/"+from+"/following/"+to).set({createdAt:pastTs()});
      await db.doc("users/"+to+"/followers/"+from).set({createdAt:pastTs()});
    }
  });
  const ref=a.doc("inboxNotes/"+ALICE);
  async function publish(audience){
    await ref.set({text:"Hello",track:"",artist:"",state:"draft",createdAt:ts,audience});
    const stamp=(await ref.get()).data().createdAt;
    await ref.update({state:"active",expiresAt:new fb.firestore.Timestamp(stamp.seconds+86400,stamp.nanoseconds)});
  }
  await publish("friends");
  await assertFails(b.doc("inboxNotes/"+ALICE).get());
  await publish("mutual_followers");
  await assertSucceeds(b.doc("inboxNotes/"+ALICE).get());
  await assertFails(c.doc("inboxNotes/"+ALICE).get());
  await assertFails(ref.update({audience:"friends"}));
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("users/"+ALICE+"/blockedUsers/"+BOB).set({blockedUid:BOB,createdAt:pastTs()}));
  await assertFails(b.doc("inboxNotes/"+ALICE).get());
});


test("Managed video posts require paired upload draft, exact ID and atomic deletion",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const id="clip_test",marker=a.doc("postVideoUploads/"+id),post=a.doc("posts/"+id);
  const data={authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Clip",mediaType:"video",mediaUrls:["https://foryou.invalid/post-video/"+id],audience:"private",likesCount:0,commentsCount:0,createdAt:ts,updatedAt:ts};
  const draft={authorId:ALICE,state:"draft",createdAt:ts};
  await assertFails(post.set(data));
  await assertFails(b.doc("postVideoUploads/"+id).set(draft));
  await assertSucceeds(marker.set(draft));
  await assertFails(b.doc("postVideoUploads/"+id).get());
  await assertSucceeds(a.collection("postVideoUploads").where("authorId","==",ALICE).limit(100).get());
  await assertFails(b.collection("postVideoUploads").where("authorId","==",ALICE).get());
  await assertFails(post.set(data));await assertFails(marker.update({state:"active"}));
  const invalidCover=a.batch();invalidCover.set(post,{...data,thumbnailUrl:"https://example.com/cover.jpg"});invalidCover.update(marker,{state:"active"});
  await assertFails(invalidCover.commit());
  const cover="data:image/jpeg;base64,/9j/2Q==";
  const pair=a.batch();pair.set(post,{...data,thumbnailUrl:cover});pair.update(marker,{state:"active"});
  await assertSucceeds(pair.commit());const result=await assertSucceeds(a.doc("posts/"+id).get());
  require("node:assert/strict").equal(result.data().thumbnailUrl,cover);
  await assertFails(b.doc("posts/"+id).get());
  await assertFails(marker.update({state:"deleting"}));await assertFails(marker.delete());
  await assertFails(a.doc("posts/forged_clip").set(data));
  const del=a.batch();del.delete(post);del.update(marker,{state:"deleting"});await assertSucceeds(del.commit());
  await assertSucceeds(marker.delete());
});

test("Declined requests preserve history, stay private and cannot receive more pending messages",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  const id=[ALICE,BOB].sort().join("_");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const chat=a.doc("chats/"+id),msg=(text)=>({senderId:ALICE,receiverId:BOB,participantUids:[ALICE,BOB],type:"text",text,createdAt:ts});
  await assertSucceeds(chat.set({participantUids:[ALICE,BOB],theme:"Soft Love",status:"request",requestedBy:ALICE,lastMessage:"",lastSenderId:"",createdAt:ts,updatedAt:ts}));
  const batch=a.batch();batch.set(chat.collection("messages").doc("first"),msg("Hello"));
  batch.update(chat,{lastMessage:"Hello",lastMessageType:"text",lastMessageTypeAt:ts,lastSenderId:ALICE,unreadBy:[BOB],unreadCounts:{[BOB]:1},updatedAt:ts});
  await assertSucceeds(batch.commit());
  await assertFails(chat.update({lastMessageType:"arbitrary",lastMessageTypeAt:ts,updatedAt:ts}));
  const path="users/"+BOB+"/inboxPreferences/"+id;
  await assertFails(a.doc(path).set({declinedRequest:true}));
  await assertFails(a.doc("users/"+ALICE+"/inboxPreferences/"+id).set({declinedRequest:true}));
  await assertSucceeds(b.doc(path).set({declinedRequest:true}));
  await assertFails(a.doc(path).get());
  await assertSucceeds(b.doc("chats/"+id+"/messages/first").get());
  await assertFails(chat.collection("messages").doc("second").set(msg("No spam")));
  await assertSucceeds(b.doc(path).update({declinedRequest:false}));
  await assertSucceeds(chat.collection("messages").doc("second").set(msg("Restored")));
  await assertSucceeds(b.doc(path).update({declinedRequest:true}));
  const accept=b.batch();accept.update(b.doc("chats/"+id),{status:"active",updatedAt:ts});
  accept.set(b.doc(path),{declinedRequest:false,general:false},{merge:true});
  await assertSucceeds(accept.commit());
  await assertSucceeds(chat.collection("messages").doc("third").set(msg("Accepted")));
});

test("Atomic retry on one stable message ID leaves one unread increment and typed preview",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore();
  const id=[ALICE,BOB].sort().join("_");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const fb=firebase.default||firebase,ts=fb.firestore.FieldValue.serverTimestamp();
  const chat=a.doc("chats/"+id),message=chat.collection("messages").doc("stable_retry");
  await assertSucceeds(chat.set({participantUids:[ALICE,BOB],theme:"Soft Love",status:"request",requestedBy:ALICE,
    lastMessage:"",lastSenderId:"",unreadBy:[],unreadCounts:{[ALICE]:0,[BOB]:0},createdAt:ts,updatedAt:ts}));
  const send=()=>a.runTransaction(async tx=>{
    const current=await tx.get(chat);const previous=await tx.get(message);
    if(previous.exists)return false;
    if(!current.exists)throw Error("missing chat");
    tx.set(message,{senderId:ALICE,receiverId:BOB,participantUids:[ALICE,BOB],type:"text",text:"hello",clientMessageId:"stable_retry",createdAt:ts});
    tx.update(chat,{lastMessage:"hello",lastMessageType:"text",lastMessageTypeAt:ts,lastSenderId:ALICE,unreadBy:fb.firestore.FieldValue.arrayUnion(BOB),["unreadCounts."+BOB]:fb.firestore.FieldValue.increment(1),updatedAt:ts});
    return true;
  });
  const eq=require("node:assert/strict").equal;
  eq(await assertSucceeds(send()),true);
  eq(await assertSucceeds(send()),false);
  const data=(await assertSucceeds(chat.get())).data();
  eq(data.unreadCounts[BOB],1);eq(data.lastMessageType,"text");
  eq((await assertSucceeds(chat.collection("messages").get())).size,1);
});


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


test("Followed-post activity markers are private, validated and dismissal is monotonic", async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore(), b=testEnv.authenticatedContext(BOB).firestore();
  const firebase=require("firebase/compat/app"); require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const path="users/"+ALICE+"/followedPostActivity/post1", ref=a.doc(path);
  const created=pastTs();
  const marker={postCreatedAt:created,state:"read",updatedAt:ts};
  await assertFails(b.doc(path).set(marker));
  await assertFails(a.doc(path).set({...marker,state:"unread"}));
  await assertFails(a.doc(path).set({...marker,authorName:"leak"}));
  await assertSucceeds(ref.set(marker));
  await assertSucceeds(a.collection("users/"+ALICE+"/followedPostActivity").where("postCreatedAt",">=",new Date(0)).get());
  await assertFails(b.doc(path).get());
  await assertFails(b.collection("users/"+ALICE+"/followedPostActivity").get());
  await assertSucceeds(ref.update({state:"dismissed",updatedAt:ts}));
  await assertFails(ref.update({state:"read",updatedAt:ts}));
  await assertFails(ref.update({postCreatedAt:new Date(0),updatedAt:ts}));
  await assertFails(ref.delete());
  await assertSucceeds(ref.update({state:"dismissed",updatedAt:ts}));
});

test("Blocking can atomically cancel both directions of following and pending requests",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const paths=[
    "users/"+ALICE+"/following/"+BOB,"users/"+BOB+"/followers/"+ALICE,
    "users/"+BOB+"/following/"+ALICE,"users/"+ALICE+"/followers/"+BOB,
    "users/"+ALICE+"/followRequests/"+BOB,"users/"+BOB+"/followRequests/"+ALICE
  ];
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const d=ctx.firestore();
    for(const path of paths) await d.doc(path).set({createdAt:pastTs()});
  });
  const batch=a.batch();
  batch.set(a.doc("users/"+ALICE+"/blockedUsers/"+BOB),{blockedUid:BOB,blockedName:"Bob",createdAt:ts});
  for(const p of paths)batch.delete(a.doc(p));
  await assertSucceeds(batch.commit());
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const d=ctx.firestore();
    for(const p of paths)require("node:assert/strict").equal((await d.doc(p).get()).exists,false);
    require("node:assert/strict").equal((await d.doc("users/"+ALICE+"/blockedUsers/"+BOB).get()).exists,true);
  });
});


test("V23 post from Feed to saved Profile and DM retains references but revokes restricted or deleted media", async () => {
  await seedInboxFriendship();
  const alice = testEnv.authenticatedContext(ALICE).firestore();
  const bob = testEnv.authenticatedContext(BOB).firestore();
  const outsider = testEnv.authenticatedContext(CHARLIE).firestore();
  const now = pastTs();
  const postId = "integration_v23";
  const chatId = ALICE + "_" + BOB;
  const post = alice.collection("posts").doc(postId);
  const bobPost = bob.collection("posts").doc(postId);
  const chat = alice.collection("chats").doc(chatId);
  const saved = bob.collection("users").doc(BOB).collection("savedPosts").doc(postId);
  await assertSucceeds(post.set({authorId:ALICE,authorName:"Alice",authorUsername:"alice",
    caption:"Shared media",mediaType:"photo",mediaUrls:["https://example.com/photo.jpg"],
    audience:"public",likesCount:0,commentsCount:0,createdAt:now,updatedAt:now}));
  await assertSucceeds(bobPost.get());
  await assertSucceeds(saved.set({postId,createdAt:now}));
  await assertSucceeds(chat.set({participantUids:[ALICE,BOB],theme:"Soft Love",status:"active",createdAt:now,updatedAt:now}));
  const shared = {messageId:"integration_share",senderId:ALICE,receiverId:BOB,participantUids:[ALICE,BOB],
    type:"shared_post",text:"",sharedPost:{postId,authorId:ALICE,authorHandle:"@alice",authorAvatarUrl:"",
    thumbnailUrl:"",captionPreview:"Shared media",mediaType:"image"},readBy:[ALICE],deliveredBy:[ALICE],createdAt:now};
  const batch = alice.batch();
  batch.set(chat.collection("messages").doc("integration_share"),shared);
  batch.update(chat,{lastMessage:"Shared a post",lastSenderId:ALICE,updatedAt:now});
  await assertSucceeds(batch.commit());
  const bobMessage = bob.collection("chats").doc(chatId).collection("messages").doc("integration_share");
  await assertSucceeds(bobMessage.get());
  await assertFails(outsider.collection("chats").doc(chatId).collection("messages").doc("integration_share").get());
  await assertSucceeds(post.update({audience:"private",updatedAt:now}));
  await assertFails(bobPost.get());
  await assertSucceeds(saved.get());
  await assertSucceeds(bobMessage.get());
  await assertFails(chat.collection("messages").doc("private_share").set({...shared,messageId:"private_share"}));
  await assertSucceeds(post.delete());
  await assertFails(bobPost.get());
  await assertSucceeds(saved.get());
  await assertSucceeds(bobMessage.get());
});


test("V24 mixed carousel upload requires exact ordered draft, retains likes/save/DM, and deletion revokes access",async()=>{
  await seedInboxFriendship();
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  const c=testEnv.authenticatedContext(CHARLIE).firestore();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const id="mixed_v24",marker=a.doc("postVideoUploads/"+id),post=a.doc("posts/"+id);
  const kinds=["image","video","image"],refs=kinds.map((_,i)=>"https://foryou.invalid/post-carousel/"+id+"/"+i);
  const data={authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Mixed album",mediaType:"carousel",
    mediaKinds:kinds,mediaUrls:refs,audience:"public",likesCount:0,commentsCount:0,createdAt:ts,updatedAt:ts};
  const draft={authorId:ALICE,state:"draft",createdAt:ts,mediaKinds:kinds};
  await assertFails(post.set(data));
  await assertFails(b.doc("postVideoUploads/"+id).set(draft));
  await assertSucceeds(marker.set(draft));
  await assertFails(b.doc("postVideoUploads/"+id).get());
  await assertFails(marker.update({mediaKinds:["video","image","image"]}));
  await assertFails(post.set(data));
  await assertFails(marker.update({state:"active"}));
  async function pair(payload){
    const batch=a.batch();batch.set(post,payload);batch.update(marker,{state:"active"});return batch.commit();
  }
  await assertFails(pair({...data,mediaUrls:[refs[0],refs[0],refs[2]]}));
  await assertFails(pair({...data,mediaKinds:["video","image","image"]}));
  await assertFails(pair({...data,mediaUrls:[refs[0],refs[1],"https://example.com/forged.jpg"]}));
  const {mediaKinds:ignoredKinds,...legacy}=data;
  await assertFails(a.doc("posts/legacy_slot_forge").set({...legacy,mediaType:"photo",mediaUrls:[refs[0]]}));
  await assertSucceeds(pair(data));
  await assertSucceeds(b.doc("posts/"+id).get());
  await assertFails(post.update({mediaKinds:["video","image","image"],updatedAt:ts}));
  await assertSucceeds(writeLike(b,id,BOB,1));
  await assertSucceeds(b.doc("users/"+BOB+"/savedPosts/"+id).set({postId:id,createdAt:ts}));
  const chatId=ALICE+"_"+BOB,chat=a.doc("chats/"+chatId);
  await assertSucceeds(chat.set({participantUids:[ALICE,BOB],theme:"Soft Love",status:"active",createdAt:ts,updatedAt:ts}));
  const card={messageId:"mixed_card",senderId:ALICE,receiverId:BOB,participantUids:[ALICE,BOB],type:"shared_post",text:"",
    sharedPost:{postId:id,authorId:ALICE,authorHandle:"@alice",authorAvatarUrl:"",thumbnailUrl:"",captionPreview:"Mixed album",mediaType:"image"},
    readBy:[ALICE],deliveredBy:[ALICE],createdAt:ts};
  await assertFails(chat.collection("messages").doc("leak").set({...card,messageId:"leak",sharedPost:{...card.sharedPost,thumbnailUrl:refs[0]}}));
  const send=a.batch();send.set(chat.collection("messages").doc("mixed_card"),card);
  send.update(chat,{lastMessage:"Shared a carousel",lastSenderId:ALICE,updatedAt:ts});
  await assertSucceeds(send.commit());
  await assertSucceeds(b.doc("chats/"+chatId+"/messages/mixed_card").get());
  await assertFails(c.doc("chats/"+chatId+"/messages/mixed_card").get());
  await assertSucceeds(post.update({audience:"private",updatedAt:ts}));
  await assertFails(b.doc("posts/"+id).get());
  await assertSucceeds(b.doc("users/"+BOB+"/savedPosts/"+id).get());
  await assertFails(post.delete());
  await assertFails(marker.update({state:"deleting"}));
  const del=a.batch();del.delete(post);del.update(marker,{state:"deleting"});await assertSucceeds(del.commit());
  await assertSucceeds(marker.delete());
  await assertFails(b.doc("posts/"+id).get());
  await assertSucceeds(b.doc("chats/"+chatId+"/messages/mixed_card").get());
});

test("V24 ten media slots validate every position and reject malformed or oversized drafts",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const id="ten_v24",marker=a.doc("postVideoUploads/"+id),post=a.doc("posts/"+id);
  const kinds=Array.from({length:10},(_,i)=>i%2===0?"image":"video");
  const refs=kinds.map((_,i)=>"https://foryou.invalid/post-carousel/"+id+"/"+i);
  const draft={authorId:ALICE,state:"draft",createdAt:ts,mediaKinds:kinds};
  await assertFails(a.doc("postVideoUploads/one").set({...draft,mediaKinds:["image"]}));
  await assertFails(a.doc("postVideoUploads/eleven").set({...draft,mediaKinds:[...kinds,"image"]}));
  await assertFails(a.doc("postVideoUploads/bad").set({...draft,mediaKinds:["image","text"]}));
  await assertSucceeds(marker.set(draft));
  const data={authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Ten",mediaType:"carousel",mediaKinds:kinds,
    mediaUrls:refs,audience:"public",likesCount:0,commentsCount:0,createdAt:ts,updatedAt:ts};
  const bad=a.batch();bad.set(post,{...data,mediaUrls:[...refs.slice(0,9),refs[0]]});bad.update(marker,{state:"active"});await assertFails(bad.commit());
  const good=a.batch();good.set(post,data);good.update(marker,{state:"active"});await assertSucceeds(good.commit());
});


test("V25 cancellation atomically locks draft, rejects forged time, and permits delayed cleanup only",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const id="cancel_v25",marker=a.doc("postVideoUploads/"+id),post=a.doc("posts/"+id);
  const kinds=["image","video"],refs=kinds.map((_,i)=>"https://foryou.invalid/post-carousel/"+id+"/"+i);
  const data={authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Cancelled",mediaType:"carousel",
    mediaKinds:kinds,mediaUrls:refs,audience:"public",likesCount:0,commentsCount:0,createdAt:ts,updatedAt:ts};
  await assertSucceeds(marker.set({authorId:ALICE,state:"draft",createdAt:ts,mediaKinds:kinds}));
  await assertFails(marker.delete());
  await assertFails(b.doc("postVideoUploads/"+id).update({state:"cancelling",cancelledAt:ts}));
  await assertFails(marker.update({state:"cancelling",cancelledAt:new Date(0)}));
  await assertSucceeds(marker.update({state:"cancelling",cancelledAt:ts}));
  await assertFails(marker.update({state:"draft"}));
  await assertFails(marker.delete());
  const activate=a.batch();activate.set(post,data);activate.update(marker,{state:"active"});
  await assertFails(activate.commit());
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("postVideoUploads/"+id).update({cancelledAt:new Date(Date.now()-190000)}));
  await assertSucceeds(marker.delete());
  await testEnv.withSecurityRulesDisabled(async ctx=>require("node:assert/strict").equal((await ctx.firestore().doc("posts/"+id).get()).exists,false));
});

test("V25 successful atomic publish cannot be reset; only post deletion unlocks media cleanup",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore();
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const id="active_v25",marker=a.doc("postVideoUploads/"+id),post=a.doc("posts/"+id);
  const kinds=["image","video"],refs=kinds.map((_,i)=>"https://foryou.invalid/post-carousel/"+id+"/"+i);
  await assertSucceeds(marker.set({authorId:ALICE,state:"draft",createdAt:ts,mediaKinds:kinds}));
  const batch=a.batch();batch.set(post,{authorId:ALICE,authorName:"Alice",authorUsername:"alice",caption:"Published",mediaType:"carousel",
    mediaKinds:kinds,mediaUrls:refs,audience:"public",likesCount:0,commentsCount:0,createdAt:ts,updatedAt:ts});batch.update(marker,{state:"active"});
  await assertSucceeds(batch.commit());
  await assertFails(marker.update({state:"cancelling",cancelledAt:ts}));
  await assertFails(marker.delete());
  const del=a.batch();del.delete(post);del.update(marker,{state:"deleting"});await assertSucceeds(del.commit());
  await assertSucceeds(marker.delete());
  // Older single-video clients can still remove an unpublished legacy draft.
  const old=a.doc("postVideoUploads/legacy_v25");
  await assertSucceeds(old.set({authorId:ALICE,state:"draft",createdAt:ts}));
  await assertSucceeds(old.delete());
});


test("Private bookmark absolute transitions are idempotent and never overwrite an existing marker", async () => {
  const assert = require("node:assert/strict");
  const owner = testEnv.authenticatedContext(BOB).firestore();
  const other = testEnv.authenticatedContext(ALICE).firestore();
  const postId = "bookmark_v28";
  const path = "users/" + BOB + "/savedPosts/" + postId;
  const marker = owner.doc(path);
  const now = pastTs();
  const setTarget = (desired) => owner.runTransaction(async tx => {
    const prior = await tx.get(marker);
    if (prior.exists === desired) return;
    if (desired) tx.set(marker, {postId, createdAt: now});
    else tx.delete(marker);
  });

  await assertSucceeds(setTarget(false));
  await assertSucceeds(setTarget(true));
  const first = await assertSucceeds(marker.get());
  assert.equal(first.exists, true);
  await assertSucceeds(setTarget(true));
  const repeated = await assertSucceeds(marker.get());
  assert.equal(repeated.data().createdAt.toMillis(), first.data().createdAt.toMillis());
  // Existing rules deliberately disallow overwriting a bookmarked marker.
  await assertFails(marker.set({postId, createdAt: new Date(now.getTime() + 1000)}));
  await assertFails(other.doc(path).get());
  await assertFails(other.collection("users/" + BOB + "/savedPosts").get());
  await assertFails(other.doc(path).delete());
  await assertSucceeds(setTarget(false));
  await assertSucceeds(setTarget(false));
  assert.equal((await assertSucceeds(marker.get())).exists, false);
  await assertFails(other.doc(path).set({postId, createdAt: now}));
});


test("Repost absolute transactions preserve paired counters, legacy markers and private profiles", async () => {
  const assert=require("node:assert/strict");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const bob=testEnv.authenticatedContext(BOB).firestore();
  const charlie=testEnv.authenticatedContext(CHARLIE).firestore();
  const alice=testEnv.authenticatedContext(ALICE).firestore();
  const id="repost_idempotent_v28";
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const db=ctx.firestore();
    for(const uid of [ALICE,BOB,CHARLIE])await db.doc("directory/"+uid).set({userId:uid,privateProfile:false});
    await db.doc("posts/"+id).set({authorId:ALICE,authorName:"Alice",authorUsername:"alice",
      caption:"Photo",mediaType:"photo",mediaUrls:["https://example.com/photo.jpg"],audience:"public",
      likesCount:0,commentsCount:0,repostCount:0,createdAt:pastTs(),updatedAt:pastTs()});
  });
  const setTarget=(db,uid,desired)=>db.runTransaction(async tx=>{
    const marker=db.doc("users/"+uid+"/reposts/"+id),post=db.doc("posts/"+id);
    const prior=await tx.get(marker);
    if(prior.exists===desired)return;
    if(!desired&&prior.data().counted!==true){tx.delete(marker);return;}
    const source=await tx.get(post);
    if(!source.exists||source.data().audience!=="public")throw Error("Not public");
    const count=source.data().repostCount||0;
    if(desired)tx.set(marker,{createdAt:ts,counted:true});
    else tx.delete(marker);
    tx.update(post,{repostCount:desired?count+1:Math.max(0,count-1),updatedAt:ts});
  });
  const count=async()=> (await assertSucceeds(bob.doc("posts/"+id).get())).data().repostCount;
  await assertSucceeds(setTarget(bob,BOB,true));
  await assertSucceeds(setTarget(bob,BOB,true));
  assert.equal(await count(),1);
  await assertSucceeds(setTarget(charlie,CHARLIE,true));
  assert.equal(await count(),2);
  await assertSucceeds(setTarget(bob,BOB,false));
  await assertSucceeds(setTarget(bob,BOB,false));
  assert.equal(await count(),1);

  await testEnv.withSecurityRulesDisabled(async ctx=>{
    await ctx.firestore().doc("users/"+BOB+"/reposts/"+id).set({createdAt:pastTs()});
  });
  await assertSucceeds(setTarget(bob,BOB,false));
  assert.equal(await count(),1);
  assert.equal((await assertSucceeds(charlie.doc("users/"+CHARLIE+"/reposts/"+id).get())).exists,true);
  await assertSucceeds(setTarget(bob,BOB,true));
  await assertSucceeds(alice.collection("users/"+BOB+"/reposts").get());
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    await ctx.firestore().doc("directory/"+BOB).update({privateProfile:true});
  });
  await assertFails(alice.collection("users/"+BOB+"/reposts").get());
  await assertSucceeds(bob.collection("users/"+BOB+"/reposts").get());
  assert.equal(await count(),2);
});

test("Inbox preference merge transaction preserves private fields and request unread count",async()=>{
  const assert=require("node:assert/strict");
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  const id=[ALICE,BOB].sort().join("_");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const ts=(firebase.default||firebase).firestore.FieldValue.serverTimestamp();
  const chat=a.doc("chats/"+id),recipientChat=b.doc("chats/"+id),pref=b.doc("users/"+BOB+"/inboxPreferences/"+id);
  await assertSucceeds(chat.set({participantUids:[ALICE,BOB],theme:"Soft Love",status:"request",requestedBy:ALICE,
    lastMessage:"",lastSenderId:"",createdAt:ts,updatedAt:ts}));
  const send=a.batch();
  send.set(chat.collection("messages").doc("inbox_merge"),{senderId:ALICE,receiverId:BOB,participantUids:[ALICE,BOB],type:"text",text:"Hi",createdAt:ts});
  send.update(chat,{lastMessage:"Hi",lastMessageType:"text",lastMessageTypeAt:ts,lastSenderId:ALICE,unreadBy:[BOB],unreadCounts:{[BOB]:1},updatedAt:ts});
  await assertSucceeds(send.commit());
  await assertSucceeds(pref.set({pinned:true,general:true,markedUnread:true}));
  const merge=fields=>b.runTransaction(async tx=>{
    const doc=await tx.get(recipientChat);
    assert.equal(doc.data().status,"request");
    tx.set(pref,fields,{merge:true});
  });
  await assertSucceeds(merge({declinedRequest:true,markedUnread:false}));
  let data=(await pref.get()).data();
  assert.equal(data.pinned,true);assert.equal(data.general,true);assert.equal(data.markedUnread,false);assert.equal(data.declinedRequest,true);
  await assertFails(a.doc(pref.path).get());
  await assertSucceeds(merge({declinedRequest:false}));
  await assertSucceeds(merge({hiddenAt:ts}));
  data=(await pref.get()).data();
  assert.equal(data.declinedRequest,false);assert.equal(data.pinned,true);assert.equal(data.general,true);assert.ok(data.hiddenAt);
  assert.equal((await recipientChat.get()).data().unreadCounts[BOB],1);
});


test("Note draft and expired content remain private; owner can recover or delete",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  const pair=[ALICE,BOB].sort().join("_");
  const firebase=require("firebase/compat/app");require("firebase/compat/firestore");
  const fb=firebase.default||firebase;
  const ts=fb.firestore.FieldValue.serverTimestamp();
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const db=ctx.firestore();
    await db.doc("friendships/"+pair).set({participantUids:[ALICE,BOB],createdAt:pastTs()});
    await db.doc("friendRequests/req_"+pair).set({participantUids:[ALICE,BOB],fromUid:ALICE,toUid:BOB,status:"accepted",createdAt:pastTs(),updatedAt:pastTs()});
  });
  const ref=a.doc("inboxNotes/"+ALICE),peer=b.doc("inboxNotes/"+ALICE);
  await assertSucceeds(ref.set({text:"Private draft",track:"",artist:"",audience:"friends",state:"draft",createdAt:ts}));
  const draft=(await assertSucceeds(ref.get())).data();
  await assertFails(peer.get());
  await assertSucceeds(ref.update({state:"active",expiresAt:new fb.firestore.Timestamp(draft.createdAt.seconds+86400,draft.createdAt.nanoseconds)}));
  await assertSucceeds(peer.get());
  await testEnv.withSecurityRulesDisabled(async ctx=>ctx.firestore().doc("inboxNotes/"+ALICE).update({expiresAt:pastTs()}));
  await assertFails(peer.get());
  await assertSucceeds(ref.get());
  await assertSucceeds(ref.delete());
  const absent=await assertSucceeds(peer.get());
  if(absent.exists)throw new Error("Deleted note unexpectedly exists");
});

test("Activity read and clear transactions are recipient-only and leave unrelated records untouched",async()=>{
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  const root="users/"+ALICE+"/notifications/";
  const data={recipientId:ALICE,actorId:BOB,actorName:"Bob",type:"like",message:"Bob liked your post",targetId:"activity_actual",read:false,createdAt:pastTs()};
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const db=ctx.firestore();
    await db.doc(root+"one").set(data);
    await db.doc(root+"two").set(data);
    await db.doc("posts/activity_actual").set({authorId:ALICE,audience:"public"});
  });
  await assertFails(b.runTransaction(async tx=>{const ref=b.doc(root+"one");await tx.get(ref);tx.update(ref,{read:true});}));
  await assertSucceeds(a.runTransaction(async tx=>{const ref=a.doc(root+"one");const snap=await tx.get(ref);if(!snap.data().read)tx.update(ref,{read:true});}));
  await assertSucceeds(a.runTransaction(async tx=>{const ref=a.doc(root+"one");const snap=await tx.get(ref);if(snap.exists)tx.delete(ref);}));
  await assertFails(b.doc(root+"two").delete());
  const other=await assertSucceeds(a.doc(root+"two").get());
  if(!other.exists||other.data().read)throw new Error("Unrelated activity changed");
  const post=await assertSucceeds(a.doc("posts/activity_actual").get());
  if(!post.exists)throw new Error("Source post was deleted");
});

test("Discovery public query and private filters do not authorize another account's markers",async()=>{
  const assert=require("node:assert/strict");
  const a=testEnv.authenticatedContext(ALICE).firestore(),b=testEnv.authenticatedContext(BOB).firestore();
  await testEnv.withSecurityRulesDisabled(async ctx=>{
    const db=ctx.firestore();
    await db.doc("directory/"+BOB).set({userId:BOB,privateProfile:true});
    for(const audience of ["public","friends","private"])
      await db.doc("posts/discovery_"+audience).set({authorId:BOB,audience});
    await db.doc("users/"+ALICE+"/hiddenPosts/discovery_public").set({postId:"discovery_public",createdAt:pastTs()});
    await db.doc("users/"+ALICE+"/blockedUsers/"+BOB).set({blockedUid:BOB,createdAt:pastTs()});
  });
  const publicPosts=await assertSucceeds(a.collection("posts").where("audience","==","public").get());
  const ids=publicPosts.docs.map(doc=>doc.id);
  assert.ok(ids.includes("discovery_public"));
  assert.ok(!ids.includes("discovery_private"));
  assert.ok(!ids.includes("discovery_friends"));
  const directory=await assertSucceeds(a.collection("directory").get());
  assert.ok(directory.docs.some(doc=>doc.id===BOB&&doc.data().privateProfile===true));
  const hidden=await assertSucceeds(a.collection("users/"+ALICE+"/hiddenPosts").get());
  const blocked=await assertSucceeds(a.collection("users/"+ALICE+"/blockedUsers").get());
  assert.ok(hidden.docs.some(doc=>doc.id==="discovery_public"));
  assert.ok(blocked.docs.some(doc=>doc.id===BOB));
  await assertFails(b.collection("users/"+ALICE+"/hiddenPosts").get());
  await assertFails(b.collection("users/"+ALICE+"/blockedUsers").get());
});

test("Live location is opt-in, exact-recipient only, expires and revokes", async () => {
  const a=testEnv.authenticatedContext(ALICE).firestore();
  const b=testEnv.authenticatedContext(BOB).firestore();
  const c=testEnv.authenticatedContext(CHARLIE).firestore();
  const anon=testEnv.unauthenticatedContext().firestore();
  const pair=[ALICE,BOB].sort().join("_");
  const path="mapLiveShares/"+ALICE+"/recipients/"+BOB;
  async function seed(fn){await testEnv.withSecurityRulesDisabled(async ctx=>fn(ctx.firestore()));}
  // Reuse compat FieldValue from the SDK already used by other rule tests.
  const sdk=require("firebase/compat/app");require("firebase/compat/firestore");
  const serverTimestamp=()=> (sdk.default||sdk).firestore.FieldValue.serverTimestamp();
  const share={ownerUid:ALICE,recipientUid:BOB,latitude:12.34,longitude:56.78,sessionId:"session_1",
    updatedAt:serverTimestamp(),expiresAt:new Date(Date.now()+10*60*1000)};
  await assertFails(a.doc(path).set(share));
  await seed(async db=>{
    await db.doc("directory/"+ALICE).set({userId:ALICE});
    await db.doc("directory/"+BOB).set({userId:BOB});
    await db.doc("friendships/"+pair).set({participantUids:[ALICE,BOB]});
    await db.doc("friendRequests/req_"+pair).set({participantUids:[ALICE,BOB],status:"accepted"});
  });
  await assertFails(a.doc(path).set({...share,latitude:91}));
  await assertFails(a.doc(path).set({...share,expiresAt:new Date(Date.now()+16*60*1000)}));
  await assertSucceeds(a.doc(path).set(share));
  await assertSucceeds(b.doc(path).get());
  await assertFails(c.doc(path).get());
  await assertFails(anon.doc(path).get());
  await assertFails(b.collection("mapLiveShares/"+ALICE+"/recipients").get());
  await assertFails(b.doc(path).update({latitude:3,updatedAt:serverTimestamp()}));
  await assertFails(a.doc(path).update({expiresAt:new Date(Date.now()+11*60*1000),updatedAt:serverTimestamp()}));
  await assertSucceeds(a.doc(path).update({latitude:13,updatedAt:serverTimestamp()}));
  await seed(async db=>db.doc(path).update({updatedAt:new Date(Date.now()-91_000)}));
  await assertFails(b.doc(path).get());
  await assertSucceeds(a.doc(path).update({updatedAt:serverTimestamp()}));
  await seed(async db=>db.doc("users/"+BOB+"/blockedUsers/"+ALICE).set({blockedUid:ALICE}));
  await assertFails(b.doc(path).get());
  await assertFails(a.doc(path).update({updatedAt:serverTimestamp()}));
  await assertSucceeds(a.doc(path).delete());
  await assertFails(b.doc(path).get());
});
