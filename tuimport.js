/* © 2026 유종호 (용인대 정도 태권도 2관). All rights reserved.
   12/31 수련비 엑셀 가져오기 — 읽고 따지는 부분만. 저장은 하지 않아요.
   한 줄 = 한 아이. 같은 이름이 둘이면 절대 합치지 않고 「누구 줄인지」 물어봐요. */
import { noteMonths, vague, NEG } from './cert.js?v=4';

const PAYW = /완료|결제|납부|납입|입금|완납|선납|이체/, REST = /퇴관|퇴원|휴관|휴원|이사|1관으로|무료|면제/, DED = /독감|감기|병결|여행|결석|차감|골절|수술|입원|부상/;
const p2 = n => String(n).padStart(2, '0'), nm = t => String(t || '').replace(/\s+/g, ''), prev = m => { let [y, q] = m.split('-').map(Number); if (--q < 1){ q = 12; y--; } return `${y}-${p2(q)}`; };

/* 시트에서 표 찾기 → [{sheet, month, a, i, h, ni, ws}] */
export function readTables(XLSX, wb, sheetMonths){
  const sm = sheetMonths(wb.SheetNames), out = [], dup = [];
  wb.SheetNames.forEach((n, k) => { const month = sm[k]; if (!month) return;
    const a = XLSX.utils.sheet_to_json(wb.Sheets[n], { header: 1, defval: '' });
    for (let i = 0; i < Math.min(a.length, 15); i++){ const h = a[i].map(x => String(x).replace(/\s+/g, '')), ni = h.findIndex(x => /^(관원명|이름|성명|원생명?|수련생)$/.test(x));
      if (ni >= 0 && h.some(x => /납입|납부|입금|카\/?계/.test(x))){ if (out.some(t => t.month === month)) dup.push({ sheet: n, month }); else out.push({ sheet: n, month, a, i, h, ni, ws: wb.Sheets[n] }); break; } } });
  return { tables: out.sort((x, y) => x.month.localeCompare(y.month)), dup };
}

/* 한 시트의 줄들을 읽기만 (아직 누구인지는 안 정함) */
export function readRows(XLSX, t, H){
  const { a, i, h, ni, ws, month: mm } = t, col = re => h.findIndex(x => re.test(x));
  const ci = { days: col(/수업일수|횟수/), wd: col(/수업요일|^요일/), paid: col(/납입일|납부일|입금일|결제일/), method: col(/카\/?계|결제방법|방법|수단/), amount: col(/납입비|납입액|납부액|입금액|^금액/), note: col(/비고/) };
  const rg = ws && ws['!ref'] ? XLSX.utils.decode_range(ws['!ref']) : { s: { r: 0, c: 0 } };
  const fillAt = (ri, c) => { if (c < 0 || !ws) return ''; const cell = ws[XLSX.utils.encode_cell({ r: rg.s.r + ri, c: rg.s.c + c })], f = cell && cell.s && (cell.s.fgColor || (cell.s.fill && cell.s.fill.fgColor)); return f && f.rgb ? String(f.rgb).slice(-6).toUpperCase() : ''; };
  const isRed = x => { if (!x) return false; const r = parseInt(x.slice(0, 2), 16), g = parseInt(x.slice(2, 4), 16), b = parseInt(x.slice(4, 6), 16); return r >= 200 && r - g >= 30 && b >= g - 30 && b <= r + 5; };
  const out = [];
  a.slice(i + 1).forEach((r, k) => { const ri = i + 1 + k, name = String(r[ni] || '').trim(); if (!name || /^(합계|총.*|계|\d+)$/.test(name)) return;
    const dv = ci.paid >= 0 ? r[ci.paid] : '', pv = ci.amount >= 0 ? r[ci.amount] : '', cv = ci.method >= 0 ? r[ci.method] : '', hv = ci.note >= 0 ? String(r[ci.note] || '').trim() : '';
    const ds = String(dv).trim(); let date = '';
    if (typeof dv === 'number' && dv > 30000 && dv < 60000) date = H.normPayDate(dv, mm);
    else if (typeof dv === 'string' && (/^\d{2,4}[.\-/년]\s*\d{1,2}[.\-/월]\s*\d{1,2}\s*일?\.?$/.test(ds) || /^\d{1,2}\s*[월./]\s*\d{1,2}\s*일?$/.test(ds))) date = H.normPayDate(ds.replace(/\s+/g, ''), mm);
    if (date && !/^20\d\d-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/.test(date)) date = '';
    const dTxt = !date && ds ? ds : '', amt = typeof pv === 'number' && pv > 0 ? Math.round(pv) : (typeof pv === 'string' && /^\s*[\d,]{4,}\s*원?\s*$/.test(pv) ? +pv.replace(/\D/g, '') : null);
    const pTxt = amt == null && String(pv).trim() && +pv !== 0 ? String(pv).trim() : '', ctx = String(cv).trim(), meth = H.METHOD_MAP[ctx] || '', cTxt = ctx && !meth ? ctx : '';
    const fill = fillAt(ri, ni);
    out.push({ mm, line: rg.s.r + ri + 1, name, bare: nm(name.replace(/\(.*?\)/g, '')), tag: (name.match(/\((.*?)\)/) || [])[1] || '', date, dTxt, amt, pTxt, meth, cTxt, hv, fill, red: [ni, 0, ci.paid, ci.method, ci.amount].some(c => isRed(fillAt(ri, c))), fillRed: isRed(fill), blank: !ds && !String(pv).trim(), wk: ci.days >= 0 ? String(r[ci.days] || '').trim() : '', wd: ci.wd >= 0 ? String(r[ci.wd] || '').trim() : '' }); });
  return out;
}

