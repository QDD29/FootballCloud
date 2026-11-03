(function (root, factory) {
  'use strict';
  const api = factory(root);
  if (typeof module === 'object' && module.exports) module.exports = api;
  if (root.document) root.fcMetricPreview = api;
}(typeof window === 'undefined' ? globalThis : window, function (root) {
  'use strict';
  const WAIT = 800, TOLERANCE = 6, CLOSE_WAIT = 200;
  const finite = value => value === null || value === undefined || value === '' || typeof value === 'boolean' ? null : Number.isFinite(Number(value)) ? Number(value) : null;
  const clamp = (value, minimum, maximum) => Math.max(minimum, Math.min(maximum, value));
  const format = value => finite(value) === null ? '未提供' : Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 });

  function createDwell(ready, clock = root, delay = WAIT, tolerance = TOLERANCE) {
    let timer = null, origin = null, generation = 0;
    function cancel() { generation += 1; if (timer !== null) clock.clearTimeout(timer); timer = null; origin = null; }
    function enter(point) {
      cancel(); origin = { x: point.x, y: point.y }; const ticket = generation;
      timer = clock.setTimeout(() => { timer = null; if (origin && ticket === generation) ready({ ...origin }); }, delay);
    }
    function move(point) { if (origin && Math.hypot(point.x - origin.x, point.y - origin.y) > tolerance) enter(point); }
    return { enter, move, cancel, leave: cancel };
  }
  function createGate() {
    let revision = 0;
    return { begin: () => ++revision, invalidate: () => { revision += 1; }, current: ticket => ticket === revision };
  }
  function chartRange(values, includeZero = true) {
    const known = values.map(finite).filter(value => value !== null);
    if (!known.length) return null;
    let min = Math.min(...known), max = Math.max(...known);
    if (includeZero) { min = Math.min(0, min); max = Math.max(0, max); }
    if (min === max) { if (min === 0) max = 1; else { min -= .5; max += .5; } }
    return { min, max };
  }
  function chartY(value, range, top = 20, bottom = 150) { return bottom - (Number(value) - range.min) / (range.max - range.min) * (bottom - top); }
  function histogram(values, range, count = 10) {
    const buckets = Array.from({ length: count }, (_, i) => ({ min: range.min + (range.max - range.min) * i / count, max: range.min + (range.max - range.min) * (i + 1) / count, count: 0 }));
    values.forEach(raw => { const value = finite(raw); if (value !== null && value >= range.min && value <= range.max) buckets[Math.min(count - 1, Math.floor((value - range.min) / (range.max - range.min) * count))].count += 1; });
    return buckets;
  }
  function positionPanel(rect, panel, viewport, margin = 12) {
    const width = Math.max(0, Math.min(panel.width, viewport.width - margin * 2));
    const maxHeight = Math.max(0, viewport.height - margin * 2), height = Math.min(panel.height, maxHeight);
    if (viewport.width <= 600) return { x: margin, y: Math.max(margin, viewport.height - height - margin), width, maxHeight, placement: 'bottom' };
    let x = rect.right + 10, y = rect.top, placement = 'right';
    if (x + width > viewport.width - margin) { x = rect.left - width - 10; placement = 'left'; }
    if (x < margin) { x = rect.left; y = rect.bottom + 10; placement = 'below'; if (y + height > viewport.height - margin && rect.top - height - 10 >= margin) { y = rect.top - height - 10; placement = 'above'; } }
    return { x: clamp(x, margin, Math.max(margin, viewport.width - width - margin)), y: clamp(y, margin, Math.max(margin, viewport.height - height - margin)), width, maxHeight, placement };
  }
  function distributionKey(options) { return JSON.stringify([options.domain, options.version || '', options.catalogPublicationId || '', options.seasonId || '', options.position || '', options.metric]); }
  function distributionQuery(options) {
    const params = new URLSearchParams({ domain: options.domain, x: options.metric, y: options.metric, valueMode: 'total', minMinutes: '0' });
    if (options.domain === 'GAME' && options.version) params.set('snapshotId', options.version);
    else if (options.version) params.set(String(options.version).startsWith('release-') ? 'releaseId' : 'realPublicationId', options.version);
    if (options.domain === 'REAL' && options.catalogPublicationId) params.set('catalogPublicationId', options.catalogPublicationId);
    if (options.seasonId) params.set('seasonId', options.seasonId);
    if (options.position) params.set('position', options.position);
    return `/analytics/players?${params}`;
  }
  function createCache(request, limit = 32, ttl = 300000, now = () => Date.now()) {
    const entries = new Map(), maximum = Math.max(1, Math.floor(limit) || 32);
    function get(options, fresh = false) {
      const key = distributionKey(options), old = entries.get(key);
      if (!fresh && old && old.expires > now()) { entries.delete(key); entries.set(key, old); return old.promise; }
      const entry = { expires: now() + ttl, promise: null };
      entry.promise = Promise.resolve().then(() => request(distributionQuery(options))).catch(error => { if (entries.get(key) === entry) entries.delete(key); throw error; });
      entries.delete(key); entries.set(key, entry);
      while (entries.size > maximum) entries.delete(entries.keys().next().value);
      return entry.promise;
    }
    return { get, clear: () => entries.clear(), get size() { return entries.size; } };
  }

  const doc = root.document;
  const bindings = new WeakMap(), records = new Set(), sessions = createGate();
  const cache = createCache(path => {
    if (!root.fcApp || typeof root.fcApp.request !== 'function') throw new Error('分析服务尚未就绪。');
    return root.fcApp.request(path);
  });
  let active = null, closeTimer = null, observer = null, installed = false, nextId = 0;
  function element(tag, className, text) { const result = doc.createElement(tag); if (className) result.className = className; if (text !== undefined) result.textContent = text; return result; }
  function button(text, className, action) { const result = element('button', className, text); result.type = 'button'; result.addEventListener('click', action); return result; }
  function svgNode(tag, attributes = {}, text) { const result = doc.createElementNS('http://www.w3.org/2000/svg', tag); Object.entries(attributes).forEach(([name, value]) => result.setAttribute(name, String(value))); if (text !== undefined) result.textContent = text; return result; }
  function svgChart(label) { const svg = svgNode('svg', { viewBox: '0 0 400 190', role: 'img', 'aria-label': label }); svg.append(svgNode('title', {}, label)); return svg; }
  function label(svg, x, y, text, anchor = 'middle') { svg.append(svgNode('text', { x, y, 'text-anchor': anchor, class: 'fc-metric-axis-label' }, text)); }
  function unit(options) { return options.unit || options.source && typeof options.source === 'object' && options.source.unit || ''; }
  function numberText(value, options) { const suffix = unit(options); return finite(value) === null ? '未提供' : `${format(value)}${suffix && !['count', 'number', 'rating'].includes(suffix) ? ` ${suffix}` : ''}`; }
  function axis(svg, range) {
    const baseline = chartY(0, range);
    svg.append(svgNode('line', { x1: 42, x2: 388, y1: baseline, y2: baseline, class: 'fc-metric-axis' }));
    label(svg, 34, 23, format(range.max), 'end'); label(svg, 34, 153, format(range.min), 'end');
    if (range.min < 0 && range.max > 0) label(svg, 34, baseline + 4, '0', 'end');
  }
  function rowTitle(row, options) { return `${row.label || row.date || '比赛'}${row.minutes == null ? '' : ` · ${format(row.minutes)} 分钟`} · ${numberText(row.value, options)}${finite(row.reference) === null ? '' : ` · ${options.referenceLabel || '参考'} ${numberText(row.reference, options)}`}`; }
  function drawSeries(options) {
    const series = Array.isArray(options.series) ? options.series : [];
    const paired = series.some(row => finite(row.reference) !== null);
    const values = series.flatMap(row => paired ? [row.value, row.reference] : [row.value]);
    const range = chartRange(values);
    const area = element('div', 'fc-metric-visual');
    if (!series.length || !range) { area.append(element('p', 'fc-metric-empty', '此指标没有可用的逐场记录。')); return area; }
    const svg = svgChart(paired ? `${options.label}与${options.referenceLabel || '参考'}逐场对照` : `${options.label}逐场记录`); axis(svg, range);
    const width = 340 / series.length, baseline = chartY(0, range), events = /^(goals|fplAssists|yellowCards|redCards|ownGoals|penaltiesSaved|penaltiesMissed|FPL_GOALS|FPL_ASSISTS|FPL_YELLOW_CARDS|FPL_RED_CARDS)$/.test(options.metric);
    series.forEach((row, index) => {
      const x = 46 + width * (index + .5), value = finite(row.value), reference = finite(row.reference), group = svgNode('g'); group.append(svgNode('title', {}, rowTitle(row, options)));
      if (paired) {
        if (value !== null && reference !== null) group.append(svgNode('line', { x1: x, x2: x, y1: chartY(value, range), y2: chartY(reference, range), class: 'fc-metric-pair-line' }));
        if (reference !== null) group.append(svgNode('circle', { cx: x, cy: chartY(reference, range), r: 3, class: 'fc-metric-reference' }));
        if (value !== null) group.append(svgNode('circle', { cx: x, cy: chartY(value, range), r: 3.5, class: 'fc-metric-dot' }));
      } else if (value !== null) {
        const y = chartY(value, range); group.append(svgNode('rect', { x: x - Math.max(1, width * .31), y: Math.min(y, baseline), width: Math.max(2, width * .62), height: Math.max(value === 0 ? 1.5 : 0, Math.abs(baseline - y)), rx: 1, class: value < 0 ? 'fc-metric-bar negative' : 'fc-metric-bar' }));
        if (events && value > 0) group.append(svgNode('circle', { cx: x, cy: y - 3, r: 2.5, class: 'fc-metric-event' }));
      }
      if (value === null && (!paired || reference === null)) group.append(svgNode('path', { d: `M${x - 2},158l4,4m-4,0l4,-4`, class: 'fc-metric-missing' }));
      if (index === 0 || index === series.length - 1 || (series.length > 6 && index === Math.floor(series.length / 2))) label(svg, x, 180, row.label || row.date && String(row.date).slice(5, 10) || String(index + 1), index === 0 ? 'start' : index === series.length - 1 ? 'end' : 'middle');
      svg.append(group);
    });
    area.append(svg);
    if (paired) { const legend = element('div', 'fc-metric-legend'); legend.append(element('span', 'actual', options.label), element('span', 'reference', options.referenceLabel || '参考')); area.append(legend); }
    const details = element('details', 'fc-metric-details'); details.append(element('summary', '', '逐场明细'));
    const table = element('table'); const head = element('thead'), tr = element('tr'); ['比赛', '分钟', options.label, ...(paired ? [options.referenceLabel || '参考'] : [])].forEach(text => tr.append(element('th', '', text))); head.append(tr); table.append(head);
    const body = element('tbody'); series.forEach(row => { const line = element('tr'); [row.label || row.date || '未标日期', format(row.minutes), numberText(row.value, options), ...(paired ? [numberText(row.reference, options)] : [])].forEach(text => line.append(element('td', '', text))); body.append(line); }); table.append(body); details.append(table); area.append(details);
    if (series.some(row => finite(row.value) === null)) area.append(element('p', 'fc-metric-note', '× 为未提供，保留缺口。'));
    return area;
  }
  function drawAbility(options) {
    const area = element('div', 'fc-metric-visual'), value = finite(options.value);
    if (value === null) { area.append(element('p', 'fc-metric-empty', '此能力值未提供。')); return area; }
    if (value < 0 || value > 100) { area.append(element('p', 'fc-metric-empty', '此字段不在 0–100 能力范围内。')); return area; }
    const svg = svgChart(`${options.label}：${format(value)}，量表 0 至 100`);
    svg.append(svgNode('rect', { x: 20, y: 64, width: 360, height: 24, rx: 12, class: 'fc-metric-track' }));
    if (value > 0) svg.append(svgNode('rect', { x: 20, y: 64, width: 360 * value / 100, height: 24, rx: 12, class: 'fc-metric-bar' }));
    svg.append(svgNode('line', { x1: 20 + value * 3.6, x2: 20 + value * 3.6, y1: 56, y2: 96, class: 'fc-metric-current-line' }));
    [0, 25, 50, 75, 100].forEach(tick => label(svg, 20 + tick * 3.6, 120, String(tick)));
    label(svg, 200, 158, 'FC 游戏能力 · 0–100'); area.append(svg); return area;
  }
  function drawDistribution(data, options) {
    const points = Array.isArray(data.points) ? data.points.filter(point => finite(point.x) !== null) : [];
    const area = element('div', 'fc-metric-visual');
    if (!points.length) { area.append(element('p', 'fc-metric-empty', '当前条件下没有可用的分布样本。')); return area; }
    if (options.domain === 'GAME' && points.some(point => Number(point.x) < 0 || Number(point.x) > 100)) throw new Error('分布包含超出 0–100 刻度的能力值。');
    const range = options.domain === 'GAME' ? { min: 0, max: 100 } : chartRange(points.map(point => point.x), false);
    const buckets = histogram(points.map(point => point.x), range), maxCount = Math.max(...buckets.map(bucket => bucket.count), 1);
    const svg = svgChart(`${options.label}在${options.position ? '同位置' : '当前目录'}球员中的分布，${points.length} 人`);
    buckets.forEach((bucket, index) => { const h = bucket.count / maxCount * 114, bar = svgNode('rect', { x: 42 + index * 34.2, y: 150 - h, width: 29, height: h, rx: 2, class: 'fc-metric-histogram' }); bar.append(svgNode('title', {}, `${format(bucket.min)} 至 ${format(bucket.max)}：${bucket.count} 人`)); svg.append(bar); });
    svg.append(svgNode('line', { x1: 40, x2: 388, y1: 150, y2: 150, class: 'fc-metric-axis' }));
    [range.min, (range.min + range.max) / 2, range.max].forEach((value, index) => label(svg, 42 + (value - range.min) / (range.max - range.min) * 342, 174, format(value), index === 0 ? 'start' : index === 2 ? 'end' : 'middle'));
    const selected = points.find(point => String(point.id) === String(options.playerId)), median = finite(data.summary && data.summary.medianX);
    if (median !== null) { const x = 42 + (median - range.min) / (range.max - range.min) * 342; svg.append(svgNode('line', { x1: x, x2: x, y1: 28, y2: 150, class: 'fc-metric-median-line' })); }
    if (selected) { const x = 42 + (Number(selected.x) - range.min) / (range.max - range.min) * 342; svg.append(svgNode('line', { x1: x, x2: x, y1: 20, y2: 150, class: 'fc-metric-current-line' })); svg.append(svgNode('circle', { cx: x, cy: 20, r: 4, class: 'fc-metric-dot' })); }
    const legend = element('div', 'fc-metric-legend'); legend.append(element('span', 'actual', '本球员'), element('span', 'reference', '中位数'));
    const facts = element('div', 'fc-metric-distribution-facts');
    const fact = (label, value) => { const item = element('div'); item.append(element('span', '', label), element('strong', '', value)); return item; };
    const percentile = fact('百分位', selected && finite(selected.percentileX) !== null ? `${format(selected.percentileX)}%` : '未提供'); percentile.title = '按数值升序计算，不表示越高越好';
    facts.append(fact('样本', `${points.length} 人`), fact('中位数', numberText(median, options)), percentile);
    area.append(svg, legend, facts);
    if (!selected) area.append(element('p', 'fc-metric-note', '该球员未纳入当前样本。'));
    const coverage = selected && selected.coverageX;
    if (coverage) {
      const detail = sourceDetails({ ...options, source: coverage }); detail.querySelector('summary').textContent = '本球员样本覆盖'; area.append(detail);
      if (coverage.quality === 'PARTIAL') area.append(element('p', 'fc-metric-note', '本值仅覆盖部分来源记录。'));
    }
    return area;
  }
  function sourceDetails(options) {
    const details = element('details', 'fc-metric-details'); details.append(element('summary', '', '来源与覆盖'));
    const source = options.source;
    if (typeof source === 'string') details.append(element('p', '', source));
    else if (source && typeof source === 'object') {
      const labels = { sourceDefinition: '来源', definition: '定义', definitionVersion: '定义版本', quality: '质量', knownRows: '有值记录', totalRows: '总记录', observedRows: '观察记录', minutes: '上场分钟', unit: '单位', availability: '可用性' };
      const quality = { AVAILABLE: '已提供', PARTIAL: '部分数据', UNKNOWN: '未知', NOT_PROVIDED: '未提供', NOT_APPLICABLE: '不适用' };
      Object.entries(labels).forEach(([key, label]) => { const value = source[key]; if (value !== null && value !== undefined && value !== '' && typeof value !== 'object') details.append(element('p', '', `${label}：${quality[value] || value}`)); });
    }
    if (!details.querySelector('p')) details.append(element('p', '', options.domain === 'GAME' ? '当前 FC 游戏快照；仅展示已解释能力字段。' : '当前现实发布版本；空值保持未提供。'));
    return details;
  }
  function cancelClose() { if (closeTimer !== null) root.clearTimeout(closeTimer); closeTimer = null; }
  function close(restoreFocus = false) {
    cancelClose(); sessions.invalidate();
    if (!active) return;
    const previous = active; active = null; previous.gate.invalidate(); previous.record.dwell.cancel();
    previous.record.button.setAttribute('aria-expanded', 'false'); previous.panel.remove();
    if (restoreFocus && previous.record.button.isConnected) previous.record.button.focus({ preventScroll: true });
  }
  function scheduleClose(session) {
    cancelClose();
    if (session && !session.pinned) closeTimer = root.setTimeout(() => { closeTimer = null; if (active === session && !session.pinned) close(); }, CLOSE_WAIT);
  }
  function pin(session) {
    if (active !== session) return;
    cancelClose(); session.pinned = true; session.pin.setAttribute('aria-pressed', 'true'); session.pin.textContent = '已固定';
  }
  function place(session) {
    if (active !== session || !session.record.element.isConnected) { if (active === session) close(); return; }
    const viewport = { width: root.visualViewport && root.visualViewport.width || root.innerWidth, height: root.visualViewport && root.visualViewport.height || root.innerHeight };
    const panel = session.panel; panel.style.width = `${Math.min(420, Math.max(0, viewport.width - 24))}px`; panel.style.maxHeight = `${Math.max(0, viewport.height - 24)}px`;
    const result = positionPanel(session.record.element.getBoundingClientRect(), panel.getBoundingClientRect(), viewport);
    panel.style.left = `${result.x}px`; panel.style.top = `${result.y}px`; panel.style.width = `${result.width}px`; panel.style.maxHeight = `${result.maxHeight}px`; panel.dataset.placement = result.placement;
  }
  function failureMessage(error) { return root.fcApp && root.fcApp.failureMessage ? root.fcApp.failureMessage(error) : error && error.message || '分布数据读取失败。'; }
  async function distribution(session, fresh = false) {
    const ticket = session.gate.begin(); session.body.replaceChildren(element('p', 'fc-metric-loading', '正在读取球员分布…')); place(session);
    try {
      const response = await cache.get(session.options, fresh);
      if (active !== session || !session.gate.current(ticket) || session.mode !== 'distribution' || !session.record.element.isConnected) return;
      const data = response.data || {}, definition = (Array.isArray(data.metrics) ? data.metrics.find(metric => metric.code === session.options.metric) : data.metrics && (data.metrics.x || data.metrics[session.options.metric])) || Array.isArray(data.axes) && data.axes[0];
      const options = { ...session.options, unit: definition && definition.unit || session.options.unit };
      if (definition && definition.unit) { session.options.unit = definition.unit; session.valueNumber.textContent = numberText(session.options.value, options); }
      session.body.replaceChildren(drawDistribution(data, options));
      if (Array.isArray(response.warnings) && response.warnings.length) session.body.append(element('p', 'fc-metric-note', response.warnings.join('；')));
    } catch (error) {
      if (active !== session || !session.gate.current(ticket) || session.mode !== 'distribution') return;
      const message = element('p', 'fc-metric-error', failureMessage(error)); message.setAttribute('role', 'alert');
      session.body.replaceChildren(message, button('重试', 'fc-metric-retry', () => distribution(session, true)));
    }
    if (active === session && session.gate.current(ticket)) place(session);
  }
  function selectMode(session, mode) {
    if (active !== session) return;
    session.mode = mode; session.gate.invalidate();
    session.tabs.forEach(tab => { const selected = tab.dataset.mode === mode; tab.classList.toggle('active', selected); tab.setAttribute('aria-selected', String(selected)); tab.tabIndex = selected ? 0 : -1; });
    session.body.setAttribute('aria-labelledby', `${session.panel.id}-${mode}-tab`);
    if (mode === 'distribution') distribution(session);
    else { session.body.replaceChildren(session.options.domain === 'GAME' ? drawAbility(session.options) : drawSeries(session.options)); place(session); }
  }
  function open(record, pinned = false, focus = false) {
    if (!record || record.destroyed || !record.element.isConnected) return;
    record.wasConnected = true; record.dwell.cancel(); cancelClose();
    if (active && active.record === record) { if (pinned) pin(active); if (focus) active.panel.focus({ preventScroll: true }); return; }
    close();
    const options = { ...record.options }, panel = element('section', 'fc-metric-popover'); panel.id = `fc-metric-popover-${++nextId}`; panel.tabIndex = -1; panel.setAttribute('role', 'dialog'); panel.setAttribute('aria-modal', 'false');
    const session = { record, options, panel, pinned, mode: 'series', gate: createGate(), tabs: [], serial: sessions.begin() }; active = session;
    const heading = element('header', 'fc-metric-header'), titleWrap = element('div', 'fc-metric-heading-copy');
    const name = element('p', 'fc-metric-player', options.name || '球员'); name.title = options.name || '';
    const title = element('h3', '', options.label || options.metric); title.id = `${panel.id}-title`; panel.setAttribute('aria-labelledby', title.id);
    titleWrap.append(name, title); const controls = element('div', 'fc-metric-controls');
    session.pin = button(pinned ? '已固定' : '固定', 'fc-metric-pin', () => { if (session.pinned) { session.pinned = false; session.pin.textContent = '固定'; session.pin.setAttribute('aria-pressed', 'false'); } else pin(session); }); session.pin.setAttribute('aria-pressed', String(pinned));
    const dismiss = button('×', 'fc-metric-close', () => close(true)); dismiss.setAttribute('aria-label', '关闭指标图表'); controls.append(session.pin, dismiss); heading.append(titleWrap, controls);
    const value = element('div', 'fc-metric-value'); session.valueNumber = element('strong', '', numberText(options.value, options)); value.append(session.valueNumber, element('span', '', options.domain === 'GAME' ? 'FC 游戏能力' : options.source && typeof options.source === 'object' && options.source.sourceDefinition || typeof options.source === 'string' && options.source || '现实赛季指标'));
    const nav = element('div', 'fc-metric-tabs'); nav.setAttribute('role', 'tablist'); nav.setAttribute('aria-label', '图表视图');
    [['series', options.domain === 'GAME' ? '能力值' : '逐场表现'], ['distribution', options.position ? '同位置分布' : '球员分布']].forEach(([mode, text], index) => {
      const tab = button(text, '', () => selectMode(session, mode)); tab.dataset.mode = mode; tab.id = `${panel.id}-${mode}-tab`; tab.setAttribute('role', 'tab'); tab.setAttribute('aria-controls', `${panel.id}-body`);
      tab.addEventListener('keydown', event => { if (!['ArrowLeft', 'ArrowRight', 'Home', 'End'].includes(event.key)) return; event.preventDefault(); const target = event.key === 'Home' ? 0 : event.key === 'End' ? 1 : 1 - index; selectMode(session, session.tabs[target].dataset.mode); session.tabs[target].focus(); });
      session.tabs.push(tab); nav.append(tab);
    });
    session.body = element('div', 'fc-metric-body'); session.body.id = `${panel.id}-body`; session.body.setAttribute('role', 'tabpanel'); session.body.setAttribute('aria-live', 'polite');
    panel.append(heading, value, nav, session.body, sourceDetails(options)); doc.body.append(panel);
    record.button.setAttribute('aria-expanded', 'true'); record.button.setAttribute('aria-controls', panel.id);
    panel.addEventListener('pointerenter', cancelClose); panel.addEventListener('pointerleave', () => scheduleClose(session));
    panel.addEventListener('focusin', cancelClose); panel.addEventListener('focusout', event => { if (!panel.contains(event.relatedTarget) && event.relatedTarget !== record.button) scheduleClose(session); });
    panel.addEventListener('pointerdown', event => { if (!event.target.closest('.fc-metric-pin,.fc-metric-close')) pin(session); });
    selectMode(session, 'series'); if (focus) panel.focus({ preventScroll: true });
  }
  function destroyRecord(record) {
    if (!record || record.destroyed) return;
    record.destroyed = true; record.dwell.cancel(); root.clearTimeout(record.orphanTimer);
    if (active && active.record === record) close();
    record.listeners.forEach(([type, listener]) => record.element.removeEventListener(type, listener));
    record.button.remove(); record.element.classList.remove('fc-metric-target'); records.delete(record); bindings.delete(record.element);
  }
  function install() {
    if (installed) return; installed = true;
    doc.addEventListener('keydown', event => { if (event.key === 'Escape' && active) { event.preventDefault(); close(true); } });
    doc.addEventListener('pointerdown', event => { if (active && !active.panel.contains(event.target) && !active.record.element.contains(event.target)) close(); }, true);
    doc.addEventListener('scroll', event => { if (active && active.panel.contains(event.target)) return; records.forEach(record => record.dwell.cancel()); close(); }, true);
    root.addEventListener('resize', () => { records.forEach(record => record.dwell.cancel()); if (active) place(active); });
    ['fc:navigate', 'fc:release', 'release_changed', 'fc:release_changed'].forEach(name => root.addEventListener(name, () => { records.forEach(record => record.dwell.cancel()); if (name !== 'fc:navigate') cache.clear(); close(); }));
    if (root.MutationObserver) {
      observer = new root.MutationObserver(() => records.forEach(record => { if (record.element.isConnected) record.wasConnected = true; else if (record.wasConnected) destroyRecord(record); }));
      observer.observe(doc.body, { childList: true, subtree: true });
    }
  }
  function attach(target, options) {
    const noop = { destroy() {}, update() {}, open() {} };
    if (!doc || !target || typeof target.addEventListener !== 'function' || !options || !['REAL', 'GAME'].includes(options.domain) || !options.playerId || !options.metric) return noop;
    if (target.matches && target.matches('button,a,input,select,textarea')) return noop;
    const old = bindings.get(target); if (old) destroyRecord(old);
    install();
    const record = { element: target, options: { ...options }, listeners: [], wasConnected: target.isConnected, destroyed: false };
    record.dwell = createDwell(() => { if ((!active || !active.pinned) && (!active || active.record !== record)) open(record); });
    record.button = button('', 'fc-metric-trigger', () => open(record, true, true)); record.button.setAttribute('aria-label', `查看${options.label || options.metric}图表`); record.button.setAttribute('aria-haspopup', 'dialog'); record.button.setAttribute('aria-expanded', 'false');
    const icon = svgNode('svg', { viewBox: '0 0 20 20', width: 16, height: 16, 'aria-hidden': 'true', focusable: 'false' }); icon.append(svgNode('path', { d: 'M3 3v14h14M6 13V9m4 4V5m4 8V7', fill: 'none', 'stroke-width': 1.7, 'stroke-linecap': 'round' })); record.button.append(icon);
    const listen = (type, handler) => { target.addEventListener(type, handler); record.listeners.push([type, handler]); };
    listen('pointerenter', event => { if (event.pointerType === 'touch' || event.pointerType === 'pen') return; if (active && active.record === record) cancelClose(); else record.dwell.enter({ x: event.clientX, y: event.clientY }); });
    listen('pointermove', event => { if (event.pointerType !== 'touch' && event.pointerType !== 'pen') record.dwell.move({ x: event.clientX, y: event.clientY }); });
    listen('pointerleave', event => { record.dwell.cancel(); if (active && active.record === record && !active.panel.contains(event.relatedTarget)) scheduleClose(active); });
    listen('click', event => { if (active && active.record === record && !record.button.contains(event.target)) pin(active); });
    target.classList.add('fc-metric-target'); target.append(record.button); bindings.set(target, record); records.add(record);
    record.orphanTimer = root.setTimeout(() => { if (!target.isConnected) destroyRecord(record); }, 5000);
    return { destroy: () => destroyRecord(record), update(next) { if (record.destroyed) return; if (active && active.record === record) close(); record.options = { ...record.options, ...next }; record.button.setAttribute('aria-label', `查看${record.options.label || record.options.metric}图表`); }, open: () => open(record, true, true) };
  }
  return { attach, close, destroyAll() { [...records].forEach(destroyRecord); cache.clear(); }, utils: { finite, format, createDwell, createGate, chartRange, chartY, histogram, positionPanel, distributionKey, distributionQuery, createCache } };
}));
