'use strict';
// 열쇠는 주소의 # 뒤에 있음. 읽은 뒤 주소 표시줄에서 지우고 이 탭에만 남김
const token = (() => {
  const given = location.hash.slice(1);
  if (given) { sessionStorage.setItem('token', given); history.replaceState(null, '', location.pathname); }
  return given || sessionStorage.getItem('token') || '';
})();
const $ = selector => document.querySelector(selector);
const KINDS = {
  items: '아이템', recipes: '제작법', guis: 'GUI', furniture: '가구', loot: '드롭 테이블', mobs: '몹', ores: '광석 생성', npcs: 'NPC',
  dialogues: '대화', regions: '구역', holograms: '홀로그램', huds: 'HUD', cutscenes: '컷신',
  stats: '능력치', gauges: '게이지', statuses: '상태', damage_types: '피해 종류', damage_stages: '피해 단계', abilities: '기술', tracks: '트랙', currencies: '재화', unlocks: '해금', profiles: '프로필',
  affixes: '무작위 옵션', slots: '장비 칸', sets: '세트', objectives: '목표', groups: '그룹 종류', instances: '인스턴스', leaderboards: '순위표', schedules: '예약',
};
const TRIGGERS = { 'right-click': '우클릭', 'shift-right-click': '웅크리고 우클릭', 'left-click': '좌클릭', 'shift-left-click': '웅크리고 좌클릭', hit: '때릴 때', kill: '죽일 때', break: '블록을 부술 때', consume: '먹거나 마실 때' };
const RECIPES = { shaped: '모양 있는 조합', shapeless: '모양 없는 조합', furnace: '화로', blasting: '용광로', smoking: '훈연기', campfire: '모닥불', smithing: '대장장이', stonecutting: '석재 절단기' };
const TEMPLATES = {
  items: { material: 'paper', name: '<yellow>새 아이템', lore: [] },
  recipes: { type: 'shaped', shape: ['A'], ingredients: { A: 'diamond' }, result: 'diamond' },
  guis: { title: '<gold>새 창', rows: 3, items: {} },
  furniture: { name: '새 가구', model: 'furniture/chair', hitbox: { width: 1, height: 1 }, solid: true, seat: 0.5, directions: 8 },
  loot: { rolls: 1, entries: [{ item: 'diamond', amount: '1-2', chance: 50, fortune: true }, { item: 'emerald', weight: 1 }, { item: 'gold_ingot', weight: 3 }], experience: '1-3' },
  mobs: { type: 'zombie', name: '<red>새 몹', 'show-name': true, attributes: { max_health: 40, attack_damage: 5 }, drops: ['diamond 1'], experience: 10, burn: false,
    skills: { 돌진: { when: 'timer', every: '8s', range: 12, chance: 60, mob: ['mob-leap 1.3', 'mob-sound entity.ravager.roar'] } } },
  ores: { block: 'snowlib:example/ruby_ore', replace: ['stone', 'deepslate'], height: [-40, 30], veins: '2-4', size: '3-6' },
  npcs: { location: { world: 'world', x: 0, y: 64, z: 0, yaw: 0 }, type: 'villager', name: '<yellow>새 NPC', look: 8, 'right-click': ['message <gray>안녕하세요!'] },
  dialogues: { speaker: '<gold>상인', start: 'hello', pages: { hello: { text: ['<player>님, 어서 오세요.'], choices: [{ text: '보석을 살게요', if: 'cost level 5', run: ['give diamond 1'], to: 'thanks' }, { text: '다음에 올게요' }] }, thanks: { text: ['고맙습니다!'] } } },
  regions: { world: 'world', from: [0, 60, 0], to: [10, 70, 10], enter: ['actionbar <yellow>새 구역'], leave: [] },
  holograms: { location: { world: 'world', x: 0, y: 66, z: 0 }, lines: ['<gold>새 홀로그램'] },
  huds: { type: 'sidebar', title: '<gold>내 정보', lines: ['<gray>체력 <red><health>'], refresh: '1s', auto: true },
  cutscenes: { world: 'world', points: [{ at: 0, pos: [0, 80, 0], yaw: 0, pitch: 20 }, { at: 4, pos: [10, 78, 10], yaw: 90, pitch: 10 }], skippable: true },
  stats: { name: '<red>힘', base: 10, min: 0 },
  gauges: { name: '<blue>마나', max: '100', regen: '2', 'regen-delay': '1s' },
  statuses: { name: '<red>출혈', icon: '<red>출혈 <time>초', tags: ['debuff'], duration: 5, 'max-stacks': 3, every: '1s', tick: [{ type: 'damage', amount: '1 * stacks', knockback: false }] },
  damage_types: { name: '<gold>화염', causes: ['fire', 'fire_tick', 'lava'], indicator: '<gold><damage>' },
  damage_stages: { order: 100, chance: '10', amount: 'damage * 1.5', tag: 'critical' },
  abilities: { name: '<gold>새 기술', cooldown: 5, target: { type: 'cone', range: 5, angle: 90 }, run: [{ type: 'sound', sound: 'entity.player.attack.sweep' }], effects: [{ type: 'damage', amount: 5 }] },
  tracks: { name: '<green>새 트랙', 'max-level': 50, xp: '100 * level', sources: [{ type: 'kill', xp: 10 }], 'level-up': ['message <green><track:new_track>레벨이 되었습니다!'] },
  currencies: { name: '<gold>골드', format: '<gold><amount>골드', start: 0 },
  unlocks: { name: '새 해금', rows: 3, nodes: { first: { name: '첫 노드', icon: 'iron_sword', slot: 13, cost: { gold: 10 } } } },
  profiles: { name: '새 프로필', slot: 'class', icon: 'iron_sword', stats: {} },
  affixes: { name: '날카로운', pools: ['weapon'], weight: 10, stats: { strength: [1, 5] } },
  slots: { name: '반지', count: 2, icon: 'gold_nugget' },
  sets: { name: '새 세트', items: [], bonuses: { 2: { stats: {} } } },
  objectives: { name: '<yellow>새 목표', description: ['설명을 적으세요'], goals: { zombie: { type: 'kill', match: ['zombie'], amount: 10, text: '좀비 처치' } }, complete: ['give diamond 1'] },
  groups: { name: '파티', 'max-members': 4, roles: { leader: [], member: [] } },
  instances: { name: '새 인스턴스', platform: { size: 31, block: 'stone_bricks', wall: 4 }, 'max-players': 4, stages: { fight: { title: '<red>전투', mobs: [{ mob: 'zombie', at: [15, 1, 25], amount: '3 * players' }], clear: true } } },
  leaderboards: { name: '레벨 순위', value: 'exp_level', size: 10 },
  schedules: { every: '10m', run: ['broadcast <gray>10분마다 나오는 공지입니다.'] },
};
let state = null, kind = 'items', name = null, data = null, tab = 'form', dirty = false, slot = null;

