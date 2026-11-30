# AFK candidate review inbox
All candidate receipts live at research/afk/results/AFK-NNN.md on this branch. Initial inbox empty.
 
Each receipt must identify task ID/PAR, canonical and donor pins, inspected source locations, actual findings, proposed patch or handoff, test vectors, commands actually run/results, limitations, dependencies and recommended reviewer. Do not store private account data or logs. Code candidates are text diffs only; this branch is never a playtest or production branch.
 
Independent reviewer must compare with latest canonical and current active work, reproduce relevant findings, review and run actual tests/CI where applicable, and record VERIFIED, REJECTED or DELIVERED with links in afk/queue. Native acceptance is distinct. Rejected items go to afk/escalations with a precise blocker; preserve original receipt. No automatic promotion.
