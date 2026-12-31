/* © 2026 유종호 (용인대 정도 태권도 2관). All rights reserved.
   12/31 교육비 납입증명서 — 계산 · 그리기 · PDF.
   화면과 저장소를 모르는 함수만 모아 뒀어요. 아이는 이름이 아니라 원생 번호(id)로만 다뤄요.
   도장 직인 · 사업자번호는 공개 저장소에 두지 않고 config/cert(관장 계정만 읽음)에서 받아요. */

const add = (m, n) => { let [y, q] = m.split('-').map(Number); q += n; while (q > 12){ q -= 12; y++; } while (q < 1){ q += 12; y--; } return `${y}-${String(q).padStart(2, '0')}`; };
const num = v => v == null || v === '' || isNaN(v) ? null : Math.round(+v);
const OTHER = /도복|심사비|단증|승품|승단|국기원|특강|차량비|차비|보호대|티셔츠|띠값만|시합|대회|줄넘기 ?(구매|값)|교재/;
export const NEG = /미납(?!\s*(?:결제|완료|정리))|미결제|미완료|안\s*냄|안\s*냈|못\s*냄|(?:납부|결제|납입|입금)\s*(?:을|를)?\s*안|(?<!차감\s*)안\s*함/;
export const REST = /퇴관|퇴원|휴관|휴원|무료|면제/;
/* 엑셀에 「완료」만 있어서 1일로 적어 둔 날짜인가 (진짜 1일에 낸 것과 구분) */
const fake = (r, m) => r.paid === `${m}-01` && /칸: |빈칸|시트에 「/.test(r.note || '');
/* 「9/10 입금」은 9월 10일인지 9 · 10월분인지 알 수 없어요. 이런 글로는 달을 정하지 않아요 */
export const vague = t => /(?:^|[^\d월])\d{1,2}\s*[\/.]\s*\d{1,2}(?![\d월])/.test(String(t || '').replace(/\d{2,4}[\/.]\d{1,2}[\/.]\d{1,2}/g, ''));
const MULTI = /달\s*치|개월|까지|\d\s*[,·./~-]\s*\d+\s*월|\d{1,2}\s*월\s*[,·./~-]?\s*\d{1,2}\s*월/;

/* 비고에서 몇 월분을 낸 것인지 읽기. 「8월에 완료」는 8월에 냈다는 뜻이라 8월분이 아니에요 */
export function noteMonths(txt, ym){
  const t = String(txt || '').replace(/(^|[^\d월])\d{1,2}\s*[\/.]\s*\d{1,2}(?![\d월])/g, '$1').replace(/\s+/g, ''), y = +ym.slice(0, 4), m = +ym.slice(5), out = new Set(); if (!t) return [];
  const put = v => { if (!(v >= 1 && v <= 12)) return; let yy = y; if (v < m - 6) yy++; else if (v > m + 6) yy--; out.add(`${yy}-${String(v).padStart(2, '0')}`); };
  const range = (a, b) => { let k = 0; for (let v = a; k++ < 12; v = v % 12 + 1){ put(v); if (v === b) break; } };
  // 「12월까지」 = 이 달부터 12월까지. 이미 지난 달이면(12월 시트의 「11월까지 완료」) 새로 낸 달이 아니라서 안 늘려요
  let x; const till = /(\d{1,2})월?까지/g; while ((x = till.exec(t))){ const e = +x[1]; if (!(e >= 1 && e <= 12)) continue; const n = e >= m ? e - m : m - e >= 6 ? e + 12 - m : -1; for (let k = 0; k <= n; k++) out.add(add(ym, k)); }
  // 456완료 · 789완료 처럼 붙여 쓴 달
  const glued = /(?:^|[^\d])([1-9]{3,})월?(?:결제|완료|납부|납입|입금|완납|선납)/g;
  while ((x = glued.exec(t))){ const d = [...x[1]].map(Number); if (d.every((v, i) => !i || v === d[i - 1] + 1)) d.forEach(put); }
  const list = /((?:\d{1,2}월?[,·./~-]*){2,})(분|결제|완료|납부|납입|입금|완납|선납|이체|$|[^\d일에원])/g;
  while ((x = list.exec(t))){
    const body = x[1]; if (!/월/.test(body) && !/결제|완료|납부|납입|입금|완납|선납|이체/.test(x[2])) continue;   // 「10/28」 같은 날짜는 빼요
    if (/\d{5,}/.test(body)) continue;
    const tk = body.match(/\d{1,2}|[~-]/g) || []; const ds = tk.filter(q => /\d/.test(q)); if (!ds.every(q => +q >= 1 && +q <= 12)) continue; if (ds.length < 2 && !/분|결제|완료|납부|납입|입금|완납|선납|이체/.test(x[2])) continue;
    for (let i = 0; i < tk.length; i++){ if (!/\d/.test(tk[i])) continue; if (/[~-]/.test(tk[i + 1] || '') && tk[i + 2]){ range(+tk[i], +tk[i + 2]); i += 2; } else put(+tk[i]); }
  }
  const one = /(\d{1,2})월분/g; while ((x = one.exec(t))) put(+x[1]);
  return [...out].sort();
}