// ---- 서버 ----
async function call(path, body) {
  const response = await fetch(path, { method: body ? 'POST' : 'GET', headers: { 'X-Snow-Token': token, ...(body && { 'Content-Type': 'application/json' }) }, body: body && JSON.stringify(body) });
  const result = await response.json();
  if (!response.ok) throw new Error(result.error);
  return result;
}
const images = new Map();
function picture(id, big) {
  const image = make('img', { className: big ? 'icon big' : 'icon', alt: '' });
  if (!id) return image;
  const key = id.replace(/^snowlib:/, '');
  if (!images.has(key)) images.set(key, fetch('/api/texture?id=' + encodeURIComponent(key), { headers: { 'X-Snow-Token': token } }).then(r => r.ok ? r.blob() : null).then(b => b && URL.createObjectURL(b)));
  images.get(key).then(url => url ? image.src = url : image.replaceWith(make('span', { textContent: big ? '모델이라 미리 볼 수 없습니다' : key.split('/').pop(), className: big ? 'hint' : '' })));
  return image;
}
let noticeTimer;
function notice(text, long) {
  $('#notice').textContent = text; $('#notice').classList.add('on');
  clearTimeout(noticeTimer); noticeTimer = setTimeout(() => $('#notice').classList.remove('on'), long ? 9000 : 2600);
}
function accept(next) {
  state = next;
  for (const [id, key] of [['materials', 'materials'], ['ids', 'ids'], ['textures', 'textures'], ['guiTextures', 'guiTextures']]) $('#' + id).replaceChildren(...state[key].map(value => make('option', { value })));
  $('#ids').append(...state.materials.map(value => make('option', { value })));
}

