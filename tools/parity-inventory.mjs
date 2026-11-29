#!/usr/bin/env node
// Read-only parity source discovery. Node 18+; no dependencies.
// Usage: node tools/parity-inventory.mjs BURROW_REPO BURROW_SHA RACCOON_REPO RACCOON_SHA > parity-map.json
// Use immutable commit SHAs; never treats file presence or equality as functional acceptance.
// --self-test runs classification checks. Only Project-Burrow/src main/test java/resources are inventoried.
// Same relative source-root paths identify candidates; renamed/repackaged files need manual mapping.
import { execFileSync } from "node:child_process";
function inventory(donorTree,targetTree) {
  if(donorTree.truncated||targetTree.truncated) throw new Error("Incomplete tree");
  const key=p=>p.match(/(?:^|\/)src\/(main|test)\/(java|resources)\/(.+)$/)?.slice(1).join("/");
  const index=new Map();
  for(const e of targetTree.tree) { if(e.type!=="blob")continue;const k=key(e.path);if(!k)continue;if(!index.has(k))index.set(k,[]);index.get(k).push(e); }
  return donorTree.tree.filter(e=>e.type==="blob"&&e.path.startsWith("Project-Burrow/src/")&&key(e.path)).sort((a,b)=>a.path<b.path?-1:a.path>b.path?1:0).map(e=>{
    const candidates=(index.get(key(e.path))||[]).map(x=>({path:x.path,sha:x.sha,identical:x.sha===e.sha})).sort((a,b)=>a.path<b.path?-1:a.path>b.path?1:0);
    return {donor:e.path,sha:e.sha,classification:candidates.length===0?"NO_PATH_MATCH":candidates.length>1?"MULTIPLE_CANDIDATES":candidates[0].identical?"IDENTICAL_BLOB":"DIFFERENT_BLOB",candidates};
  });
}
function selfTest(){
 const d={tree:[{type:"blob",path:"Project-Burrow/src/main/java/a/A.java",sha:"x"},{type:"blob",path:"Project-Burrow/src/main/java/a/B.java",sha:"y"},{type:"blob",path:"Project-Burrow/src/main/java/a/C.java",sha:"z"},{type:"blob",path:"Project-Burrow/src/test/java/a/T.java",sha:"t"},{type:"blob",path:"docs/src/main/java/a/A.java",sha:"x"}]};
 const t={tree:[{type:"blob",path:"playtest/combat/src/main/java/a/A.java",sha:"x"},{type:"blob",path:"src/main/java/a/B.java",sha:"other"},{type:"blob",path:"one/src/test/java/a/T.java",sha:"t"},{type:"blob",path:"two/src/test/java/a/T.java",sha:"other"},{type:"blob",path:"src/main/java/a/C.java",sha:"no"}].filter(e=>!e.path.endsWith("C.java"))};
 const actual=inventory(d,t).map(x=>x.classification);
 if(JSON.stringify(actual)!==JSON.stringify(["IDENTICAL_BLOB","DIFFERENT_BLOB","NO_PATH_MATCH","MULTIPLE_CANDIDATES"]))throw Error("classification regression");
 let refused=false;try{inventory({...d,truncated:true},t)}catch(e){refused=true}if(!refused)throw Error("truncation regression");
 return "5 checks passed (four classifications and truncated input refusal)";
}
function tree(repo,commit) {
  const sha=execFileSync("git",["-C",repo,"rev-parse","--verify",commit+"^{commit}"],{encoding:"utf8"}).trim();
  const output=execFileSync("git",["-C",repo,"ls-tree","-r","-z","--full-tree",sha],{encoding:"utf8",maxBuffer:64*1024*1024});
  return {sha,tree:output.split("\0").filter(Boolean).map(entry=>{const i=entry.indexOf("\t");const [mode,type,sha]=entry.slice(0,i).split(" ");return {mode,type,sha,path:entry.slice(i+1)};})};
}
const args=process.argv.slice(2);
if(args.length===1&&args[0]==="--self-test"){console.log(selfTest());}
else {
 if(args.length!==4){console.error("Usage: node tools/parity-inventory.mjs BURROW_REPO BURROW_SHA RACCOON_REPO RACCOON_SHA");process.exit(2);}
 const d=tree(args[0],args[1]),t=tree(args[2],args[3]),rows=inventory(d,t),counts={};
 for(const row of rows)counts[row.classification]=(counts[row.classification]||0)+1;
 console.log(JSON.stringify({donorCommit:d.sha,targetCommit:t.sha,limitations:"Source candidates only; no runtime, wiring, coverage or acceptance claims. Renamed/repackaged sources require manual mapping.",counts,rows},null,2));
}
