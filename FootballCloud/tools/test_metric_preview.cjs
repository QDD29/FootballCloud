const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');
const modulePath = path.join(__dirname, '../football-portal/src/main/webapp/assets/metric-preview.js');
const { utils } = require(modulePath);
class Clock {
  constructor() { this.time = 0; this.id = 0; this.tasks = new Map(); }
  setTimeout(callback, wait) { const id = ++this.id; this.tasks.set(id, { at: this.time + wait, callback }); return id; }
  clearTimeout(id) { this.tasks.delete(id); }
  advance(wait) { const end = this.time + wait; while (true) { const ready = [...this.tasks.entries()].filter(([, job]) => job.at <= end).sort((a, b) => a[1].at - b[1].at || a[0] - b[0])[0]; if (!ready) break; this.time = ready[1].at; this.tasks.delete(ready[0]); ready[1].callback(); } this.time = end; }
}
class Element {
  constructor(tag) { this.tagName = tag.toLowerCase(); this.children = []; this.parentElement = null; this.listeners = {}; this.attributes = {}; this.className = ''; this.dataset = {}; this.style = {}; this._text = ''; this.rect = { left: 200, top: 160, right: 450, bottom: 270, width: 250, height: 110 }; }
  get classList() { const el = this; return { add(...names) { el.className = [...new Set([...el.className.split(/\s+/).filter(Boolean), ...names])].join(' '); }, remove(...names) { el.className = el.className.split(/\s+/).filter(name => !names.includes(name)).join(' '); }, contains(name) { return el.className.split(/\s+/).includes(name); }, toggle(name, on) { if (on) this.add(name); else this.remove(name); } }; }
  append(...nodes) { for (const node of nodes) { node.remove(); node.parentElement = this; this.children.push(node); } }
  replaceChildren(...nodes) { this.children.forEach(node => { node.parentElement = null; }); this.children = []; this._text = ''; this.append(...nodes); }
  remove() { if (this.parentElement) this.parentElement.children = this.parentElement.children.filter(node => node !== this); this.parentElement = null; }
  get isConnected() { return this.tagName === 'body' || Boolean(this.parentElement && this.parentElement.isConnected); }
  get textContent() { return this._text + this.children.map(node => node.textContent).join(''); }
  set textContent(text) { this.replaceChildren(); this._text = String(text); }
  setAttribute(name, value) { this.attributes[name] = String(value); if (name === 'class') this.className = String(value); }
  addEventListener(type, handler) { (this.listeners[type] ||= []).push(handler); }
  removeEventListener(type, handler) { this.listeners[type] = (this.listeners[type] || []).filter(value => value !== handler); }
  emit(type, init = {}) { const event = { target: this, currentTarget: this, preventDefault() {}, stopPropagation() {}, pointerType: 'mouse', clientX: 210, clientY: 170, relatedTarget: null, ...init }; for (const handler of [...(this.listeners[type] || [])]) handler(event); }
  contains(other) { return other === this || this.children.some(child => child.contains(other)); }
  matches(selector) { return selector.split(',').some(part => part.startsWith('.') ? this.classList.contains(part.slice(1)) : this.tagName === part); }
  querySelectorAll(selector) { const matches = []; const visit = parent => parent.children.forEach(child => { if (child.matches(selector)) matches.push(child); visit(child); }); visit(this); return matches; }
  querySelector(selector) { return this.querySelectorAll(selector)[0] || null; }
  closest(selector) { for (let el = this; el; el = el.parentElement) if (el.matches(selector)) return el; return null; }
  getBoundingClientRect() { return this.classList.contains('fc-metric-popover') ? { ...this.rect, width: 420, height: 390 } : this.rect; }
  focus() { Element.focused = this; }
}
function setup() {
  const clock = new Clock(), body = new Element('body'), docEvents = {}, events = {}, pending = [];
  const document = { body, createElement: tag => new Element(tag), createElementNS: (_, tag) => new Element(tag), addEventListener(type, handler) { (docEvents[type] ||= []).push(handler); } };
  let mutation;
  const root = { document, innerWidth: 1280, innerHeight: 800, setTimeout: clock.setTimeout.bind(clock), clearTimeout: clock.clearTimeout.bind(clock), addEventListener(type, handler) { (events[type] ||= []).push(handler); }, MutationObserver: class { constructor(callback) { mutation = callback; } observe() {} } };
  const context = { window: root, URLSearchParams, Map, Set, WeakMap, console, Intl };
  vm.createContext(context); vm.runInContext(fs.readFileSync(modulePath, 'utf8'), context);
  // fcApp is deliberately installed after the module, matching defer order.
  root.fcApp = { request(url) { return new Promise((resolve, reject) => pending.push({ url, resolve, reject })); }, failureMessage: error => error.message };
  const host = (options = {}) => { const target = new Element('div'); body.append(target); const api = root.fcMetricPreview.attach(target, { domain: 'REAL', playerId: 'p1', name: 'Player One', version: 'real-v1', seasonId: 's1', metric: 'goals', label: '进球', value: 3, source: { sourceDefinition: 'FPL_R2', unit: '球', knownRows: 3, totalRows: 4 }, series: [{ label: 'GW1', value: 0 }, { label: 'GW2', value: 2 }, { label: 'GW3', value: null }, { label: 'GW4', value: -1 }], ...options }); return { target, api, trigger: target.querySelector('.fc-metric-trigger') }; };
  return { root, body, clock, pending, host, emit(type, init = {}) { for (const callback of docEvents[type] || []) callback({ preventDefault() {}, ...init }); }, dispatch(type) { for (const callback of events[type] || []) callback({}); }, mutate: () => mutation(), panel: () => body.querySelector('.fc-metric-popover') };
}
const tick = () => new Promise(resolve => setImmediate(resolve));
(async () => {
  // Dwell is stationary time, not total time inside a target. Jitter inside the
  // tolerance is allowed; meaningful movement starts a fresh 800 ms wait.
  {
    const clock = new Clock(), fired = [], dwell = utils.createDwell(point => fired.push(point), clock);
    dwell.enter({ x: 0, y: 0 }); clock.advance(500); dwell.move({ x: 6, y: 0 }); clock.advance(299); assert.equal(fired.length, 0); clock.advance(1); assert.equal(fired.length, 1);
    dwell.enter({ x: 0, y: 0 }); clock.advance(700); dwell.move({ x: 6.01, y: 0 }); clock.advance(799); assert.equal(fired.length, 1); clock.advance(1); assert.equal(fired.length, 2);
    dwell.enter({ x: 10, y: 10 }); clock.advance(799); dwell.cancel(); clock.advance(1000); assert.equal(fired.length, 2);
  }
  // Positioning never puts the layer outside a viewport, including left/top
  // edges and a mobile bottom-sheet arrangement.
  for (const viewport of [{ width: 1280, height: 720 }, { width: 640, height: 350 }, { width: 360, height: 640 }]) {
    for (const rect of [{ left: 0, top: 0, right: 70, bottom: 40 }, { left: viewport.width - 70, top: viewport.height - 40, right: viewport.width, bottom: viewport.height }]) {
      const result = utils.positionPanel(rect, { width: 420, height: 500 }, viewport); assert(result.x >= 12); assert(result.y >= 12); assert(result.x + result.width <= viewport.width - 12); assert(result.y + Math.min(500, result.maxHeight) <= viewport.height - 12);
      if (viewport.width <= 600) assert.equal(result.placement, 'bottom');
    }
  }
  // Known zero and negative FPL values remain values; missing data contributes
  // neither a bar nor a histogram sample.
  {
    assert.equal(utils.finite(null), null); assert.equal(utils.finite(''), null); assert.equal(utils.finite(false), null); assert.equal(utils.finite(0), 0);
    const range = utils.chartRange([null, -4, 0, 2]); assert.deepEqual(range, { min: -4, max: 2 }); assert(utils.chartY(-4, range) > utils.chartY(0, range));
    assert.equal(utils.histogram([null, 0, 1, 2], { min: 0, max: 2 }, 2).reduce((total, bin) => total + bin.count, 0), 3);
    const t = setup(), h = t.host(); h.api.open(); assert.equal(t.panel().querySelectorAll('rect').length, 3); assert.equal(t.panel().querySelectorAll('.negative').length, 1); assert.equal(t.panel().querySelectorAll('.fc-metric-missing').length, 1); assert.match(t.panel().textContent, /未提供/);
  }
  {
    const t = setup(), h = t.host({ label: '预期进球', metric: 'expectedGoals', referenceLabel: '实际进球', series: [{ label: '1', value: 0, reference: 0 }, { label: '2', value: null, reference: 2 }, { label: '3', value: null, reference: null }] }); h.api.open();
    assert.equal(t.panel().querySelectorAll('.fc-metric-pair-line').length, 1); assert.equal(t.panel().querySelectorAll('.fc-metric-dot').length, 1); assert.equal(t.panel().querySelectorAll('.fc-metric-reference').length, 2); assert.equal(t.panel().querySelectorAll('.fc-metric-missing').length, 1); assert.match(t.panel().querySelector('.fc-metric-legend').textContent, /预期进球实际进球/);
    const zero = t.host({ domain: 'GAME', metric: 'acceleration', value: 0, series: [] }); zero.api.open(); assert.equal(t.panel().querySelectorAll('.fc-metric-bar').length, 0); assert.equal(t.panel().querySelectorAll('.fc-metric-current-line').length, 1);
  }
  // Real pointer listeners open at the deadline, allow entry into the layer,
  // close after a 200 ms gap, and cancel scheduled opening on scroll.
  {
    const t = setup(), h = t.host(); h.target.emit('pointerenter'); t.clock.advance(799); assert.equal(t.panel(), null); t.clock.advance(1); assert(t.panel());
    h.target.emit('pointerleave'); t.clock.advance(100); t.panel().emit('pointerenter'); t.clock.advance(250); assert(t.panel());
    t.panel().emit('pointerleave'); t.clock.advance(199); assert(t.panel()); t.clock.advance(1); assert.equal(t.panel(), null);
    h.target.emit('pointerenter'); t.clock.advance(700); t.emit('scroll', { target: t.body }); t.clock.advance(900); assert.equal(t.panel(), null);
  }
  // The explicit button pins the dialog, a new hover cannot replace it, and
  // Escape closes with focus restored to the invoking chart button.
  {
    const t = setup(), first = t.host(), other = t.host({ name: 'Other Player', playerId: 'p2' }); first.trigger.emit('click'); t.panel().emit('pointerleave'); t.clock.advance(250); assert(t.panel());
    other.target.emit('pointerenter'); t.clock.advance(800); assert.match(t.panel().textContent, /Player One/); assert.doesNotMatch(t.panel().textContent, /Other Player/);
    t.emit('keydown', { key: 'Escape' }); assert.equal(t.panel(), null); assert.equal(Element.focused, first.trigger);
  }
  // Two distribution requests resolve out of order. Neither an old success nor
  // an old failure can overwrite the currently selected metric card.
  for (const reject of [false, true]) {
    const t = setup(), first = t.host(), latest = t.host({ playerId: 'p2', name: 'Player Two', metric: 'saves', label: '扑救', value: 9 });
    first.api.open(); t.panel().querySelector('.fc-metric-tabs').children[1].emit('click'); await tick();
    latest.api.open(); t.panel().querySelector('.fc-metric-tabs').children[1].emit('click'); await tick();
    assert.equal(t.pending.length, 2); assert.match(t.pending[0].url, /realPublicationId=real-v1/); assert.match(t.pending[1].url, /x=saves/);
    t.pending[1].resolve({ data: { points: [{ id: 'p2', x: 9, percentileX: 70, coverageX: { knownRows: 8, totalRows: 10, quality: 'PARTIAL' } }], metrics: [{ code: 'saves', unit: '次' }], summary: { medianX: 9 } } }); await tick();
    if (reject) t.pending[0].reject(new Error('Old failure')); else t.pending[0].resolve({ data: { points: [{ id: 'p1', x: 3 }], summary: { medianX: 3 } } }); await tick();
    assert.match(t.panel().textContent, /Player Two/); assert.match(t.panel().textContent, /70%/); assert.match(t.panel().querySelector('.fc-metric-value').textContent, /9 次/); assert.doesNotMatch(t.panel().textContent, /Old failure/);
  }
  // Current errors are explicit and retryable. Changing tabs while loading also
  // rejects an old distribution response without replacing the series view.
  {
    const t = setup(), h = t.host(); h.api.open(); const tabs = t.panel().querySelector('.fc-metric-tabs'); tabs.children[1].emit('click'); await tick(); t.pending[0].reject(new Error('Network unavailable')); await tick(); assert.match(t.panel().textContent, /Network unavailable/);
    t.panel().querySelector('.fc-metric-retry').emit('click'); await tick(); assert.equal(t.pending.length, 2); tabs.children[0].emit('click'); t.pending[1].resolve({ data: { points: [{ id: 'p1', x: 3 }], summary: { medianX: 3 } } }); await tick(); assert(t.panel().querySelector('.fc-metric-missing')); assert.equal(t.panel().querySelector('.fc-metric-distribution-facts'), null);
  }
  // Navigation, publication changes, and a disconnected rendering target clear
  // both the active layer and pending hover timers; re-attachment is singular.
  {
    const t = setup(), h = t.host(); h.api.open(); t.dispatch('fc:release'); assert.equal(t.panel(), null);
    h.target.emit('pointerenter'); t.clock.advance(700); t.dispatch('fc:navigate'); t.clock.advance(800); assert.equal(t.panel(), null);
    h.api.open(); h.target.remove(); t.mutate(); assert.equal(t.panel(), null); assert.equal(h.target.querySelector('.fc-metric-trigger'), null);
    const another = t.host(); t.root.fcMetricPreview.attach(another.target, { domain: 'GAME', playerId: 'g1', version: 's1', metric: 'acceleration', label: '加速', value: 90 }); assert.equal(another.target.querySelectorAll('.fc-metric-trigger').length, 1);
  }
  // Cache keys isolate domains, versions, season and position; concurrent reads
  // share work, errors can retry, TTL expires and LRU retention is bounded.
  {
    let now = 0, calls = 0; const jobs = [], cache = utils.createCache(url => { calls++; return new Promise((resolve, reject) => jobs.push({ resolve, reject, url })); }, 2, 10, () => now);
    const a = { domain: 'REAL', version: 'real-1', catalogPublicationId: 'catalog-1', seasonId: 's1', position: 'FWD', metric: 'goals' }, b = { ...a, domain: 'GAME' }, c = { ...a, version: 'real-2' };
    assert.notEqual(utils.distributionKey(a), utils.distributionKey(b)); assert.notEqual(utils.distributionKey(a), utils.distributionKey({ ...a, position: 'MID' }));
    assert.notEqual(utils.distributionKey(a), utils.distributionKey({ ...a, catalogPublicationId: 'catalog-2' })); assert.equal(new URL(utils.distributionQuery(a), 'http://local').searchParams.get('catalogPublicationId'), 'catalog-1');
    const first = cache.get(a), shared = cache.get(a); assert.equal(first, shared); await tick(); assert.equal(calls, 1); jobs[0].resolve({ data: {} }); await first;
    const second = cache.get(b); await tick(); jobs[1].resolve({}); await second; const third = cache.get(c); await tick(); jobs[2].resolve({}); await third; assert.equal(cache.size, 2);
    const again = cache.get(a); await tick(); assert.equal(calls, 4); jobs[3].reject(new Error('retry')); await assert.rejects(again); const retry = cache.get(a); await tick(); jobs[4].resolve({}); await retry;
    now = 11; const expired = cache.get(a); await tick(); assert.equal(calls, 6); jobs[5].resolve({}); await expired;
    const query = new URL(utils.distributionQuery(b), 'http://local').searchParams; assert.equal(query.get('snapshotId'), 'real-1'); assert.equal(query.get('realPublicationId'), null);
  }
  console.log('PASS: metric preview stationary timers, viewport boundaries, null/zero/negative values, interactive close/pin/focus, request races/retry, lifecycle and bounded version-isolated cache');
})().catch(error => { console.error(error); process.exitCode = 1; });