// ---- 화면 도구 ----
function make(tag, options = {}, ...children) {
  const node = document.createElement(tag);
  for (const [key, value] of Object.entries(options)) key.startsWith('aria-') || key === 'list' || key === 'role' ? node.setAttribute(key, value) : node[key] = value;
  node.append(...children.filter(child => child != null));
  return node;
}
function change() { dirty = true; const save = $('#save'); if (save) save.disabled = false; }
const get = (object, key, def = '') => object[key] ?? def;
/** 빈 값은 yml에서 지움 */
function put(object, key, value) { if (value === '' || value == null || value === false || Array.isArray(value) && !value.length) delete object[key]; else object[key] = value; change(); }
function field(label, object, key, options = {}) {
  const input = make(options.lines ? 'textarea' : options.choices ? 'select' : 'input', { placeholder: options.hint || '', ...(options.list && { list: options.list }) });
  if (options.choices) for (const [value, text] of Object.entries(options.choices)) input.append(make('option', { value, textContent: text }));
  if (options.type === 'number') { input.type = 'number'; input.step = 'any'; }
  if (options.type === 'checkbox') { input.type = 'checkbox'; input.checked = !!object[key]; } else input.value = options.lines ? [].concat(get(object, key, [])).join('\n') : get(object, key, options.def ?? '');
  input.addEventListener(options.choices ? 'change' : 'input', () => {
    let value = options.type === 'checkbox' ? input.checked : input.value;
    if (options.lines) value = value === '' ? [] : value.split('\n');
    if (options.type === 'number') value = value === '' ? '' : Number(value);
    put(object, key, value); options.after?.();
  });
  return options.type === 'checkbox' ? make('label', { className: 'row field' }, input, label) : make('label', { className: 'field' }, make('span', { textContent: label }), input);
}

