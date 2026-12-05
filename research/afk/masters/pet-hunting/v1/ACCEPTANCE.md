# Independent reference acceptance
Executed JS in compilation: six probability vectors (five conditional skilling scenarios and one fixed CG); absolute tolerance 1e-10 against pinned expected values, three crossover predecessor/threshold comparisons; all pass. Ten unique method keys with native gate closed and verified hourly rate null. These are fixture checks, not implementation or native tests. Reproduce with node or equivalent JS:
```js
const k = require('./KNOWLEDGE.json');
const p = (d,n) => -Math.expm1(n*Math.log1p(-1/d));
for (const s of k.scenarios) if (Math.abs(p(s.d,s.n)-s.expected)>1e-10) throw Error(s.name);
for (const {dA,nA,dB,minN} of k.crossoverFixtures)
  if (!(p(dB,minN-1)<p(dA,nA)&&p(dB,minN)>=p(dA,nA))) throw Error('crossover');
if(new Set(k.records.map(x=>x.key)).size!==k.records.length ||
 k.records.some(x=>x.verifiedRollsPerHour!==null||!['NATIVE_PENDING','NO_WITNESS'].includes(x.gate))) throw Error('gate');
```
Independent follow-up: use AFK081 Decimal reference code, not only same-formula JS. Fixed rate median/P90 CG D800: 555/1841 eligible completions, at deterministic six/hour 92.5/306.8333 h; mean 133.3333 h, not deadline. Mixed 50 regular D2000 and 50 corrupted D800 = 8.38226753%; no double-counted clear. Willow at60 300 successes D287786 = 0.10418999%; illustrative, not throughput evidence. 100000 @800 has positive survival; no literal guaranteed 100%. Long.MAX_VALUE+1 must not wrap. Zero exposure mathematical 0; missing history and no verified rolls remain unavailable. Unknown contribution cannot be turned into personal odds. Level/XP cap and unsupported formulas held.

| Account preference | Expected |
|---|---|
| Early Ironman Thieving27, both stalls available; chance/time | Fruit 877 conditional successes => 0.70823177%; seed requires 255 to match, actual sustained count unknown. No definitive fastest. At25 seed blocked; unknown access unknown. |
| Early Ironman useful training/low cost | Fruit profile 24994.5 base XP/h vs seed theoretical ceiling 15000 in selected profile; no actual total GP comparison, baskets optional basic access but needed for estimate. |
| Mid Ironman Thieving50 with Varlamore unlocked | Wealthy citizen 570 conditional successes, 0.22244284%; lower-interaction qualitative only, no measured attention rank. |
| Advanced Main Thieving95, medium Ardougne diary | Knight 2846 conditional successes, 1.11058583%; seed crossover 381, not a measured rate. Diary absent invalidates high-rate assumption not basic access. |
| Advanced Ironman Fishing99, proper tools/bait/quest/route | Karambwan 900 high-end => 0.53302094%; angler 150 high-end => 0.19672512%; crossover 408. Bait time excluded, no universal winner; useful food requires Cooking. No barrel or fairy-ring banking invalidates selected profile. |
| Passive goal | Eligible training incidental pet benefit, no guarantee; no cross-skill XP score. Unknown throughput prevents hourly rank. |
| Negative | F2P, inaccessible location, missing supplies, unread account/level, unsupported axe, ambiguous observation, wrong scope, obtained target, stale rates; no ready-now recommendation or counted rolls. |

Native and Java tests proposed, unrun: actual successful action vs failed attempt, duplicate event, bank withdrawal, replacement nest, mixed fish/item yields, level change, logout/hop/scope mismatch, unknown unlock, old version historical batch, blocked method with prior measured rate. Ensure actual UI still uses existing routes and boss odds and reports unavailable when evidence absent. Preserve independent gate and source rights. No native signed-in session, current exact Wiki revisions, Java11 build, CI, independent reviewer or distribution clearance in this pass.