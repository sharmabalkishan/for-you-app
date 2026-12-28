// Build FCM payloads only from a committed, owner-scoped model message.
export function scheduledAiAlert({uid,bot,messageId,text,profile}){
  if(typeof uid!=="string"||!/^[-_A-Za-z0-9]{1,128}$/.test(uid)||
     !["sanvi","jordan"].includes(bot?.id)||typeof messageId!=="string"||!/^scheduled_[-_A-Za-z0-9]{1,118}$/.test(messageId)||
     typeof text!=="string"||!text.trim()||profile?.userId!==uid||profile?.notificationsEnabled===false)return [];
  const tokens=[...new Set([profile.fcmToken,...(Array.isArray(profile.fcmTokens)?profile.fcmTokens:[])]
    .filter(t=>typeof t==="string"&&t.length>0&&t.length<=4096))].slice(0,5);
  const data={type:"ai_message",recipientId:uid,botId:bot.id,messageId,
    title:bot.id==="sanvi"?"Sanvi":"Jordan",body:text.trim().slice(0,500)};
  return tokens.map(token=>({token,data,android:{priority:"high",ttl:3600_000}}));
}
export async function notifyScheduledAi(messaging,delivery){
  const alerts=scheduledAiAlert(delivery);
  const results=await Promise.allSettled(alerts.map(message=>messaging.send(message)));
  return {sent:results.filter(result=>result.status==="fulfilled").length,failed:results.filter(result=>result.status==="rejected").length};
}