// ---- MiniMessage 미리보기 (색, 꾸밈, 그라데이션) ----
const COLORS = { black: '#000', dark_blue: '#00a', dark_green: '#0a0', dark_aqua: '#0aa', dark_red: '#a00', dark_purple: '#a0a', gold: '#fa0', gray: '#aaa', grey: '#aaa', dark_gray: '#555', dark_grey: '#555', blue: '#55f', green: '#5f5', aqua: '#5ff', red: '#f55', light_purple: '#f5f', yellow: '#ff5', white: '#fff' };
const STYLES = { bold: 'fontWeight:bold', b: 'fontWeight:bold', italic: 'fontStyle:italic', i: 'fontStyle:italic', em: 'fontStyle:italic', underlined: 'textDecoration:underline', u: 'textDecoration:underline', strikethrough: 'textDecoration:line-through', st: 'textDecoration:line-through' };
function hex(color) { const c = COLORS[color] || color; const s = c.slice(1); return (s.length === 3 ? [...s].map(x => x + x).join('') : s).match(/../g).map(x => parseInt(x, 16)); }
function mini(text) {
  const root = make('span'); let stack = [{ node: root, name: '' }];
  const top = () => stack[stack.length - 1].node;
  for (const part of String(text).split(/(<[^<>]+>)/)) {
    const tag = /^<(\/?)([^:>\s]+):?([^>]*)>$/.exec(part);
    if (!tag) { if (part) top().append(part); continue; }
    const [, close, raw, args] = tag; const key = raw.toLowerCase();
    if (close) { const index = stack.findLastIndex(entry => entry.name === key); if (index > 0) stack = stack.slice(0, index); continue; }
    if (key === 'reset') { stack = [stack[0]]; continue; }
    if (key === 'newline' || key === 'br') { top().append(make('br')); continue; }
    const node = make('span'); const color = key === 'color' || key === 'c' ? args : key;
    if (COLORS[color] || /^#[0-9a-f]{6}$/i.test(color)) node.style.color = COLORS[color] || color;
    else if (STYLES[key]) { const [property, value] = STYLES[key].split(':'); node.style[property] = value; }
    else if (key === 'gradient' && args) { const stops = args.split(':').filter(c => COLORS[c] || /^#/.test(c)).map(c => `rgb(${hex(c)})`); node.style.cssText = `background:linear-gradient(90deg,${stops.length > 1 ? stops : '#fff,#fff'});background-clip:text;color:transparent;text-shadow:none`; }
    else if (['font', 'hover', 'click', 'insertion', 'lang', 'key', 'rainbow', 'shift'].includes(key)) { /* 모양에 영향이 없거나 미리 볼 수 없음 */ }
    else { top().append(make('span', { textContent: `‹${raw}${args ? ':' + args : ''}›`, style: 'opacity:.7' })); continue; } // 치환자
    top().append(node); stack.push({ node, name: key });
  }
  return root;
}
const label = item => item.name || item['item-name'] || get(item, 'material', '').replace(/_/g, ' ');
function tooltip(item) {
  const box = make('div', { className: 'tooltip' }, make('div', {}, mini(label(item) || '이름 없음')));
  for (const line of [].concat(item.lore || [])) box.append(make('div', {}, line ? mini(line) : make('br')));
  return box;
}
function icon(item) { return item.texture ? picture(item.texture) : make('span', { textContent: get(item, 'material', get(item, 'name', '?')).replace(/^.*[:/]/, '').replace(/_/g, ' ') }); }

// ---- 목록 ----
function drawKinds() {
  $('#kinds').replaceChildren(...Object.entries(KINDS).map(([key, text]) => {
    const button = make('button', { onclick: () => leave(() => { kind = key; name = null; tab = 'form'; draw(); }) }, text, make('span', { textContent: Object.keys(state.kinds[key] || {}).length }));
    button.setAttribute('aria-current', key === kind); return button;
  }), make('hr'), Object.assign(make('button', { textContent: '파일 직접 편집', onclick: () => leave(() => { kind = 'files'; name = null; draw(); }) }), { ariaCurrent: String(kind === 'files') }));
}
async function drawEntries() {
  const word = $('#search').value.trim().toLowerCase();
  $('#add').hidden = kind === 'files';
  const names = kind === 'files' ? (await call('/api/files')).files : Object.keys(state.kinds[kind]);
  $('#entries').replaceChildren(...names.filter(each => each.toLowerCase().includes(word)).map(each => {
    const button = make('button', { textContent: each, onclick: () => leave(() => open(each)) });
    button.setAttribute('aria-current', each === name); return make('li', {}, button);
  }));
}
function leave(next) { if (!dirty || confirm('저장하지 않은 내용이 있습니다. 버리고 이동할까요?')) { dirty = false; next(); } }
function open(next) { name = next; slot = null; data = kind === 'files' ? null : structuredClone(state.kinds[kind][next]); if (!FORMS[kind]) tab = 'yaml'; draw(); }
function draw() { drawKinds(); drawEntries().catch(fail); drawMain().catch(fail); }
function fail(error) { notice(error.message, true); }

// ---- 편집 화면 ----
async function drawMain() {
  const main = $('#main');
  if (kind === 'files') return drawFile(main);
  if (!name) return main.replaceChildren(make('h1', { textContent: KINDS[kind] }), make('p', { className: 'empty', textContent: Object.keys(state.kinds[kind]).length ? '왼쪽에서 고칠 항목을 고르세요.' : '아직 항목이 없습니다. 새로 만들기를 누르면 예시가 채워진 항목이 만들어집니다.' }));
  const save = make('button', { id: 'save', className: 'primary', textContent: '저장하고 적용', disabled: !dirty, onclick: () => store().catch(fail) });
  const head = make('div', { className: 'head' }, make('h1', { textContent: name }),
    make('button', { textContent: '이름 바꾸기', onclick: () => rename().catch(fail) }), make('button', { textContent: '복제', onclick: () => copy().catch(fail) }),
    make('button', { textContent: '삭제', className: 'danger', onclick: () => remove().catch(fail) }), save);
  const body = make('div'); const parts = [head];
  if (FORMS[kind]) {
    const tabs = make('div', { className: 'tabs', role: 'tablist' });
    for (const [key, text] of [['form', '화면 편집'], ['yaml', 'YAML']]) { const button = make('button', { textContent: text, role: 'tab', onclick: () => key !== tab && leave(() => { data = structuredClone(state.kinds[kind][name]); tab = key; draw(); }) }); button.setAttribute('aria-selected', key === tab); tabs.append(button); }
    parts.push(tabs);
  }
  main.replaceChildren(...parts, body);
  if (tab === 'form' && FORMS[kind]) FORMS[kind](body);
  else {
    const area = make('textarea', { className: 'code', spellcheck: false, value: (await call(`/api/yaml?kind=${kind}&name=${encodeURIComponent(name)}`)).yaml, oninput: change });
    area.setAttribute('aria-label', 'YAML'); area.id = 'yaml';
    area.addEventListener('keydown', event => { if (event.key === 'Tab' && !event.shiftKey) { event.preventDefault(); area.setRangeText('  ', area.selectionStart, area.selectionEnd, 'end'); change(); } });
    body.append(area, make('p', { className: 'hint', textContent: '여기서 저장하면 이 항목 안의 주석은 사라집니다. 주석을 남기려면 파일 직접 편집을 쓰세요.' }));
  }
}
async function store(extra = {}) {
  const body = tab === 'yaml' && !('data' in extra) ? { kind, name, yaml: $('#yaml').value, ...extra } : { kind, name, data, ...extra };
  accept(await call('/api/entry', body)); dirty = false; name = body.name;
  const mine = state.problems.filter(problem => problem.includes(`'${name}'`));
  notice(mine.length ? '저장했지만 적용하지 못했습니다.\n' + mine.join('\n') : '저장하고 서버에 적용했습니다.', mine.length);
  if (state.kinds[kind][name]) data = structuredClone(state.kinds[kind][name]);
  draw();
}
function ask(title, value) { const next = prompt(title + '\n영문, 숫자, _ . - / 만 쓸 수 있습니다.', value)?.trim(); if (!next || next === name) return null; if (state.kinds[kind][next]) { notice('이미 있는 이름입니다.'); return null; } return next; }
async function rename() { const next = ask('새 이름', name); if (next && confirm(`이름을 '${next}'(으)로 바꾸면 예전 이름을 쓰는 곳은 직접 고쳐야 합니다. 바꿀까요?`)) await store({ data: state.kinds[kind][name], from: name, name: next }); }
async function copy() { const next = ask('복제할 이름', name + '_2'); if (next) await store({ data: state.kinds[kind][name], name: next }); }
async function remove() { if (!confirm(`'${name}'을(를) 지울까요? 되돌릴 수 없습니다.`)) return; accept(await call('/api/entry', { kind, name })); dirty = false; name = null; notice('지웠습니다.'); draw(); }
$('#add').onclick = () => leave(async () => { const old = name; name = null; const next = ask('새 항목의 이름', 'new_' + kind.replace(/s$/, '')); if (!next) { name = old; return; } try { await store({ data: TEMPLATES[kind], name: next }); } catch (error) { fail(error); } });
$('#search').oninput = () => drawEntries().catch(fail);

async function drawFile(main) {
  if (!name) return main.replaceChildren(make('h1', { textContent: '파일 직접 편집' }), make('p', { className: 'empty', textContent: '주석을 남기거나 문법 오류를 고칠 때 쓰세요. 다른 곳에서 먼저 고친 파일은 덮어쓰지 않습니다.' }));
  const before = (await call('/api/file?path=' + encodeURIComponent(name))).text;
  const area = make('textarea', { className: 'code', spellcheck: false, value: before, oninput: change }); area.setAttribute('aria-label', name);
  main.replaceChildren(make('div', { className: 'head' }, make('h1', { textContent: name }), make('button', { id: 'save', className: 'primary', textContent: '저장하고 적용', disabled: true, onclick: async () => {
    try { accept(await call('/api/file', { path: name, text: area.value, before })); dirty = false; notice(state.problems.length ? '저장했습니다. 건너뛴 항목이 있습니다.\n' + state.problems.join('\n') : '저장하고 서버에 적용했습니다.', state.problems.length); draw(); } catch (error) { fail(error); }
  } })), area);
}

// ---- 아이템 ----
function itemFields(item, after) {
  return [
    make('div', { className: 'pair' }, field('재료', item, 'material', { list: 'materials', hint: 'paper', after }), field('텍스처', item, 'texture', { list: 'textures', hint: '리소스팩의 items', after })),
    field('이름', item, 'name', { hint: '<red>루비 검', after }), field('설명 (한 줄에 하나)', item, 'lore', { lines: true, after }),
  ];
}
const FORMS = {
  items(body) {
    const preview = make('div', { className: 'preview' });
    const show = () => preview.replaceChildren(...[data.texture ? picture(data.texture, true) : null, tooltip(data)].filter(Boolean));
    const actions = make('div'); const drawActions = () => {
      const map = data.actions || {};
      actions.replaceChildren(...Object.keys(map).map(key => {
        if (Array.isArray(map[key]) || typeof map[key] === 'string') map[key] = { run: [].concat(map[key]) };
        const action = map[key];
        return make('div', { className: 'action' }, make('div', { className: 'pair' }, make('strong', { textContent: TRIGGERS[key] || key }), field('대기시간', action, 'cooldown', { hint: '3s' }),
          make('button', { textContent: '동작 지우기', className: 'danger', onclick: () => { delete map[key]; if (!Object.keys(map).length) delete data.actions; change(); drawActions(); } })),
          field('실행할 액션 (한 줄에 하나)', action, 'run', { lines: true, hint: 'message <green>안녕하세요' }), field('쓰면 하나 줄어듦', action, 'consume', { type: 'checkbox' }));
      }));
      const left = Object.entries(TRIGGERS).filter(([key]) => !map[key]); if (!left.length) return;
      const pick = make('select', {}, make('option', { value: '', textContent: '동작 추가…' }), ...left.map(([value, textContent]) => make('option', { value, textContent }))); pick.setAttribute('aria-label', '추가할 동작');
      pick.onchange = () => { (data.actions ??= {})[pick.value] = { run: [] }; change(); drawActions(); }; actions.append(pick);
    };
    body.append(make('div', { className: 'split' }, make('div', {}, ...itemFields(data, show),
      make('div', { className: 'pair' }, field('갑옷 텍스처', data, 'armor'), field('최대 겹침 수', data, 'max-stack-size', { type: 'number' })), field('필요한 권한', data, 'permission'),
      field('반짝임', data, 'glow', { type: 'checkbox' }), field('부서지지 않음', data, 'unbreakable', { type: 'checkbox' }),
      field('바닐라 제작법의 재료로 쓸 수 있음', data, 'vanilla-crafting', { type: 'checkbox' }), make('h2', { textContent: '동작' }), actions), preview));
    show(); drawActions();
  },

  recipes(body) {
    const type = [].concat(data.type || 'shaped')[0]; const redraw = () => { body.replaceChildren(); FORMS.recipes(body); };
    const many = Array.isArray(data.type) && data.type.length > 1;
    body.append(many ? make('p', { className: 'hint', textContent: '방식: ' + data.type.map(each => RECIPES[each] || each).join(', ') + ' (YAML에서 바꿀 수 있습니다)' })
      : field('방식', { type }, 'type', { choices: RECIPES, after: () => { const next = body.querySelector('select').value; const { result, amount } = data; data = { type: next, result, ...(amount && { amount }) }; if (next === 'shaped') Object.assign(data, { shape: ['A'], ingredients: { A: 'diamond' } }); else if (next === 'shapeless') data.ingredients = ['diamond']; else if (next === 'smithing') Object.assign(data, { template: 'netherite_upgrade_smithing_template', base: 'diamond_sword', addition: 'netherite_ingot' }); else data.input = 'diamond'; change(); redraw(); } }));
    const result = () => make('div', { className: 'pair' }, field('결과', data, 'result', { list: 'ids', after: grid }), field('개수', data, 'amount', { type: 'number', hint: '1' }));
    let grid = () => {};
    if (type === 'shaped') {
      // 모양과 문자를 3x3 칸으로 펼치고, 저장할 때 다시 접음
      const cells = Array(9).fill(''); (data.shape || []).forEach((row, y) => [...row].forEach((letter, x) => { if (letter !== ' ') cells[y * 3 + x] = data.ingredients?.[letter] || ''; }));
      let picked = 0; const box = make('div', { className: 'slots three' }); const input = make('input', { placeholder: '재료 (비우면 빈칸)', list: 'ids' }); input.setAttribute('aria-label', '고른 칸의 재료');
      const fold = () => {
        const letters = new Map(); const at = (x, y) => cells[y * 3 + x]; const xs = [0, 1, 2].filter(x => [0, 1, 2].some(y => at(x, y))), ys = [0, 1, 2].filter(y => [0, 1, 2].some(x => at(x, y)));
        if (!xs.length) return;
        const shape = []; for (let y = ys[0]; y <= ys.at(-1); y++) { let row = ''; for (let x = xs[0]; x <= xs.at(-1); x++) { const id = at(x, y); if (id && !letters.has(id)) letters.set(id, String.fromCharCode(65 + letters.size)); row += id ? letters.get(id) : ' '; } shape.push(row); }
        data.shape = shape; data.ingredients = Object.fromEntries([...letters].map(([id, letter]) => [letter, id])); change();
      };
      grid = () => box.replaceChildren(...cells.map((id, index) => { const cell = make('button', { className: 'slot', title: id, onclick: () => { picked = index; input.value = cells[index]; grid(); input.focus(); } }, id ? ingredient(id) : ''); cell.setAttribute('aria-pressed', index === picked); cell.setAttribute('aria-label', `${Math.floor(index / 3) + 1}행 ${index % 3 + 1}열 ${id || '빈칸'}`); return cell; }), );
      input.value = cells[0]; input.oninput = () => { cells[picked] = input.value.trim(); fold(); grid(); };
      const out = make('div', { className: 'slot' }); const drawGrid = grid; grid = () => { drawGrid(); out.replaceChildren(ingredient(data.result || '')); };
      body.append(make('div', { className: 'window' }, make('div', { className: 'craft' }, box, make('span', { className: 'arrow', textContent: '→' }), out)), make('h2', { textContent: '고른 칸' }), input, make('h2', { textContent: '결과' }), result());
    } else if (type === 'shapeless') body.append(field('재료 (한 줄에 하나, 최대 9개)', data, 'ingredients', { lines: true }), result());
    else if (type === 'smithing') body.append(field('형판', data, 'template', { list: 'ids' }), field('바탕', data, 'base', { list: 'ids' }), field('추가 재료', data, 'addition', { list: 'ids' }), result());
    else body.append(field('재료', data, 'input', { list: 'ids' }), result(), ...(type === 'stonecutting' ? [] : [make('div', { className: 'pair' }, field('경험치', data, 'experience', { type: 'number' }), field('시간', data, 'time', { hint: '10s' }))]));
    grid();
  },

  guis(body) {
    data.items ??= {}; const rows = () => Math.min(6, Math.max(1, Number(data.rows) || 3));
    const board = make('div', { className: 'window' }), detail = make('div'), tip = make('div');
    const owner = index => Object.keys(data.items).findLast(key => slots(data.items[key], rows()).includes(index));
    const show = () => {
      const box = make('div', { className: 'slots' });
      for (let index = 0; index < rows() * 9; index++) {
        const key = owner(index), item = key ? data.items[key] : data['fill-empty'] || data.fill || (edge(index, rows()) && data.border);
        const cell = make('button', { className: 'slot', title: key || '', onclick: () => { slot = index; show(); edit(); } }, item ? icon(item) : ''); cell.setAttribute('aria-pressed', slot === index); cell.setAttribute('aria-label', `${index}번 칸 ${key || '비어 있음'}`); box.append(cell);
      }
      board.replaceChildren(make('div', { className: 'title' }, mini(data.title || '')), box); const key = slot == null ? null : owner(slot); tip.replaceChildren(...(key ? [tooltip(data.items[key])] : []));
    };
    const edit = () => {
      if (slot == null) return detail.replaceChildren(make('p', { className: 'empty', textContent: '칸을 누르면 그 칸의 아이템을 고칠 수 있습니다.' }));
      const key = owner(slot); if (!key) return detail.replaceChildren(make('h2', { textContent: `${slot}번 칸` }), make('button', { textContent: '아이템 놓기', onclick: () => { let id = 'item_' + slot; while (data.items[id]) id += '_'; data.items[id] = { slot, material: 'stone', name: '새 버튼' }; change(); show(); edit(); } }));
      const item = data.items[key], where = slots(item, rows());
      detail.replaceChildren(make('h2', { textContent: `${key} (${where.length > 1 ? where.length + '칸' : where[0] + '번 칸'})` }), ...itemFields(item, show), field('클릭하면 실행할 액션 (한 줄에 하나)', item, 'actions', { lines: true, hint: 'open other_menu' }),
        make('button', { className: 'danger', textContent: '이 아이템 지우기', onclick: () => { delete data.items[key]; change(); show(); edit(); } }));
    };
    const top = [make('div', { className: 'pair' }, field('제목', data, 'title', { after: show }), field('줄 수', data, 'rows', { type: 'number', after: show })), field('배경 텍스처', data, 'texture', { list: 'guiTextures' })];
    body.append(make('div', { className: 'split' }, make('div', {}, ...top, board, detail), make('div', { className: 'preview' }, tip))); show(); edit();
  },
};
function ingredient(id) { const item = state.kinds.items[id.replace(/^snowlib:/, '')]; return item ? icon(item) : make('span', { textContent: id.replace(/^.*[:/]/, '').replace(/_/g, ' ') }); }
const edge = (index, rows) => index < 9 || index >= (rows - 1) * 9 || index % 9 === 0 || index % 9 === 8;
/** GUI 설정의 slot, slots, area, position, row, column이 가리키는 칸 */
function slots(item, rows) {
  const out = []; const token = text => { const [a, b] = String(text).split('-').map(Number); for (let i = a; i <= (b ?? a); i++) out.push(i); };
  if (item.slot != null) out.push(Number(item.slot)); if (item.slots != null) [].concat(item.slots).forEach(token);
  if (item.area) { const [a, b] = String(item.area).split('-').map(Number); for (let y = Math.floor(a / 9); y <= Math.floor(b / 9); y++) for (let x = a % 9; x <= b % 9; x++) out.push(y * 9 + x); }
  if (item.position?.length === 2) out.push((item.position[0] - 1) * 9 + item.position[1] - 1);
  if (item.row) for (let x = 0; x < 9; x++) out.push((item.row - 1) * 9 + x); if (item.column) for (let y = 0; y < rows; y++) out.push(y * 9 + item.column - 1);
  return out;
}

addEventListener('beforeunload', event => { if (dirty) event.preventDefault(); });
addEventListener('keydown', event => { if ((event.ctrlKey || event.metaKey) && event.key === 's') { event.preventDefault(); const save = $('#save'); if (save && !save.disabled) save.click(); } });
call('/api/state').then(next => { accept(next); draw(); }).catch(error => $('#main').replaceChildren(make('h1', { textContent: '편집기를 열 수 없습니다' }), make('p', { className: 'empty', textContent: error.message })));
