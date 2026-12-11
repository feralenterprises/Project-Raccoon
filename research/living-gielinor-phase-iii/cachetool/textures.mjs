import { RSCache, IndexType } from "osrscachereader";
import fs from "fs";
const cache = new RSCache("./root/cache/");
await cache.onload;
const ids = new Set();
for (const f of fs.readdirSync((process.env.LAB_ASSETS || "lab-assets") + "/meshes")) { if (!/^\d+\.json$/.test(f)) continue; const j = JSON.parse(fs.readFileSync((process.env.LAB_ASSETS || "lab-assets") + "/meshes/" + f)); (j.tex || []).forEach(t => { if (t >= 0) ids.add(t); }); }
const out = {};
for (const t of ids) {
  try {
    const d = await cache.getDef(IndexType.TEXTURES, 0, t).catch(() => null) || (await cache.getAllDefs(IndexType.TEXTURES, 0))[t];
    const sid = d.fileIds ? d.fileIds[0] : d.spriteId;
    const sp = (await cache.getFile(IndexType.SPRITES.id, sid)).def.sprites[0];
    let r = 0, g = 0, b = 0, n = 0;
    for (const p of sp.pixels) { if (!p) continue; r += (p >> 16) & 255; g += (p >> 8) & 255; b += p & 255; n++; }
    out[t] = n ? ((Math.round(r / n) << 16) | (Math.round(g / n) << 8) | Math.round(b / n)) : 0x506040;
    console.log("tex", t, "sprite", sid, out[t].toString(16));
  } catch (e) { console.log("tex", t, "FAIL", e.message); }
}
fs.writeFileSync((process.env.LAB_ASSETS || "lab-assets") + "/textures.json", JSON.stringify(out));
cache.close();
