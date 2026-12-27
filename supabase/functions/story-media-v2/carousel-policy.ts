/** Pure path and type policy, shared by upload/verify/read/delete. */
export const CAROUSEL_MAX_ITEMS = 10;
export const CAROUSEL_MAX_BYTES = 45 * 1024 * 1024;
export const CAROUSEL_MAX_OBJECTS_PER_OWNER = 20;
export type Kind = "image" | "video";
const idValid = (id: string) => /^[A-Za-z0-9_-]{1,128}$/.test(id);
export function kindsValid(value: unknown): value is Kind[] {
  return Array.isArray(value) && value.length >= 2 && value.length <= CAROUSEL_MAX_ITEMS &&
    value.every(k => k === "image" || k === "video");
}
export function slotNumber(part: string): number | null {
  return /^slot-[0-9]$/.test(part) ? Number(part.slice(5)) : null;
}
export function slotRef(id: string, index: number): string {
  if (!idValid(id) || !Number.isInteger(index) || index < 0 || index >= CAROUSEL_MAX_ITEMS) throw Error("slot");
  return "https://foryou.invalid/post-carousel/"+id+"/"+index;
}
export function objectName(owner: string, id: string, index: number, kind: Kind): string {
  if (!idValid(owner)) throw Error("owner");
  slotRef(id,index);
  return owner+"."+id+"."+index+"."+(kind==="video"?"mp4":"jpg");
}
export function exactRefs(id: string, kinds: Kind[], refs: unknown[]): boolean {
  return kindsValid(kinds) && refs.length===kinds.length && refs.every((r,i)=>r===slotRef(id,i));
}
export function byteLimit(kind: Kind): number { return (kind==="video"?15:2)*1024*1024; }
export function mime(kind: Kind): string { return kind==="video"?"video/mp4":"image/jpeg"; }
export function validBytes(kind: Kind, bytes: Uint8Array, claimed: number, type: string | null): boolean {
  if(!Number.isInteger(claimed)||claimed<=0||claimed>byteLimit(kind)||bytes.length!==claimed||type!==mime(kind))return false;
  return kind==="video"
    ? bytes.length>=13 && String.fromCharCode(...bytes.slice(4,8))==="ftyp"
    : bytes.length>=4 && bytes[0]===255 && bytes[1]===216 && bytes[2]===255;
}
export function inventoryReady(owner:string,id:string,kinds:Kind[],objects:{name:string,size:number}[]):boolean {
  if(!kindsValid(kinds))return false;
  let total=0;
  for(let i=0;i<kinds.length;i++){
    const info=objects.find(x=>x.name===objectName(owner,id,i,kinds[i]));
    if(!info||!Number.isInteger(info.size)||info.size<1||info.size>byteLimit(kinds[i]))return false;
    total+=info.size;
  }
  return total<=CAROUSEL_MAX_BYTES;
}
