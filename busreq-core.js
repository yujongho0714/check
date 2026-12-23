/* 정도 2관 겨울방학 차량 시간표 — 부모님 신청 화면(bus-apply.html)과 원장님 PC 화면(bus-list.html)이 같이 씀.
   시간표가 바뀌면 이 파일만 고치면 두 화면이 같이 바뀜.
   rows: [등원 시간, 등원 장소, 하원 시간, 하원 장소]  (빈 칸은 '')
   한 번 받은 신청은 '부 id + 줄 번호'로 저장되니, 줄 순서를 바꾸면 이미 받은 신청 칸이 밀림 → 줄을 바꿀 땐 SEASON도 새로 */
window.BUSREQ = {
  SEASON: '2026w',
  TITLE: '정도 2관 겨울방학 차량 시간표',
  DB: 'https://taekwondo-wordgame-default-rtdb.asia-southeast1.firebasedatabase.app/apps/pub_busreq/data/',
  DAYS: [['mon', '월'], ['tue', '화'], ['wed', '수'], ['thu', '목'], ['fri', '금']],
  PARTS: [
    { id: 'sp', name: '특강', title: '1시30분~ 2시20분 수업(특강 신청인원 수업)', time: '1:30~2:20',
      head: ['', '장소', '탑승자', '', '장소', '탑승자'],
      rows: [['12:53', '시티프라디움', '2:33', '시티프라디움'], ['12:56', '서희스타힐스', '2:36', '서희스타힐스'], ['12:58', '하우스디', '2:38', '하우스디'],
             ['1:05', '신원아파트', '2:42', '신원아파트'], ['1:10', '센트럴파밀리에(신동아)', '2:47', '센트럴파밀리에(신동아)'], ['', '', '', ''], ['', '', '', '']] },
    { id: 'p1', name: '1부', title: '2시30분~ 3시20분 수업(방학 태권도 정규수업 1부)', time: '2:30~3:20',
      head: ['', '장소', '탑승자', '', '장소', '탑승자'],
      rows: [['1:53', '시티프라디움', '3:33', '시티프라디움'], ['1:56', '서희스타힐스', '3:36', '서희스타힐스'], ['1:58', '하우스디', '3:38', '하우스디'],
             ['2:02', '신원아파트', '3:43', '신원아파트'], ['2:07', '센트럴파밀리에(신동아)', '3:47', '센트럴파밀리에(신동아)']] },
    { id: 'p2', name: '2부', title: '3시30분~ 4시20분 수업(방학 태권도 정규수업 2부)', time: '3:30~4:20',
      head: ['', '장소', '탑승자', '', '장소', '탑승자'],
      rows: [['2:33', '시티프라디움', '4:33', '시티프라디움'], ['2:36', '서희스타힐스', '4:36', '서희스타힐스'], ['2:38', '하우스디', '4:38', '하우스디'],
             ['2:42', '신원아파트', '4:43', '신원 아파트'], ['2:47', '센트럴파밀리에(신동아)', '4:47', '센트럴파밀리에(신동아)']] },
    { id: 'p3', name: '3부', title: '4시30분~ 5시20분 수업(방학 태권도 정규수업 3부)', time: '4:30~5:20',
      head: ['', '장소', '탑승자', '', '장소', '탑승자'],
      rows: [['3:33', '시티프라디움', '5:33', '시티프라디움'], ['3:36', '서희스타힐스', '5:36', '서희 스타힐스'], ['3:38', '하우스디', '5:38', '하우스디'],
             ['3:42', '신원아파트', '5:43', '신원아파트 버스 정류장'], ['3:40~3:45', '안성유치원\n시티어린이집\n(1관 차량 지원)', '5:47', '센트럴파밀리에(신동아)'],
             ['3:47', '센트럴파밀리에(신동아)', '', '']] },
    { id: 'p4', name: '4부', title: '5시30분~ 6시20분 수업(방학 태권도 정규수업 4부)', time: '5:30~6:20',
      head: ['5부 등원', '장소', '탑승자', '5부 하원', '장소', '탑승자'],
      rows: [['4:33', '시티프라디움', '6:33', '시티프라디움'], ['4:36', '서희스타힐스', '6:36', '서희 스타힐스'], ['4:38', '하우스디', '6:38', '하우스디'],
             ['4:42', '신원아파트', '6:40', '센트럴파밀리에(신동아)'], ['4:47', '센트럴파밀리에(신동아)', '6:45', ''], ['4:55', '안법유치원', '', ''], ['', '', '', '']] },
    { id: 'p5', name: '5부', title: '6시30분~ 7시20분 수업(방학 태권도 정규수업/시범단/국기원 5부)', time: '6:30~7:20',
      head: ['6부 등원', '장소', '탑승자', '6부 하원', '장소', '탑승자'],
      rows: [['5:33', '시티프라디움', '7:28', '시티프라디움'], ['5:36', '서희 스타힐스', '7:31', '서희스타힐스'], ['5:38', '하우스디', '7:32', '서희Gs편의점'],
             ['5:43', '신원아파트', '7:35', '하우스디'], ['5:47', '센트럴파밀리에(신동아)', '7:38', '센트럴파밀리에(신동아)'], ['', '', '', '']] }
  ],
  /* 달력: 고를 수 있는 기간과 쉬는 날(공휴일·도장 휴원). 도장 휴원 날짜가 생기면 HOLI에 넣기 */
  FROM: '2026-12-21', TO: '2027-02-26',
  HOLI: { '2026-12-25': '성탄절', '2027-01-01': '신정', '2027-01-04': '도장 방학', '2027-01-05': '도장 방학', '2027-01-06': '도장 방학', '2027-02-08': '설 연휴', '2027-02-09': '설 대체공휴일' },
  /* 등원 차량이 가지 않는 곳 (부모님 화면 등원 차량 칸 위에 안내) */
  PHONE: '010-8334-5800',
  /* 12/21 겨울방학 뉴스포츠 특강 (포스터 그대로). 정원은 원장 PC에서 정해요(spConf/main.cap) */
  SP: { name: '겨울방학 뉴스포츠 특강', from: '2027-01-07', to: '2027-02-26', time: '1:30~2:20', one: 9000,
        pack: { '2027-01': 135000, '2027-02': 145000 }, sports: '피구 · 패드민턴 · 사격 · 뉴스포츠(프리즈비·배구 등)',
        bank: '우리은행', acct: '1002-563-403894', holder: '정지윤' },
  NOINBUS: { places: ['당왕동 영무예다음(금호어울림 쪽)'], text: '당왕동 영무예다음(금호어울림 쪽)은 등원 차량이 가지 않아요. 하원 차량만 이용 가능합니다. 이 아파트에 사시는 분은 도장으로 전화 부탁드려요.' },
  /* 빠지는 날 이유 */
  MISS: [['w3', '주3회 다녀요'], ['w2', '주2회 다녀요'], ['trip', '여행'], ['sick', '병결'], ['etc', '기타']],
  /* 돌봄·늘봄 픽업 (학교: 백성초). 부마다 고를 수 있는 픽업 시간. 비어 있으면 그 부는 픽업 없음 */
  SCHOOL: '백성초',
  PICK: { sp: ['1:10'], p1: ['2:10', '2:20'], p2: ['3:00', '3:05'], p3: ['4:10'], p4: [], p5: [] },
  CLASSES: ['돌봄1반', '돌봄2반', '돌봄3반', '돌봄4반', '돌봄5반', '늘봄1반', '늘봄2반', '늘봄3반', '늘봄4반'],
  AFTER: ['생명과학', '로봇과학', '토탈공예', '실내체육', '컴퓨터', '바둑', '아동요리', '배드민턴'],
  /* 부모님 쪽 잠금 열쇠(공개용). 이걸로 잠근 신청은 원장님 PC 화면에서만 열림 */
  PUB: {"kty": "EC", "crv": "P-256", "x": "e-fiutj1q7JAidzpXCg98b8SCPPsdm2n41E_RZRICnw", "y": "OquE_PXa--r3om9ObYpfuHd-P3TkzxQ1QZipa9cWWb8"}
};