/* 이름 → 원생. 확실할 때만 id, 아니면 ask */
function who(r, sameN, H, picks){
  const w = who0(r, sameN, H, picks); if (!w.id || w.picked) return w;
  const s = H.students.find(k => k.id === w.id), had = Object.keys(H.rowOf(r.mm, s.id) || {}).length > 0, tagAge = r.tag && r.mm.slice(0, 4) === H.now.slice(0, 4) ? H.ageOf(r.tag) : 0;
  // 입관 달은 프로그램을 쓰기 시작한 달로 적힌 아이가 많아요. 그 달 수련비 기록이 이미 있으면 다니던 아이로 봐요
  const bad = !had && s.joinedMonth && s.joinedMonth > r.mm ? `입관은 ${s.joinedMonth}이에요` : !had && s.status === 'LEFT' && s.leftMonth && s.leftMonth < r.mm ? `${s.leftMonth}에 퇴관했어요` : tagAge && H.ageKey(s) && H.ageKey(s) !== tagAge ? `학년이 달라요 (엑셀 ${r.tag})` : '';
  return bad ? { ask: [s.id], bad } : w;
}
function who0(r, sameN, H, picks){
  const c = H.students.filter(s => nm(s.name) === r.bare); if (!c.length) return { miss: true };
  const pk = picks[`${r.mm}#${r.line}`];   // 고른 것은 그 달 그 줄에만
  if (pk === 'none') return { none: true }; if (pk && c.some(s => s.id === pk)) return { id: pk, picked: true };
  if (c.length === 1 && sameN.length === 1) return { id: c[0].id };
  let v = c; if (r.tag){ const g = c.filter(s => H.gradeOf(s) === r.tag || s.grade === r.tag || (H.ageOf(r.tag) && H.ageKey(s) === H.ageOf(r.tag))); if (g.length === 1 && sameN.filter(x => x.tag === r.tag).length === 1) return { id: g[0].id }; if (g.length) v = g; }
  if (sameN.length === 1){ const live = v.filter(s => !(s.status === 'LEFT' && (!s.leftMonth || s.leftMonth < r.mm)) && !(s.joinedMonth && s.joinedMonth > r.mm)); if (live.length === 1) return { id: live[0].id }; }
  return { ask: v.map(s => s.id) };
}

