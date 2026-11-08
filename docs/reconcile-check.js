// 反映の照合方式を全状態探索で確かめる。2セット、編集、削除、パスの各段階、応答喪失、プロセス死、シート消失を網羅する。
// 検査: どの到達状態からも、利用者の操作と障害が止まれば、シートが端末の状態に収束する。
// 実行: node docs/reconcile-check.js [delay] [drop-tomb] [blank]
//   delay     応答を諦めた書き込みが、後のパスの間に遅れて着く
//   drop-tomb 削除印を ack で物理削除する(不採用の案)
//   blank     行を削除せず空にする(行番号が動かない。未決の案)
// 期待: 引数なしは不一致0。delay は2種類(古い内容、隣の行の消失)。設計で受け入れている。
const flag = name => process.argv.includes(name);
const DELAY = flag('delay'), KEEP_TOMB = !flag('drop-tomb'), BLANK = flag('blank');
const clone = s => JSON.parse(JSON.stringify(s));
const key = s => JSON.stringify(s);

const init = () => ({
  sets: { x: { v: 1, s: 0, del: false }, y: { v: 1, s: 0, del: false } },
  sheet: [],     // [{id, v}]。空にした行は {id: null}
  pass: null,    // 進行中のパス {pending, write}
  delayed: null, // 応答を諦めて、まだ着いていない書き込み
  budget: { edit: 1, del: 1, crash: 1, lost: 1, delayed: DELAY ? 1 : 0, gone: 1 },
});

const pendingOf = s => Object.entries(s.sets)
  .filter(([, t]) => t.v !== t.s)
  .map(([id, t]) => ({ id, v: t.v, del: t.del }));
const tombsOf = s => Object.entries(s.sets).filter(([, t]) => t.del).map(([id]) => id);

const planWrite = (pending, tombs, col) => {
  const rows = {};
  col.forEach((r, i) => { if (r.id) (rows[r.id] ??= []).push(i); });
  const over = [], del = [], app = [];
  Object.values(rows).forEach(ix => del.push(...ix.slice(1))); // 重複は先頭以外を消す
  for (const id of tombs) if (rows[id]) del.push(rows[id][0]);
  for (const p of pending) {
    const ix = rows[p.id] ?? [];
    if (p.del) continue;
    if (ix.length) over.push({ at: ix[0], id: p.id, v: p.v });
    else app.push({ id: p.id, v: p.v });
  }
  return { over, del: [...new Set(del)].sort((a, b) => b - a), app };
};
const apply = (sheet, w) => {
  for (const o of w.over) if (sheet[o.at]) sheet[o.at] = { id: o.id, v: o.v };
  for (const i of w.del) { if (BLANK) sheet[i] = { id: null }; else sheet.splice(i, 1); }
  sheet.push(...w.app.map(a => ({ ...a })));
};
const ack = (s, pending) => {
  for (const p of pending) {
    const t = s.sets[p.id];
    if (!t) continue;
    if (p.del) { if (KEEP_TOMB) t.s = t.v; else delete s.sets[p.id]; }
    else if (t.s < p.v) t.s = p.v;
  }
};
const plan = s => {
  const pending = pendingOf(s);
  const tombs = KEEP_TOMB ? tombsOf(s) : pending.filter(p => p.del).map(p => p.id);
  return { pending, write: planWrite(pending, tombs, s.sheet) };
};

const steps = s => {
  const out = [];
  const push = (name, f) => { const n = clone(s); f(n); out.push([name, n]); };
  for (const [id, t] of Object.entries(s.sets)) if (!t.del) {
    if (s.budget.edit) push(`edit ${id}`, n => { n.sets[id].v++; n.budget.edit--; });
    if (s.budget.del) push(`del ${id}`, n => { n.sets[id].v++; n.sets[id].del = true; n.budget.del--; });
  }
  if (!s.pass) {
    if (pendingOf(s).length) push('plan', n => { n.pass = plan(n); });
  } else {
    push('apply+ack', n => { apply(n.sheet, n.pass.write); ack(n, n.pass.pending); n.pass = null; });
    if (s.budget.lost) push('apply, response lost', n => { apply(n.sheet, n.pass.write); n.pass = null; n.budget.lost--; });
    push('request lost', n => { n.pass = null; });
    if (s.budget.crash) push('crash', n => { n.pass = null; n.budget.crash--; });
    if (s.budget.delayed && !s.delayed) push('delayed', n => { n.delayed = n.pass.write; n.pass = null; n.budget.delayed--; });
  }
  if (s.delayed) push('delayed arrives', n => { apply(n.sheet, n.delayed); n.delayed = null; });
  if (s.budget.gone) push('sheet gone, adopt', n => {
    n.sheet = []; n.pass = null; n.delayed = null; n.budget.gone--;
    for (const id of Object.keys(n.sets)) { if (n.sets[id].del) delete n.sets[id]; else n.sets[id].s = 0; }
  });
  return out;
};

// 利用者の操作も障害も止めて、パスだけ回す(次の保存でパスが走る場合に相当)
const settle = s0 => {
  const s = clone(s0);
  s.pass = null;
  for (let i = 0; i < 6; i++) { const p = plan(s); apply(s.sheet, p.write); ack(s, p.pending); }
  return s;
};
const check = s => {
  const e = [];
  const live = Object.entries(s.sets).filter(([, t]) => !t.del);
  for (const [id, t] of live) {
    const rows = s.sheet.filter(r => r.id === id);
    if (rows.length !== 1) e.push(`${id} has ${rows.length} rows`);
    else if (rows[0].v !== t.v) e.push(`${id} stale row`);
  }
  const ids = new Set(live.map(([id]) => id));
  for (const r of s.sheet) if (r.id && !ids.has(r.id)) e.push(`zombie ${r.id}`);
  if (Object.values(s.sets).some(t => t.v !== t.s)) e.push('still pending');
  return e;
};

const seen = new Map([[key(init()), null]]);
const q = [init()];
const bad = new Map();
while (q.length) {
  const s = q.shift();
  if (!s.delayed) {
    const e = check(settle(s));
    if (e.length) {
      const kind = e.map(x => x.replace(/\b[xy]\b/g, '_')).sort().join(', ');
      if (!bad.has(kind)) {
        const path = []; let k = key(s);
        while (seen.get(k)) { const [name, prev] = seen.get(k); path.unshift(name); k = prev; }
        bad.set(kind, path);
      }
    }
  }
  for (const [name, n] of steps(s)) {
    const k = key(n);
    if (!seen.has(k)) { seen.set(k, [name, key(s)]); q.push(n); }
  }
}
console.log(`[${process.argv.slice(2).join(' ') || 'base'}] states=${seen.size} violation-kinds=${bad.size}`);
for (const [e, p] of bad) console.log(`  ${e} <= ${p.join(' > ')}`);
