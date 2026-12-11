import { RSCache, IndexType } from "osrscachereader";
import fs from "fs";
const cache = new RSCache("./root/cache/");
await cache.onload;
const ids = process.argv.slice(2).map(Number); const out = {};
for (const id of ids) {
  const d = await cache.getItem(id);
  out[id] = { name: d.name, model: d.inventoryModel, zoom: d.zoom2d, xan: d.xan2d, yan: d.yan2d, zan: d.zan2d || 0, xo: d.xOffset2d || 0, yo: d.yOffset2d || 0,
    find: d.colorFind || d.recolorToFind || [], replace: d.colorReplace || d.recolorToReplace || [] };
  console.log(id, JSON.stringify(out[id]));
}
fs.writeFileSync((process.env.LAB_ASSETS || "lab-assets") + "/items.json", JSON.stringify(out));
cache.close();
