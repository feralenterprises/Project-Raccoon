import { RSCache, IndexType } from "osrscachereader";
import fs from "fs";
const cache = new RSCache("./root/cache/");
await cache.onload;
const ids = Object.keys(cache.getIndex(IndexType.SPRITES).archives).map(Number).sort((a, b) => a - b);
const out = fs.openSync("sprites.bin", "w");
let n = 0;
for (const id of ids) {
  let f; try { f = await cache.getFile(IndexType.SPRITES.id, id); } catch (e) { continue; }
  const d = f && f.def; if (!d || !d.sprites || !d.sprites.length) continue;
  for (let fr = 0; fr < Math.min(d.sprites.length, 64); fr++) {
    const s = d.sprites[fr]; const w = s.width, h = s.height; if (!w || !h || w * h > 512 * 512) continue;
    const hdr = Buffer.alloc(14); hdr.writeInt32BE(id, 0); hdr.writeUInt16BE(fr, 4); hdr.writeUInt16BE(d.sprites.length, 6); hdr.writeUInt16BE(w, 8); hdr.writeUInt16BE(h, 10); hdr.writeUInt16BE(0, 12);
    const px = Buffer.alloc(w * h * 4);
    for (let i = 0; i < w * h; i++) { const p = s.pixels[i] | 0; px.writeInt32BE(p, i * 4); }
    fs.writeSync(out, hdr); fs.writeSync(out, px); n++;
  }
}
fs.closeSync(out); console.log("sprites", ids.length, "frames written", n); cache.close();