/* 가족 한 집의 납부 기록을 (아이 × 달)로 나눠요.
   fam: 형제 id 목록(자기 포함) · months: 볼 달 목록 · row(m,id) · fee(m,id) · due(m,id) · on(m,id): 그 달 명단에 있나
   돌려주는 값: cells['id|달'] = { amt, lv, why, src } · pays = 낸 기록마다 나눈 몫
   lv: 'ok' 적힌 그대로 · 'split' 알아서 나눔(합계가 딱 맞음) · 'check' 관장님 확인 필요 */
export function splitFamily({ fam, months, row, fee, due, on, name }){
  const cells = {}, pays = [], K = (id, m) => id + '|' + m, ml = m => `${+m.slice(5)}월`, w = n => n.toLocaleString('ko-KR');
  const set = (id, m, o) => { const k = K(id, m); if (cells[k]) throw new Error('같은 칸에 두 번 넣으려고 했어요: ' + k); cells[k] = o; };
  for (const id of fam) for (const m of months){ const r = row(m, id) || {}, a = num(r.amount); if (a > 0) pays.push({ id, m, amt: a, date: r.paid || '', note: r.note || '', off: !!(r.skip || r.removed), ms: [...new Set([m, ...noteMonths(r.note, m)])], link: [], parts: [], left: 0 }); }
  const payAt = (id, m) => pays.find(p => p.id === id && p.m === m), real = d => /^\d{4}-\d{2}-\d{2}$/.test(d);
  const famPaid = m => fam.some(id => (row(m, id) || {}).paid);
  // 금액 없이 「냄」으로만 된 칸이 어느 돈에 들어 있는지 찾기
  const loose = [];
  for (const id of fam) for (const m of months){ if (payAt(id, m)) continue; const r = row(m, id) || {}; if (r.removed || (r.skip && !r.paid) || (!r.paid && NEG.test(r.note || ''))) continue;   // 뺀 아이 · 휴관 · 「미납」이라고 적힌 아이는 남의 돈을 나눠 받지 않아요
    const said = pays.some(p => p.id === id && p.ms.includes(m)); const cov = !r.paid && famPaid(m) && on(m, id);
    if (!r.paid && !cov && !said) continue;
    const own = noteMonths(r.note, m);
    const A = pays.filter(p => p.id === id && (p.ms.includes(m) || (real(r.paid) && r.paid === p.date && r.paid !== `${m}-01`) || own.includes(p.m)));
    const B = pays.filter(p => p.id !== id && (p.m === m || p.ms.includes(m)));
    let c = A.length ? A : B.some(p => p.m === m) ? B.filter(p => p.m === m) : B;
    if (c.length > 1 && A.length){ const d = c.filter(p => real(r.paid) && p.date === r.paid); if (d.length === 1) c = d; }
    if (c.length === 1) c[0].link.push({ id, m }); else loose.push({ id, m, n: c.length, cov });
  }
  for (const p of pays){
    const C = [{ id: p.id, m: p.m }, ...p.link], fe = C.map(c => num(fee(c.m, c.id)) || 0), du = C.map(c => num(due(c.m, c.id)) || 0), sum = a => a.reduce((x, y) => x + y, 0);
    const who = c => (c.id === p.id ? '' : name(c.id) + ' ') + ml(c.m), kids = new Set(C.map(c => c.id)).size, F0 = fe[0] || 155000;
    let v, lv = 'split', why = '', left = 0;
    const all = `${name(p.id)} ${ml(p.m)} 칸에 적힌 ${w(p.amt)}원을 ${C.length}칸(${C.map(who).join(', ')})으로 나눔`;
    if (C.length === 1){
      if (p.amt <= F0 * 1.3){ v = [p.amt]; lv = 'ok'; why = p.amt === fe[0] ? '적힌 금액 그대로' : `적힌 금액 그대로 (원비 ${w(fe[0])}원과 다름)`;
        if (p.amt < F0 * .5){ lv = 'check'; why = `적힌 금액이 원비 ${w(fe[0])}원보다 많이 적어요`; }
        else if (p.ms.length > 1 || MULTI.test(p.note)){ lv = 'check'; why = `비고에 「${p.note}」라고 적혀 있는데 금액은 한 달치예요`; } }
      else { v = [Math.min(p.amt, F0)]; left = p.amt - v[0]; lv = 'check'; why = `한 번에 ${w(p.amt)}원을 냈는데 몇 월분인지 안 적혀 있어요`; }
    }
    else if (sum(fe) === p.amt){ v = fe; why = all; }
    else if (sum(du) === p.amt && du.every(x => x > 0)){ v = du; why = all + ' (결석 차감 뺀 금액)'; }
    else if (kids === 1 && p.amt % C.length === 0 && Math.abs(p.amt / C.length - sum(fe) / C.length) <= 15000){ v = C.map(() => p.amt / C.length); lv = 'check'; why = all + `. 원비 합계 ${w(sum(fe))}원과 달라서 똑같이 나눠 봤어요. 차감한 달이 있으면 고쳐 주세요`; }
    else if (p.amt <= F0 * 1.15 && p.amt >= F0 * .7){ v = [p.amt, ...p.link.map(() => 0)]; lv = 'check'; why = `${name(p.id)} ${ml(p.m)} 칸에 한 명 한 달치(${w(p.amt)}원)만 적혀 있어요`; }
    else { lv = 'check'; const d = p.amt - sum(fe);
      if (Math.abs(d) <= C.length * 30000){ const e = Math.trunc(d / C.length / 1000) * 1000; v = fe.map(x => x + e); v[0] += p.amt - sum(v); why = `${all}. 원비 합계 ${w(sum(fe))}원과 ${w(Math.abs(d))}원 달라요`; }
      else { let rest = p.amt; v = fe.map(x => { const q = Math.min(x, rest); rest -= q; return q; }); left = rest; why = `${all}. 금액이 원비와 맞지 않아요`; } }
    if (v.some(x => x < 0)){ v = C.map((_, i) => i ? 0 : p.amt); left = 0; lv = 'check'; }
    if (OTHER.test(p.note)){ lv = 'check'; why += ` · 비고 「${p.note}」 (수련비가 아닌 돈이 섞였을 수 있어요)`; }
    const stop = x => { lv = 'check'; why += ' · ' + x; };
    if (p.off) stop('휴관 · 면제나 명단에서 뺀 달인데 금액이 있어요');
    if (REST.test(p.note)) stop(`비고에 「${p.note}」라고 적혀 있어요`);
    if (/환불|취소/.test(p.note)) stop(`비고에 「${p.note}」라고 적혀 있어요`);
    const cnt = p.note.match(/(\d+|[두세네])\s*(?:개월|달\s*치|달분)/); if (cnt && C.length > 1 && (kids > 1 || String(C.length) !== String({ 두: 2, 세: 3, 네: 4 }[cnt[1]] || cnt[1]))) stop(`비고에 「${p.note}」라고 적혀 있어서 누구 몇 월분인지 확인이 필요해요`);
    if (NEG.test(p.note)) stop(`비고에 「${p.note}」라고 적혀 있어요`);
    if (vague(p.note) && C.length > 1) stop(`비고 「${p.note}」가 날짜인지 몇 월분인지 알 수 없어요`);
    const gone = p.ms.filter(m => !C.some(c => c.id === p.id && c.m === m)); if (gone.length && C.length > 1) stop(`비고에 적힌 ${gone.map(ml).join(', ')}이 빠졌어요`);
    for (const c of p.link){ const r = row(c.m, c.id) || {}; if (r.skip || REST.test(r.note || '')) stop(`${who(c)}은 휴관 · 면제로 적혀 있어요`); if (OTHER.test(r.note || '') && !/시트에 「/.test(r.note)) stop(`${who(c)} 비고 「${r.note}」`); if (NEG.test(r.note || '')) stop(`${who(c)} 비고에 「${r.note}」`); if (real(r.paid) && real(p.date) && r.paid !== p.date && !fake(r, c.m) && !fake(row(p.m, p.id) || {}, p.m)) stop(`${who(c)} 납입일이 ${r.paid}로 달라요`); }
    if (!p.date){ lv = 'check'; why += ' · 납입일이 비어 있어요'; }
    if (sum(v) + left !== p.amt) throw new Error(`나눈 합계가 낸 돈과 달라요 (${K(p.id, p.m)})`);
    p.left = left; C.forEach((c, i) => { p.parts.push({ ...c, amt: v[i] });
      const one = i && lv === 'check' && v[i] === 0; set(c.id, c.m, { amt: v[i], lv, why: one ? why + '. 이 아이 몫이 얼마인지 적어 주세요' : why, src: K(p.id, p.m), left: i ? 0 : left }); });
  }
  loose.forEach(z => set(z.id, z.m, { amt: 0, guess: num(due(z.m, z.id)) || num(fee(z.m, z.id)) || 0, lv: 'check', src: '', why: z.n ? '어느 돈에 들어 있는지 두 곳 이상이라 못 정했어요' : z.cov ? '형제가 낸 달인데 금액이 안 적혀 있어요' : '낸 표시는 있는데 금액이 안 적혀 있어요' }));
  return { cells, pays };
}

