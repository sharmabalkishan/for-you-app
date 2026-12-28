import {spawnSync} from "node:child_process";
import {execFile} from "node:child_process";
import {promisify} from "node:util";
import {mkdtemp,writeFile,readFile,rm} from "node:fs/promises";
import {tmpdir} from "node:os";
import {join} from "node:path";
const run=promisify(execFile);
const modern=spawnSync("magick",["-version"],{stdio:"ignore"}).status===0;
const command=modern?"magick":"convert";
const opts={timeout:20_000,maxBuffer:8_000_000,encoding:"utf8"};
const cleanXml=s=>s.replace(/&/g,"&amp;").replace(/</g,"&lt;").replace(/>/g,"&gt;");
export function validOverlay(value){
  if(typeof value!=="string"||!value.startsWith("data:image/jpeg;base64,")||value.length>90_000)return false;
  const b=Buffer.from(value.slice(23),"base64");
  return b.length>=512&&b.length<=65_000&&b[0]===0xff&&b[1]===0xd8&&b.at(-2)===0xff&&b.at(-1)===0xd9;
}
async function identify(path){
  const query=modern?["identify","-format","%w %h",path]:["-format","%w %h",path];
  const {stdout}=await run(modern?"magick":"identify",query,opts);
  return stdout.trim().split(" ").map(Number);
}
export async function renderShayariPhoto(bytes,poem,botName){
  if(!Buffer.isBuffer(bytes)||bytes.length<512||bytes.length>5_000_000||bytes[0]!==0xff||bytes[1]!==0xd8)throw new Error("Not a bounded JPEG");
  const lines=String(poem).split("\n").map(x=>x.trim()).filter(Boolean);
  if(lines.length<2||lines.length>4||lines.some(x=>x.length>150)||!["Sanvi","Jordan"].includes(botName))throw new Error("Invalid poem overlay");
  const dir=await mkdtemp(join(tmpdir(),"foryou-poem-"));
  try{
    const input=join(dir,"source.jpg"),text=join(dir,"poem.png"),layout=join(dir,"layout.png"),out=join(dir,"out.jpg");
    await writeFile(input,bytes);
    const common=["-limit","memory","192MiB","-limit","map","192MiB","-limit","area","28MP"];
    const markup='<span font_desc="Noto Sans Devanagari Bold 29" foreground="#FFFFFF">'+cleanXml(lines.join("\n"))+'</span>\n<span font_desc="Noto Sans Devanagari 21" foreground="#FFE7B8">— '+botName+'</span>';
    await run(command,[...common,"-background","none","-density","96","-size","600x","-define","pango:align=center","pango:"+markup,text],opts);
    const [tw,th]=await identify(text);
    if(!Number.isFinite(tw)||!Number.isFinite(th)||tw<100||tw>650||th<40||th>300)throw new Error("Poem layout outside safe zone");
    const top=900-th-70;
    await run(command,[...common,input,"-auto-orient","-resize","720x900^","-gravity","center","-extent","720x900","-strip",
      "-gravity","northwest","-fill","#151320D8","-draw", "roundrectangle 30,"+(top-20)+" 690,870 20,20",
      text,"-geometry","+"+Math.round((720-tw)/2)+"+"+top,"-composite","-strip",layout],opts);
    for(const quality of [86,78,70,62,54,46,38]){
      await run(command,[...common,layout,"-strip","-sampling-factor","4:2:0","-quality",String(quality),out],opts);
      const b=await readFile(out);const value="data:image/jpeg;base64,"+b.toString("base64");
      if(validOverlay(value))return {mediaUrl:value,width:720,height:900,overlayVersion:1};
    }
    throw new Error("Rendered image exceeds free-tier document budget");
  }finally{await rm(dir,{recursive:true,force:true});}
}
