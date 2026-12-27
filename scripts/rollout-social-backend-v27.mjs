// Authorized production rollout: add only six reviewed indexes, then switch the rules release.
// Requires existing deployment credential; never creates a project, billing account, user or document.
import fs from "node:fs";
import crypto from "node:crypto";
const project="for-you-f6027";
const oldHash="0d3cd920235f6a8c6a05bdc13d75ed4059820b7fa846207b938aa2b6fb23e782";
const newHash="bec14adefdc25e2c59ee0169e5dc0b70331808f79c646c6109dd878a062014ec";
const rulesRoot="https://firebaserules.googleapis.com/v1/";
const dbRoot="https://firestore.googleapis.com/v1/projects/"+project+"/databases/(default)/collectionGroups/";
const releaseName="projects/"+project+"/releases/cloud.firestore";
const headers={Authorization:"Bearer "+process.env.ROLLOUT_TOKEN,"Content-Type":"application/json"};
const source=fs.readFileSync("firestore.rules","utf8");
const spec=JSON.parse(fs.readFileSync("firestore.indexes.json","utf8"));
const digest=s=>crypto.createHash("sha256").update(s.trim()).digest("hex");
const sleep=ms=>new Promise(r=>setTimeout(r,ms));
if(!process.env.ROLLOUT_TOKEN||digest(source)!==newHash||JSON.stringify(spec)!=="{\"indexes\":[{\"collectionGroup\":\"storiesV2\",\"queryScope\":\"COLLECTION\",\"fields\":[{\"fieldPath\":\"state\",\"order\":\"ASCENDING\"},{\"fieldPath\":\"audience\",\"order\":\"ASCENDING\"},{\"fieldPath\":\"expiresAt\",\"order\":\"DESCENDING\"}]},{\"collectionGroup\":\"storiesV2\",\"queryScope\":\"COLLECTION\",\"fields\":[{\"fieldPath\":\"state\",\"order\":\"ASCENDING\"},{\"fieldPath\":\"authorId\",\"order\":\"ASCENDING\"},{\"fieldPath\":\"expiresAt\",\"order\":\"DESCENDING\"}]},{\"collectionGroup\":\"storiesV2\",\"queryScope\":\"COLLECTION\",\"fields\":[{\"fieldPath\":\"state\",\"order\":\"ASCENDING\"},{\"fieldPath\":\"authorId\",\"order\":\"ASCENDING\"},{\"fieldPath\":\"audience\",\"order\":\"ASCENDING\"},{\"fieldPath\":\"expiresAt\",\"order\":\"DESCENDING\"}]},{\"collectionGroup\":\"posts\",\"queryScope\":\"COLLECTION\",\"fields\":[{\"fieldPath\":\"taggedUserIds\",\"arrayConfig\":\"CONTAINS\"},{\"fieldPath\":\"audience\",\"order\":\"ASCENDING\"}]},{\"collectionGroup\":\"posts\",\"queryScope\":\"COLLECTION\",\"fields\":[{\"fieldPath\":\"taggedUserIds\",\"arrayConfig\":\"CONTAINS\"},{\"fieldPath\":\"authorId\",\"order\":\"ASCENDING\"}]},{\"collectionGroup\":\"posts\",\"queryScope\":\"COLLECTION\",\"fields\":[{\"fieldPath\":\"audience\",\"order\":\"ASCENDING\"},{\"fieldPath\":\"authorId\",\"order\":\"ASCENDING\"}]}],\"fieldOverrides\":[]}")throw Error("Unreviewed rollout inputs");
async function request(url,method="GET",body) {
  const response=await fetch(url,{method,headers,...(body===undefined?{}:{body:JSON.stringify(body)})});
  const data=await response.json().catch(()=>({}));
  return {status:response.status,ok:response.ok,data};
}
async function must(url,method="GET",body,label="request"){
  const r=await request(url,method,body);
  if(!r.ok){console.log(label+" HTTP: "+r.status);throw Error(label+" denied or failed");}
  return r.data;
}
async function live(){
  const rel=await must(rulesRoot+releaseName,"GET",undefined,"read release");
  if(!/^projects\/for-you-f6027\/rulesets\/[\w-]+$/.test(rel.rulesetName))throw Error("Unexpected release");
  const rules=await must(rulesRoot+rel.rulesetName,"GET",undefined,"read rules");
  return {name:rel.rulesetName,hash:digest(rules.source.files.map(x=>x.content).join("\n"))};
}
function shape(x){
  return JSON.stringify({queryScope:x.queryScope,fields:x.fields.filter(f=>f.fieldPath!=="__name__").map(f=>({fieldPath:f.fieldPath,...(f.order?{order:f.order}:{arrayConfig:f.arrayConfig})}))});
}
async function indexes(group="-"){
  let all=[],token="";
  do {
    const url=dbRoot+encodeURIComponent(group)+"/indexes"+(token?"?pageToken="+encodeURIComponent(token):"");
    const p=await must(url,"GET",undefined,"list indexes");
    all.push(...(p.indexes??[]));token=p.nextPageToken??"";
  }while(token);
  return all;
}
// This one-time fallback is limited to the project owner’s fresh console evidence from
// 2026-12-27 16:25 IST (Spark, No-cost $0/month). No screenshot or private account data is stored.
// It never enables a service or attaches a billing account, and expires at 18:00 IST.
async function verifyPlan(){
  const billing=await request("https://cloudbilling.googleapis.com/v1/projects/"+project+"/billingInfo");
  if(billing.ok){
    if(billing.data.billingEnabled!==false)throw Error("Billing is enabled or unverified; no changes allowed");
    console.log("Machine billing check: billingEnabled=false");
    return;
  }
  const previouslyDiagnosed=billing.status===403&&(billing.data.error?.details??[]).some(d=>d.reason==="SERVICE_DISABLED"&&d.metadata?.service==="cloudbilling.googleapis.com");
  const freshOwnerEvidence=process.env.GITHUB_REF==="refs/heads/ops/for-you-v27-backend"&&process.env.GITHUB_RUN_ATTEMPT==="1"&&Date.now()>=Date.parse("2026-12-27T10:55:00Z")&&Date.now()<Date.parse("2026-12-27T12:30:00Z");
  if(!previouslyDiagnosed||!freshOwnerEvidence)throw Error("Billing check unavailable and fresh owner Spark evidence not applicable; stop");
  console.log("Billing API disabled; manually verified owner console Spark / no-cost evidence, 16:25 IST. No API enable or billing change.");
}
await verifyPlan();
// Confirm only the permissions required for the reviewed deployment. Allow IAM propagation
// after the owner's requested change; never grant permissions or modify IAM from this workflow.
const requiredPermissions=["datastore.indexes.create","datastore.indexes.get","datastore.indexes.list","firebaserules.rulesets.create","firebaserules.rulesets.get","firebaserules.releases.get","firebaserules.releases.update"];
let missing=requiredPermissions;
for(let attempt=0;attempt<9;attempt++){
  const permissionResult=await must("https://cloudresourcemanager.googleapis.com/v1/projects/"+project+":testIamPermissions","POST",{permissions:requiredPermissions},"check deployment permissions");
  missing=requiredPermissions.filter(p=>!(permissionResult.permissions??[]).includes(p));
  if(!missing.length){console.log("Reviewed deployment permissions: all 7 granted");break;}
  console.log("Missing deployment permissions:",missing.join(","));
  if(attempt<8)await sleep(10000);
}
if(missing.length)throw Error("Required deployment permission still missing; no mutation");
let before=await live();
console.log("Before rules SHA256:",before.hash);
if(![oldHash,newHash].includes(before.hash))throw Error("Live rules changed since audit; stop");
console.log("Retained prior ruleset:",before.name);
let all=await indexes();
console.log("Existing composite indexes:",all.length);
if(all.length+spec.indexes.length>200)throw Error("Free index quota guard");
const groups=[...new Set(spec.indexes.map(i=>i.collectionGroup))];
const inventory=new Map();
for(const group of groups)inventory.set(group,await indexes(group));
for(const item of spec.indexes){
  const existing=inventory.get(item.collectionGroup).find(x=>shape(x)===shape(item));
  if(existing){console.log("Existing index",item.collectionGroup,item.fields.map(f=>f.fieldPath).join(","),existing.state);continue;}
  const r=await request(dbRoot+item.collectionGroup+"/indexes","POST",{queryScope:item.queryScope,fields:item.fields});
  if(!r.ok&&r.status!==409){console.log("Index create HTTP:",r.status,item.collectionGroup);throw Error("Index creation failed");}
  console.log("Index requested",item.collectionGroup,item.fields.map(f=>f.fieldPath).join(","));
}
let ready=0;
for(let attempt=0;attempt<50;attempt++){
  for(const group of groups)inventory.set(group,await indexes(group));
  const matches=spec.indexes.map(x=>inventory.get(x.collectionGroup).find(i=>shape(i)===shape(x)));
  if(matches.some(x=>x?.state==="NEEDS_REPAIR"))throw Error("Index needs repair; rules release unchanged");
  ready=matches.filter(x=>x?.state==="READY").length;
  console.log("Reviewed indexes ready:",ready,"/",spec.indexes.length);
  if(ready===spec.indexes.length)break;
  await sleep(12000);
}
if(ready!==spec.indexes.length)throw Error("Indexes still building; rules release unchanged; resume when ready");
const fresh=await live();
if(fresh.name!==before.name||fresh.hash!==before.hash)throw Error("Rules changed concurrently; stop");
if(before.hash===newHash){console.log("Already deployed exact verified rules; no repeat");process.exit(0);}
const candidate=await must(rulesRoot+"projects/"+project+"/rulesets","POST",{source:{files:[{name:"firestore.rules",content:source}]}},"compile ruleset");
if(!/^projects\/for-you-f6027\/rulesets\/[\w-]+$/.test(candidate.name))throw Error("Unexpected candidate");
const verify=await must(rulesRoot+candidate.name,"GET",undefined,"verify candidate");
if(digest(verify.source.files.map(x=>x.content).join("\n"))!==newHash)throw Error("Candidate hash mismatch");
await verifyPlan();
const check=await live();
if(check.name!==before.name||check.hash!==before.hash)throw Error("Rules changed while compiling; stop");
// The prior immutable ruleset is retained for an intentional rollback, never deleted.
await must(rulesRoot+releaseName,"PATCH",{release:{name:releaseName,rulesetName:candidate.name},updateMask:"rulesetName"},"activate reviewed rules");
const after=await live();
if(after.name!==candidate.name||after.hash!==newHash)throw Error("Live verification mismatch; inspect before any further action");
console.log("Live rules SHA256:",after.hash);
console.log("Production rules match reviewed candidate:",true);
console.log("Reviewed indexes ready:",ready,"/",spec.indexes.length);
console.log("No document writes, index deletions, paid-service changes or bot deployment.");