/* 이 칸의 바탕 기록이 바뀌었는지 보는 표시. 바뀌면 예전 확인은 버리고 다시 물어요 */
export function cellPrint({ id, m, cell, row }){
  const f = r => [r.paid || '', num(r.amount) ?? '', r.note || '', r.skip ? 1 : 0].join('^'); const [si, sm] = cell && cell.src ? cell.src.split('|') : ['', ''];
  const t = f(row(m, id) || {}) + '#' + (si ? f(row(sm, si) || {}) : '') + '#' + (cell ? cell.amt + cell.lv : ''); let h = 5381; for (const c of t) h = (h * 33 ^ c.codePointAt(0)) >>> 0; return h.toString(36) + t.length;
}

/* ─── 그리기: 도장에서 쓰던 서식(A4) 그대로. 좌표 단위는 pt ─── */
const S = 2480 / 595.28, FONT = "GulimChe, '굴림체', Gulim, '굴림', 'Noto Sans KR', 'Malgun Gothic', sans-serif";
export const HL = [[29.8, 22.6, 556.2], [74.5, 22.6, 556.2], [107.9, 22.6, 556.2], [129.7, 22.6, 556.2], [151.5, 22.6, 556.2], [173.2, 116.2, 556.2], [195, 22.6, 556.2], [228.4, 22.6, 556.2], [256, 22.6, 556.2], [291.1, 22.6, 556.2], [318.7, 22.6, 556.2], [352.1, 22.6, 556.2], [373.9, 22.6, 556.2], [395.6, 22.6, 556.2], [417.4, 22.6, 556.2], [439.2, 22.6, 556.2], [461, 22.6, 556.2], [482.8, 22.6, 556.2], [504.5, 22.6, 556.2], [526.3, 22.6, 556.2], [779.3, 22.6, 556.2]];
const VL = [[22.8, 29.8, 779.3], [116.4, 107.9, 195], [156, 228.4, 318.7], [156, 352.1, 526.3], [165.1, 151.5, 195], [235.9, 107.9, 129.7], [280.7, 151.5, 173.2], [294.9, 228.4, 256], [294.9, 352.1, 526.3], [339.7, 256, 291.1], [360.1, 107.9, 129.7], [360.1, 151.5, 173.2], [399.7, 256, 291.1], [405.5, 173.2, 195], [422.5, 228.4, 256], [422.5, 352.1, 526.3], [491.4, 173.2, 195], [555.6, 29.8, 779.3]];
export function drawCert(cv, d, seal){
  cv.width = 2480; cv.height = 3508; const g = cv.getContext('2d'); g.fillStyle = '#fff'; g.fillRect(0, 0, 2480, 3508); g.setTransform(S, 0, 0, S, 0, 0);
  g.fillStyle = '#e5e5e5'; [[74.5, 107.9], [195, 228.4], [318.7, 352.1]].forEach(([a, b]) => g.fillRect(22.8, a, 532.8, b - a));
  g.strokeStyle = '#000'; g.lineWidth = .6; g.beginPath(); HL.forEach(([y, a, b]) => { g.moveTo(a, y); g.lineTo(b, y); }); VL.forEach(([x, a, b]) => { g.moveTo(x, a); g.lineTo(x, b); }); g.stroke();
  g.lineWidth = 1.4; g.strokeRect(22.8, 29.8, 532.8, 749.5);
  g.fillStyle = '#000'; g.textBaseline = 'middle';
  const tx = (t, x0, x1, y, z = 10, al = 'center', b) => { t = String(t ?? ''); if (!t) return; let f = z; do { g.font = `${b ? 'bold ' : ''}${f}px ${FONT}`; f -= .25; } while (g.measureText(t).width > x1 - x0 - 4 && f > 6); g.textAlign = al; g.fillText(t, al === 'center' ? (x0 + x1) / 2 : x0, y + .6); };
  tx(`(수강료)${d.year}년 교육비 납입 증명서`, 22.8, 555.6, 52.1, 18);
  tx('1.신청인', 22.8, 555.6, 91.2, 12); tx('2.수강학원', 22.8, 555.6, 211.7, 12); tx('3.수강료 납입금액', 22.8, 555.6, 335.4, 12);
  tx('성명', 22.8, 116.4, 118.8); tx(d.applicant, 116.4, 235.9, 118.8); tx('주민등록번호(납세번호)', 235.9, 360.1, 118.8);
  tx('주소', 22.8, 116.4, 140.6); tx('대상자(원생)', 22.8, 116.4, 173.4);
  tx('성 명', 116.4, 165.1, 162.4); tx(d.name, 165.1, 280.7, 162.4); tx('주민등록번호', 280.7, 360.1, 162.4); tx('-', 360.1, 555.6, 162.4);
  tx('주 소', 116.4, 165.1, 184.1); tx('소득자와의 관계', 405.5, 491.4, 184.1); tx(d.relation, 491.4, 555.6, 184.1);
  tx('체육관명', 22.8, 156, 242.4); tx(d.gym, 156, 294.9, 242.4); tx('사업자등록번호', 294.9, 422.5, 242.4); tx(d.biz, 422.5, 555.6, 242.4);
  tx('소재지', 22.8, 156, 273.8); const ad = String(d.addr || '').split('\n'); ad.forEach((t, i) => tx(t, 156, 339.7, 273.8 + (i - (ad.length - 1) / 2) * 16)); tx('전화번호', 339.7, 399.7, 273.8); tx(d.tel, 399.7, 555.6, 273.8);
  tx('1일 수업시간', 22.8, 156, 305.2); tx('1 시간', 156, 555.6, 305.2);
  ['월별', '납입금액', '월별', '납입금액'].forEach((t, i) => tx(t, [22.8, 156, 294.9, 422.5][i], [156, 294.9, 422.5, 555.6][i], 363.2));
  const won = n => n > 0 ? n.toLocaleString('ko-KR') + '원' : '-';
  for (let i = 0; i < 12; i++){ const y = 385 + (i % 6) * 21.8, r = i > 5; tx(`${i + 1}월`, r ? 294.9 : 22.8, r ? 422.5 : 156, y); tx(won(d.amts[i]), r ? 422.5 : 156, r ? 555.6 : 294.9, y); }
  tx('연간합계액', 22.8, 156, 515.8); tx(won(d.total), 156, 294.9, 515.8); tx('용도', 294.9, 422.5, 515.8); tx('교육비 소득공제 제출용', 422.5, 555.6, 515.8);
  tx('소득세법 제 52조 및 소득세법시행령 제 110조 제1항의 규정에 의하여 교육비공제를 받고자하니 위와같이', 28, 554, 552.2, 10, 'left'); tx('태권도 교육비(수강료)를 납입하였음을 증명하여 주시기바랍니다.', 28, 554, 568.2, 10, 'left');
  const [y, m, q] = d.day.split('-').map(Number), DY = v => { tx(`${y} 년`, 229.2, 280, v, 10, 'left'); tx(`${m} 월`, 295, 330, v, 10, 'left'); tx(`${q} 일`, 340, 380, v, 10, 'left'); }, SG = v => tx('(   서명  또는 인   )', 427, 540, v, 10, 'left'), sp = t => String(t || '').split('').join(' ');
  DY(610.6); tx('신  청  인', 194.8, 250, 644, 10, 'left'); tx(sp(d.applicant), 300, 420, 644, 10, 'left'); SG(644);
  tx('위와 같이 태권도 교육비(수강료)를 납입하였음을 확인합니다.', 28, 554, 686.2, 10, 'left'); DY(728.4);
  tx('용인대 정도 태권도 관장', 162.4, 300, 762.6, 10, 'left'); tx(sp(d.boss), 304, 420, 762.6, 10, 'left'); SG(762.6);
  if (seal){ g.globalCompositeOperation = 'multiply'; g.drawImage(seal, 463.3, 715.7, 62.9, 63); g.globalCompositeOperation = 'source-over'; }
  g.setTransform(1, 0, 0, 1, 0, 0);
}
/* 그림 한 장짜리 PDF. 따로 받는 도구 없이 직접 만들어요 */
export async function certPdf(cv, title){
  const jpg = new Uint8Array(await (await new Promise((ok, no) => cv.toBlob(b => b ? ok(b) : no(new Error('그림을 못 만들었어요')), 'image/jpeg', .95))).arrayBuffer()), enc = new TextEncoder(), out = [], off = []; let n = 0;
  const put = x => { const b = typeof x === 'string' ? enc.encode(x) : x; out.push(b); n += b.length; }, obj = (i, x) => { off[i] = n; put(`${i} 0 obj\n`); x.forEach(put); put('\nendobj\n'); };
  const hex = 'FEFF' + [...String(title)].flatMap(c => { const p = []; for (let i = 0; i < c.length; i++) p.push(c.charCodeAt(i).toString(16).padStart(4, '0')); return p; }).join('').toUpperCase(), body = 'q 595.28 0 0 841.89 0 0 cm /I Do Q';
  put('%PDF-1.4\n%\u00e2\u00e3\n'); obj(1, ['<</Type/Catalog/Pages 2 0 R>>']); obj(2, ['<</Type/Pages/Kids[3 0 R]/Count 1>>']); obj(3, ['<</Type/Page/Parent 2 0 R/MediaBox[0 0 595.28 841.89]/Resources<</XObject<</I 4 0 R>>>>/Contents 5 0 R>>']);
  obj(4, [`<</Type/XObject/Subtype/Image/Width ${cv.width}/Height ${cv.height}/ColorSpace/DeviceRGB/BitsPerComponent 8/Filter/DCTDecode/Length ${jpg.length}>>\nstream\n`, jpg, '\nendstream']); obj(5, [`<</Length ${body.length}>>\nstream\n${body}\nendstream`]); obj(6, [`<</Title<${hex}>>>`]);
  const x = n; put(`xref\n0 7\n0000000000 65535 f \n` + [1, 2, 3, 4, 5, 6].map(i => String(off[i]).padStart(10, '0') + ' 00000 n \n').join('') + `trailer<</Size 7/Root 1 0 R/Info 6 0 R>>\nstartxref\n${x}\n%%EOF`);
  return new Blob(out, { type: 'application/pdf' });
}
