// Project-owned synthetic reference only. Inputs marked admitted stand for future independently qualified witnesses, not game events.
function evaluate(events) {
 let laps=0,xp=0,chests=0,treasure=0, pending=[], seen=new Set(), used=new Set();
 for(const e of events) {
   if(e.type==="reset" || e.type==="exit") {pending=[];continue;}
   if(e.course!=="raeun" || seen.has(e.scope+"/"+e.id))continue;
   seen.add(e.scope+"/"+e.id);
   if(e.type==="xp" && e.admitted && e.skill==="Agility" && e.delta>0)xp+=e.delta;
   if(e.type==="mainChest" && e.admitted){chests++;treasure+=e.rewards?.[35033]||0;}
   if((e.type==="finish"&&e.admitted)||(e.type==="xp"&&e.admitted&&e.skill==="Agility"&&e.delta>0)||(e.type==="lapMessage"&&["GAME","SPAM"].includes(e.channel)&&Number.isInteger(e.durationCs)&&e.durationCs>0))pending.push(e);
   for(const f of pending.filter(p=>p.type==="finish"&&!used.has(p.scope+"/"+p.id))){
      const match=t=>pending.find(p=>p.type===t&&p.scope===f.scope&&!used.has(p.scope+"/"+p.id)&&Math.abs(p.tick-f.tick)<=2);
      const m=match("lapMessage"),x=match("xp");
      if(m&&x){laps++;for(const p of [f,m,x])used.add(p.scope+"/"+p.id);}
   }
   pending=pending.filter(p=>p.tick>=e.tick-2&&!used.has(p.scope+"/"+p.id));
 }
 return {laps,xp,chests,treasure};
}
const {cases}=require('./FIXTURES.json');
for (const c of cases) {const actual=evaluate(c.events);if(JSON.stringify(actual)!==JSON.stringify(c.expected)) throw Error(c.name+': '+JSON.stringify(actual));}
console.log(cases.length+' synthetic reference cases passed');