/* 계획 세우기. 돌려주는 값: months[달].rows[id] = 적을 내용 · ask · miss · left(지난달 날짜 남은 줄) · tot */
export function planImport({ XLSX, tables, useMonths, over, picks = {}, H }){
  const all = {}, use = tables.filter(t => useMonths.has(t.month)); tables.forEach(t => { if (useMonths.has(t.month) || use.some(u => prev(u.month) === t.month)) all[t.month] = readRows(XLSX, t, H); });
  // 분홍색인데 돈을 낸 달이 있는 아이는 분홍이 형제 표시라 휴관으로 보지 않아요
  const pinkPaid = new Set(); tables.forEach(t => (all[t.month] || readRows(XLSX, t, H)).forEach(r => { if (r.red && (r.amt || r.date)) pinkPaid.add(r.bare); }));
  const recs = {}, extra = {}, ask = new Map(), miss = new Map(), left = [], twice = [], odd = [], pink = [], tot = {}, wkSet = {}, demo = new Set(), notDemo = new Set();
  const addX = (mm, id, o) => { const e = ((extra[mm] = extra[mm] || {})[id] = extra[mm][id] || { notes: [] }); if (o.note) e.notes.push(o.note); if (o.paid && !e.paid) e.paid = o.paid; };
  const famRoot0 = new Map(); H.fams.forEach((g, i) => g.forEach(k => famRoot0.set(k.id, 'f' + i)));
  for (const t of use){
    const mm = t.month, L = all[mm], R = recs[mm] = {}, before = all[prev(mm)] || null, order = [], T = tot[mm] = { rows: L.length, put: 0, odd: 0, miss: 0, ask: 0, none: 0, amt: 0, amtPut: 0, amtOut: 0 };
    for (const r of L){ T.amt += r.amt || 0;
      const same = L.filter(x => x.bare === r.bare), w = who(r, same, H, picks), key = `${mm}#${r.line}`, text = [r.hv, r.dTxt, r.pTxt, r.cTxt].filter(Boolean).join(' ');
      if (!w.id){ T.amtOut += r.amt || 0; if (w.miss){ T.miss++; miss.set(r.name, [...(miss.get(r.name) || []), mm]); } else if (w.none) T.none++;
        else T.ask++; }
      if (w.ask || picks[key]) ask.set(key, { key, mm, line: r.line, name: r.name, tag: r.tag, nth: same.indexOf(r) + 1, of: same.length, bad: w.bad || '', pick: picks[key] || '', c: H.students.filter(s => nm(s.name) === r.bare).map(s => s.id), date: r.date, amt: r.amt, text, wk: r.wk, wd: r.wd });
      if (!w.id) continue;
      const id = w.id; if (R[id]){ twice.push({ mm, name: r.name, line: r.line }); T.ask++; T.amtOut += r.amt || 0; continue; }   // 한 아이에게 두 줄이 가면 두 번째 줄은 안 넣어요
      let st = 'unpaid', pd = r.date, am = r.amt, old = false;
      const word = (r.dTxt && !/^[xX×]$/.test(r.dTxt)) || (r.pTxt && !/^[xX×]$/.test(r.pTxt)) || /^완/.test(r.cTxt) || PAYW.test(r.hv) || /\d{1,2}월?까지/.test(r.hv);
      // 지난달 시트를 복사하고 날짜를 안 지운 줄: 날짜만 있고 금액 · 완료 글이 없고, 그 날짜가 지난달 이전이고, 지난달 시트에도 같은 날짜
      if (r.date && !r.amt && !word && r.date < `${mm}-01`){ const b = before && before.filter(x => x.bare === r.bare && x.date === r.date); if (!before || b.length) old = true; }
      // 「미납」인데 날짜나 금액도 있는 줄: 어느 쪽이 맞는지 몰라서 넣지 않아요
      if (NEG.test(text) && (r.date || r.amt)){ odd.push({ mm, line: r.line, name: r.name, why: `「${text}」인데 ${[r.date, r.amt ? r.amt.toLocaleString('ko-KR') + '원' : ''].filter(Boolean).join(' ')}도 적혀 있어요` }); T.odd++; T.amtOut += r.amt || 0; continue; }
      if (r.amt && (REST.test(text) || /환불|취소/.test(text))){ odd.push({ mm, line: r.line, name: r.name, why: `「${text}」인데 ${r.amt.toLocaleString('ko-KR')}원도 적혀 있어요` }); T.odd++; T.amtOut += r.amt; continue; }
      if (old){ left.push({ mm, id, name: r.name, date: r.date, line: r.line }); pd = ''; if (REST.test(text)) st = 'skip'; }
      else if (r.date || r.amt) st = 'paid';
      else if (NEG.test(text)) st = 'unpaid';
      else if (/부터\s*계산/.test(text)) st = 'skip';
      else if (REST.test(text)) st = 'skip';
      else if (word) st = 'paid';
      const nx = !pd && r.hv.match(/(\d{1,2})\s*월\s*(\d{1,2})\s*일[^\d]*([\d,]{5,})/); if (nx && st === 'unpaid' && !old){ st = 'paid'; pd = H.normPayDate(`${nx[1]}/${nx[2]}`, mm); am = +nx[3].replace(/\D/g, ''); }
      let hold = false; if (st === 'unpaid' && !old && r.red && (/형제|남매|자매/.test(text) || pinkPaid.has(r.bare))) pink.push({ mm, id, line: r.line, name: r.name }); else if (st === 'unpaid' && !old && r.red){ st = 'skip'; hold = true; }
      if (t === use[use.length - 1]) (r.fill === 'A5A5A5' ? demo : notDemo).add(id);
      order.push({ id, fill: r.fill && !/^(FFFFFF|A5A5A5)$/.test(r.fill) && !r.fillRed ? r.fill : '', blank: r.blank, neg: NEG.test(text), line: r.line, name: r.name });
      const note = [hold ? '휴관 (엑셀에 빨간색 칠)' : '', r.hv, r.dTxt && r.dTxt !== r.hv ? `납입일 칸: ${r.dTxt}` : '', r.pTxt && r.pTxt !== r.hv ? `납입비 칸: ${r.pTxt}` : '', r.cTxt ? `카/계 칸: ${r.cTxt}` : '', st === 'paid' && !pd && r.amt ? '납입일 칸 빈칸' : ''].filter(Boolean).join(' · ');
      R[id] = { st, paid: st === 'paid' ? (pd || `${mm}-01`) : '', method: r.meth, amount: st === 'paid' ? am : null, note, name: r.name, line: r.line, hold }; T.put++; T.amtPut += r.amt || 0; if (st === 'paid' && r.amt && am !== r.amt) throw new Error('금액이 바뀌었어요: ' + r.name); wkSet[id] = r;
      if (!NEG.test(text) && st === 'paid' && !DED.test(text) && !vague(text)) noteMonths(text, mm).forEach(x => { if (x !== mm) addX(x, id, { paid: pd || `${mm}-01`, note: `${+mm.slice(5)}월 시트에 「${text}」` }); });
      if (H.noteDed(r.hv)){ const dm = r.hv.replace(/\s+/g, '').match(/(\d{1,2})월에?차감/); if (dm && +dm[1] >= 1 && +dm[1] <= 12){ const mo = +dm[1], tgt = `${mo < +mm.slice(5) - 6 ? +mm.slice(0, 4) + 1 : +mm.slice(0, 4)}-${p2(mo)}`; if (tgt !== mm) addX(tgt, id, { note: `[차감 대상] ${+mm.slice(5)}월 비고: ${r.hv}` }); } }
    }
    // 형제는 원생 명단의 형제만. 같은 색 이웃 줄은 형제로 정하지 않고 알려만 줘요
    const fr = famRoot0; order.forEach((o, x) => { const q = order[x - 1]; if (!q || !o.fill || q.fill !== o.fill || o.line - q.line !== 1 || (fr.has(o.id) && fr.get(o.id) === fr.get(q.id))) return; const a = R[o.id], b = R[q.id]; if ((o.blank && !o.neg && a.st === 'unpaid' && b.st === 'paid') || (q.blank && !q.neg && b.st === 'unpaid' && a.st === 'paid')) odd.push({ mm, line: o.line, name: `${q.name} · ${o.name}`, why: '같은 색이라 형제 같은데 원생 명단에는 형제가 아니에요. 빈칸인 아이는 냄으로 안 넣었어요' }); });
    order.forEach(o => { const rc = R[o.id]; if (!(rc.st === 'unpaid' || rc.hold) || !o.blank || o.neg) return; const f = fr.get(o.id); if (!f) return;
      const payer = order.find(q => q !== o && fr.get(q.id) === f && R[q.id].st === 'paid' && R[q.id].amount !== 0); if (payer && rc.hold && !(R[payer.id].amount >= 250000)) return;   // 휴관 색이면 형제가 둘 치를 냈을 때만 같이 낸 걸로
      if (payer){ if (rc.hold) rc.note = rc.note.replace(/휴관 \(엑셀에 빨간색 칠\)( · )?/, ''); rc.st = 'paid'; rc.paid = R[payer.id].paid; rc.amount = 0; rc.sib = payer.id; rc.note = [rc.note, `형제 같이 납부 (${R[payer.id].name} 줄)`].filter(Boolean).join(' · '); } });
  }
  pink.forEach(p => { if (recs[p.mm][p.id].st === 'unpaid') odd.push({ mm: p.mm, line: p.line, name: p.name, why: '분홍색(휴관 색)인데 형제 표시로도 쓰여서 휴관인지 미납인지 알 수 없어요. 미납으로 남겨 뒀어요' }); });
  // 지금 저장된 것과 견주기
  const months = {}, diff = [];
  [...new Set([...Object.keys(recs), ...Object.keys(extra)])].sort().forEach(mm => { const R = recs[mm] || {}, E = extra[mm] || {}, rows = {};
    new Set([...Object.keys(R), ...Object.keys(E)]).forEach(id => { const r = R[id], e = E[id], cur = H.rowOf(mm, id), o = {}; let note = r ? r.note : '';
      if (e && e.notes.length){ const body = t => t.replace(/^\[차감 대상\] \d+월 비고: /, ''), ded = e.notes.filter(t => /^\[차감 대상\]/.test(t) && !(note || '').includes(body(t))), oth = e.notes.filter(t => !/^\[차감 대상\]/.test(t)).slice(-1); note = [...ded, note, ...oth].filter(Boolean).join(' · '); }
      const by = r && r.st === 'paid' ? r : (e && e.paid ? { paid: e.paid, amount: 0, method: '' } : null);
      if (over && r){ o.paid = by ? by.paid : null; o.amount = by && by.amount != null ? by.amount : null; o.method = (by && by.method) || r.method || null; o.note = note || null; o.skip = r.st === 'skip' ? true : null; }
      else { if (by && !cur.paid){ o.paid = by.paid; if (by.amount != null && cur.amount == null) o.amount = by.amount; if (by.method && !cur.method) o.method = by.method; }
        // 납입일만 있고 금액이 비어 있던 칸은 날짜가 같을 때 금액을 채워요
        if (r && r.st === 'paid' && r.amount > 0 && cur.paid && cur.amount == null && cur.paid === r.paid) o.amount = r.amount;
        if (r && r.method && !cur.method && !o.method) o.method = r.method;
        if (note && !String(cur.note || '').includes(note)) o.note = [note, cur.note].filter(Boolean).join(' · ');
        if (r && r.st === 'skip' && !cur.skip && !cur.paid) o.skip = true; }
      if (r) o.inSheet = true;
      const ch = Object.keys(o).filter(k => (o[k] ?? null) !== (cur[k] ?? null) && !(k === 'inSheet'));
      // 비어 있는 칸만 채우기: 이미 있는 기록이 엑셀과 다르면 알려만 줘요
      const af = 'amount' in o ? o.amount : cur.amount, clash = r && r.st === 'paid' && r.amount > 0 && (af == null || +af !== r.amount) ? { now: af == null ? null : +af, xls: r.amount } : null; if (r && r.st === 'paid' && r.amount > 0){ const T = tot[mm]; T.after = (T.after || 0) + (+af || 0); T.want = (T.want || 0) + r.amount; }
      if (ch.length || (o.inSheet && !cur.inSheet)) rows[id] = o; if (ch.length || clash) diff.push({ mm, id, cur, o, ch, clash, line: r && r.line }); });
    months[mm] = { rows, listed: !!recs[mm] }; });
  // 마지막 검산: 시트 금액 합계 = 넣을 금액 + 못 넣은 금액, 한 아이 한 줄
  for (const mm in tot){ const T = tot[mm]; if (T.rows !== T.put + T.miss + T.ask + T.none + T.odd) throw new Error(`${mm} 줄 수가 안 맞아요`); if (T.amt !== T.amtPut + T.amtOut) throw new Error(`${mm} 금액 합계가 안 맞아요`); }
  return { months, diff, recs, asks: [...ask.values()], ask: [...ask.values()].filter(a => !a.pick), odd, miss, left, twice, tot, wkSet, demo: [...demo].filter(i => !notDemo.has(i)) };
}
