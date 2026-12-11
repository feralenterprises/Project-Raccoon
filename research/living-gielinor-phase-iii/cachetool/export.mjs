import { RSCache, IndexType } from "osrscachereader";
import fs from "fs";
const cache = new RSCache("./root/cache/");
await cache.onload;
const out = (process.env.LAB_ASSETS || "lab-assets") + "/meshes/";
const models = process.argv.slice(2).map(Number);
function arr(a, n, d) { return a ? Array.from(a).slice(0, n) : null; }
for (const id of models) {
  try {
    const m = await cache.getDef(IndexType.MODELS, id);
    const n = m.vertexCount, f = m.faceCount;
    const j = { id, x: arr(m.vertexPositionsX, n), y: arr(m.vertexPositionsY, n), z: arr(m.vertexPositionsZ, n),
      a: arr(m.faceVertexIndices1, f), b: arr(m.faceVertexIndices2, f), c: arr(m.faceVertexIndices3, f),
      colors: arr(m.faceColors, f), types: arr(m.faceRenderTypes, f), alpha: arr(m.faceAlphas, f), tex: arr(m.faceTextures, f), prio: arr(m.faceRenderPriorities, f) };
    fs.writeFileSync(out + id + ".json", JSON.stringify(j));
    console.log("model", id, n, f, "tex", j.tex ? j.tex.filter(t => t != -1).length : 0, "alpha", j.alpha ? j.alpha.filter(t => t != 0).length : 0);
  } catch (e) { console.log("model", id, "FAIL", e.message); }
}
// Zulrah idle frames
try {
  const m = await cache.getDef(IndexType.MODELS, 14408);
  const an = await m.loadAnimation(cache, 5070, false);
  an.vertexData.forEach((verts, i) => fs.writeFileSync(out + `14408_5070_${i}.json`, JSON.stringify({ frame: i, v: verts })));
  console.log("frames", an.vertexData.length, "lengths", an.lengths);
} catch (e) { console.log("anim FAIL", e.message); }
cache.close();
