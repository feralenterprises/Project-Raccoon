import { RSCache, IndexType, ConfigType } from "osrscachereader";
const cache = new RSCache("./root/cache/");
await cache.onload;
const z = await cache.getNPC(2042);
console.log("npc", z.name, z.models, "stand", z.standingAnimation, "size", z.size, "ambient", z.ambient, z.contrast, "recolor", z.recolorToFind, z.recolorToReplace);
for (const id of [2043, 2044]) { const n = await cache.getNPC(id); console.log("npc", id, n.name, n.models, n.standingAnimation); }
const p = await cache.getObject(11698); console.log("obj 11698", p.name, p.objectModels, p.objectTypes);
const objs = await cache.getAllDefs(IndexType.CONFIGS, ConfigType.OBJECT);
const re = /swamp|reed|zul|shrine|bulrush|lily|marsh|mangrove|pillar|mushroom|toadstool|dead tree|snakeskin|ruin|cattail|willow/i;
const hits = objs.filter(o => o && o.name && re.test(o.name) && o.objectModels && o.objectModels.length);
const seen = new Set();
for (const o of hits) { const k = o.name + "|" + o.objectModels.join(","); if (seen.has(k)) continue; seen.add(k); console.log(o.id, JSON.stringify(o.name), o.objectModels.join(","), o.sizeX + "x" + o.sizeY); }
cache.close();