/* 잠금 도구 (부모님 화면 · PC 화면 같이 씀) */
(function(B){
  const enc = new TextEncoder(), dec = new TextDecoder(), S = crypto.subtle;
  const b64 = u => btoa(String.fromCharCode(...new Uint8Array(u)));
  const u8 = s => Uint8Array.from(atob(s), c => c.charCodeAt(0));
  B.normName = s => String(s || '').replace(/\s+/g, '');
  /* 아이 이름 + 번호 뒤 4자리 → 저장 칸 이름(id)과 부모님용 잠금 열쇠. 이름이 칸 이름에서 드러나지 않게 오래 걸리는 계산을 씀 */
  B.idKey = async (name, ph) => {
    const base = await S.importKey('raw', enc.encode(B.normName(name) + '|' + ph), 'PBKDF2', false, ['deriveBits']);
    const bits = new Uint8Array(await S.deriveBits({ name: 'PBKDF2', salt: enc.encode('jd2-busreq-' + B.SEASON), iterations: 120000, hash: 'SHA-256' }, base, 384));
    const id = Array.from(bits.slice(0, 12), b => b.toString(16).padStart(2, '0')).join('');
    const key = await S.importKey('raw', bits.slice(16, 48), 'AES-GCM', false, ['encrypt', 'decrypt']);
    return { id, key };
  };
  B.lock = async (obj, pkey) => {
    const data = enc.encode(JSON.stringify(obj));
    const pub = await S.importKey('jwk', B.PUB, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
    const eph = await S.generateKey({ name: 'ECDH', namedCurve: 'P-256' }, true, ['deriveKey']);
    const ak = await S.deriveKey({ name: 'ECDH', public: pub }, eph.privateKey, { name: 'AES-GCM', length: 256 }, false, ['encrypt']);
    const ia = crypto.getRandomValues(new Uint8Array(12)), ip = crypto.getRandomValues(new Uint8Array(12));
    const ej = await S.exportKey('jwk', eph.publicKey);
    return {
      a: { x: ej.x, y: ej.y, i: b64(ia), d: b64(await S.encrypt({ name: 'AES-GCM', iv: ia }, ak, data)) },
      p: { i: b64(ip), d: b64(await S.encrypt({ name: 'AES-GCM', iv: ip }, pkey, data)) },
      t: { '.sv': 'timestamp' }
    };
  };
  B.openMine = async (e, pkey) => JSON.parse(dec.decode(await S.decrypt({ name: 'AES-GCM', iv: u8(e.p.i) }, pkey, u8(e.p.d))));
  /* PC: 비밀번호로 원장님 열쇠 풀기 */
  B.WRAP = {"s": "5mQRCfYgTcsuvtZYkSi18g==", "i": "ikg65gn3d+MvIkDU", "d": "aRNrARB5l73W46QBsQWnoT/JqLpLVh7udxrwSLbqs/luztks3qpHJRdE/jjObVGnEICZa5dXOXgqqLU0FeEkcFbQpvhJd2Z970W7UsSr2PkkwjBU+NGqagtbeNXHTCEGQH51UcnxjLXzkEkHXUZG1f9ZuQ4WzDDy6bLSPE5uF3Fi2o/hneZaRFZRY8L4SRQrz4DU19E2oyDV9uCsudhm/tR2yvnQzw3jUQhllGHZ9pucAPP76uxpY7arlZhb+MwGcQifR8an2+tXf0PyrOv838pzTZJjB2lI2VWPq4jci/WVajY=", "n": 300000};
  B.adminKey = async pw => {
    const w = B.WRAP;
    const base = await S.importKey('raw', enc.encode(pw), 'PBKDF2', false, ['deriveKey']);
    const k = await S.deriveKey({ name: 'PBKDF2', salt: u8(w.s), iterations: w.n, hash: 'SHA-256' }, base, { name: 'AES-GCM', length: 256 }, false, ['decrypt']);
    const jwk = JSON.parse(dec.decode(await S.decrypt({ name: 'AES-GCM', iv: u8(w.i) }, k, u8(w.d))));
    return S.importKey('jwk', jwk, { name: 'ECDH', namedCurve: 'P-256' }, false, ['deriveKey']);
  };
  B.openAdmin = async (e, priv) => {
    const eph = await S.importKey('jwk', { kty: 'EC', crv: 'P-256', x: e.a.x, y: e.a.y }, { name: 'ECDH', namedCurve: 'P-256' }, false, []);
    const ak = await S.deriveKey({ name: 'ECDH', public: eph }, priv, { name: 'AES-GCM', length: 256 }, false, ['decrypt']);
    return JSON.parse(dec.decode(await S.decrypt({ name: 'AES-GCM', iv: u8(e.a.i) }, ak, u8(e.a.d))));
  };
  B.ymd = d => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
  B.parse = s => { const [y, m, d] = s.split('-').map(Number); return new Date(y, m - 1, d); };
  B.wd = s => ['sun', 'mon', 'tue', 'wed', 'thu', 'fri', 'sat'][B.parse(s).getDay()];
  B.md = s => { const d = B.parse(s); return `${d.getMonth() + 1}/${d.getDate()}(${'일월화수목금토'[d.getDay()]})`; };
  /* 학원·도장 오는 평일인지 (주말·쉬는 날 빼고) */
  B.open = s => { const w = B.parse(s).getDay(); return w >= 1 && w <= 5 && !B.HOLI[s] && s >= B.FROM && s <= B.TO; };
  /* 고른 날짜들 사이에서 빠진 평일 */
  B.gaps = dates => { if (!dates.length) return []; const ds = dates.slice().sort(), set = new Set(ds), out = [];
    for (let d = B.parse(ds[0]); B.ymd(d) <= ds[ds.length - 1]; d.setDate(d.getDate() + 1)){ const k = B.ymd(d); if (B.open(k) && !set.has(k)) out.push(k); }
    return out; };
  /* 그 날짜에 쓰는 계획 (요일마다 같게면 all, 다르게면 그 요일 것) */
  B.planOf = (v, s) => (v.fix && v.fix[s]) || (v.mode === 'each' ? (v.plans || {})[B.wd(s)] : (v.plans || {}).all);
  /* 변경 마감: 그날 정오(12시)가 지나면 그날 일정은 부모님 화면에서 못 바꿈 */
  B.DEADLINE_H = 12;
  B.spOpen = s => { const w = B.parse(s).getDay(); return w >= 1 && w <= 5 && !B.HOLI[s] && s >= B.SP.from && s <= B.SP.to; };
  B.spDays = m => { const out = []; for (let d = B.parse(B.SP.from); B.ymd(d) <= B.SP.to; d.setDate(d.getDate() + 1)){ const k = B.ymd(d); if (B.spOpen(k) && (!m || k.slice(0, 7) === m)) out.push(k); } return out; };
  /* 특강비: 그 달 특강 날을 전부 고르면 한 달 할인가, 아니면 1회 9,000원 × 날 수 */
  B.spPrice = dates => { const by = {}; dates.forEach(d => (by[d.slice(0, 7)] ||= []).push(d)); let sum = 0; const rows = [];
    for (const [m, ds] of Object.entries(by).sort()){ const full = B.spDays(m).length, pk = B.SP.pack[m], won = ds.length === full && pk ? pk : ds.length * B.SP.one;
      sum += won; rows.push({ m, n: ds.length, full: ds.length === full && !!pk, won }); } return { sum, rows }; };
  B.spMonths = () => [...new Set(B.spDays().map(d => d.slice(0, 7)))];
  /* 특강은 달 단위 신청. 그 달 첫 특강 날 정오가 지나면 그 달은 바꿀 수 없음 */
  B.spMonthLocked = (m, now) => B.locked(B.spDays(m)[0], now);
  B.spMonthPrice = m => B.SP.pack[m] || B.spDays(m).length * B.SP.one;
  B.locked = (s, now) => { now = now || new Date(); const t = B.ymd(now); return s < t || (s === t && now.getHours() >= B.DEADLINE_H); };
  /* 12/23 신청 한 건이 제대로 된 모양인지. 이상한 신청 하나 때문에 명단 전체가 멈추지 않게, 읽을 때 하나씩 걸러요 */
  const has = (o, k) => Object.prototype.hasOwnProperty.call(o, k), isObj = o => !!o && typeof o === 'object' && !Array.isArray(o);
  B.isDay = d => typeof d === 'string' && /^20\d\d-(0[1-9]|1[0-2])-(0[1-9]|[12]\d|3[01])$/.test(d);
  B.isKid = k => typeof k === 'string' && /^[0-9a-f]{20}$/.test(k);
  const okPlan = p => { const q = isObj(p) && B.PARTS.find(x => x.id === p.p); if (!q) return false;
    const row = n => Number.isInteger(n) && n >= -1 && n < q.rows.length; if (!row(p.o)) return false;
    return p.k === 'bus' ? row(p.i) : p.k === 'pick' && isObj(p.pk) && typeof p.pk.t === 'string' && p.pk.t.length <= 8 && ['c', 'a'].every(k => p.pk[k] == null || (typeof p.pk[k] === 'string' && p.pk[k].length <= 40)); };
  const okMap = (o, f) => o == null || (isObj(o) && Object.entries(o).every(([k, v]) => f(v, k)));
  B.okReq = v => isObj(v) && v.v === 2 && typeof v.n === 'string' && v.n.length <= 40 && Number.isFinite(v.at) && Array.isArray(v.dates) && v.dates.length <= 120 && v.dates.every(B.isDay)
    && (v.cancel === true || (['same', 'each'].includes(v.mode) && isObj(v.plans) && okMap(v.plans, (p, k) => (k === 'all' || B.DAYS.some(d => d[0] === k)) && okPlan(p)) && (v.mode !== 'same' || has(v.plans, 'all'))
      && okMap(v.fix, (p, d) => B.isDay(d) && okPlan(p)) && okMap(v.miss, (m, d) => B.isDay(d) && isObj(m) && B.MISS.some(x => x[0] === m.r) && (m.t == null || typeof m.t === 'string'))
      && (v.memo == null || typeof v.memo === 'string')));
  B.okAbs = x => isObj(x) && B.isKid(x.kid) && B.isDay(x.d) && ['sick', 'travel', 'etc'].includes(x.type) && Number.isFinite(x.at) && (x.files == null || (Array.isArray(x.files) && x.files.every(p => typeof p === 'string')));
  B.plain = n => String(n || '').replace(/\([^)]*\)/g, '').replace(/\s+/g, '');   // 이름만 (괄호 · 띄어쓰기 빼고)
  B.pickText = pk => pk ? [pk.c, pk.a ? '방과후 ' + pk.a : ''].filter(Boolean).join(' · ') : '';
  /* 조건부 저장: 읽은 뒤 그사이 누가 바꿨으면 저장 안 됨(412) */
  B.getE = async id => { const r = await fetch(B.url(id), { headers: { 'X-Firebase-ETag': 'true' }, cache: 'no-store' }); if (!r.ok) throw new Error('HTTP ' + r.status); return { etag: r.headers.get('ETag'), val: await r.json() }; };
  B.putIf = async (id, body, etag) => { const r = await fetch(B.url(id), { method: 'PUT', headers: etag ? { 'if-match': etag } : {}, body: JSON.stringify(body) }); if (r.status === 412) return 'conflict'; if (!r.ok) throw new Error('HTTP ' + r.status); return 'ok'; };
  B.url = id => B.DB + B.SEASON + (id ? '/' + id : '') + '.json';
})(window.BUSREQ);
