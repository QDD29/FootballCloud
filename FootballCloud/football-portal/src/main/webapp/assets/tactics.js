// 用途：体系适配页，把阵容属性与英超逐场表现折算成各阵型的适格度。
(() => {
  'use strict';
  const app = window.fcApp, model = window.fcTacticsModel, root = document.getElementById('tactics-root');
  if (!app || !model || !root) return;

  const STORAGE_KEY = 'fc-tactics-save-v1';
  const REAL_CACHE = 'fc-tactics-real-v1:';
  const REAL_TTL = 60 * 60 * 1000;
  const state = {
    active: false, mounted: false, serial: 0, loading: false,
    saves: [], saveId: '', scenarioId: '', actingClub: '', formation: '',
    players: [], subjectRefs: new Map(), real: new Map(),
    data: null, systemId: null, slotKey: null, status: '', error: '',
    enrichSerial: 0, coverage: { total: 0, matched: 0, real: 0 }
  };
  const el = {};

  const tag = (name, className, text) => { const element = document.createElement(name); if (className) element.className = className; if (text !== undefined && text !== null) element.textContent = String(text); return element; };
  const button = (label, className, action) => { const element = tag('button', className, label); element.type = 'button'; element.addEventListener('click', action); return element; };
  const failure = error => (app.failureMessage ? app.failureMessage(error) : String(error && error.message || error));
  const query = values => { const params = new URLSearchParams(); Object.entries(values).forEach(([key, value]) => { if (value !== undefined && value !== null && value !== '') params.set(key, value); }); return params.toString(); };

  function readSavePreference() {
    try { const saved = JSON.parse(localStorage.getItem(STORAGE_KEY) || 'null'); return saved && typeof saved.saveId === 'string' ? saved.saveId : ''; } catch (_) { return ''; }
  }
  function writeSavePreference(saveId) {
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify({ saveId })); } catch (_) { /* 本地偏好可缺省。 */ }
  }
  function cachedReal(id) {
    try {
      const raw = sessionStorage.getItem(REAL_CACHE + id); if (!raw) return null;
      const parsed = JSON.parse(raw);
      if (!parsed || typeof parsed.at !== 'number' || Date.now() - parsed.at > REAL_TTL) return null;
      return parsed.value || null;
    } catch (_) { return null; }
  }
  function cacheReal(id, value) {
    try { sessionStorage.setItem(REAL_CACHE + id, JSON.stringify({ at: Date.now(), value })); } catch (_) { /* 缓存可缺省。 */ }
  }

  // 草皮标线：中线、中圈、两端禁区与小禁区、点球点与弧线，纯装饰不参与读屏。
  const PITCH_MARKS = ['pitch-half', 'pitch-center', 'pitch-spot', 'pitch-box is-top', 'pitch-box is-bottom',
    'pitch-goal is-top', 'pitch-goal is-bottom', 'pitch-spot is-top', 'pitch-spot is-bottom', 'pitch-arc is-top', 'pitch-arc is-bottom'];
  function pitchMarkings() {
    const lines = tag('div', 'tactics-pitch-lines');
    lines.setAttribute('aria-hidden', 'true');
    PITCH_MARKS.forEach(name => lines.append(tag('span', name)));
    return lines;
  }

  function mount() {
    if (state.mounted) return;
    state.mounted = true;
    const shell = tag('div', 'tactics-shell');
    const head = tag('header', 'tactics-head');
    const copy = tag('div', 'tactics-head-copy');
    copy.append(tag('span', 'tactics-kicker', '战术'), tag('h1', 'tactics-title', '体系适配'));
    const controls = tag('div', 'tactics-controls');
    el.save = tag('select', 'tactics-save'); el.save.setAttribute('aria-label', '选择阵容方案');
    el.save.addEventListener('change', () => { state.saveId = el.save.value; writeSavePreference(state.saveId); load(); });
    el.refresh = button('↻ 更新', 'quiet-button', () => load());
    el.meta = tag('span', 'tactics-meta');
    controls.append(el.save, el.refresh, el.meta);
    head.append(copy, controls);

    el.status = tag('p', 'tactics-status');
    el.status.setAttribute('role', 'status');

    const grid = tag('div', 'tactics-grid');
    const rankPanel = tag('section', 'tactics-panel tactics-rank-panel');
    rankPanel.append(tag('h2', 'tactics-panel-title', '体系排名'));
    el.rank = tag('div', 'tactics-rank');
    el.rank.append(tag('p', 'tactics-empty', '选择或新建一份阵容方案后，这里会给出各体系的适配分与薄弱位置。'));
    rankPanel.append(el.rank);

    const boardPanel = tag('section', 'tactics-panel tactics-board-panel');
    el.boardTitle = tag('h2', 'tactics-panel-title', '首发位置');
    el.boardSub = tag('p', 'tactics-panel-note');
    el.pitch = tag('div', 'tactics-pitch');
    el.pitch.setAttribute('role', 'group');
    el.pitch.setAttribute('aria-label', '首发位置图');
    el.pitch.append(pitchMarkings());
    el.slots = tag('div', 'tactics-slots');
    el.pitch.append(el.slots, tag('p', 'tactics-pitch-empty', '选择阵容方案后，这里会排出首发位置与适格分'));
    const viewport = tag('div','tactics-viewport');
    viewport.tabIndex = 0;
    viewport.setAttribute('aria-label','阵型图');
    viewport.append(el.pitch);
    boardPanel.append(el.boardTitle, el.boardSub, viewport);

    el.detail = tag('section', 'tactics-detail');
    el.notes = tag('section', 'tactics-notes');

    grid.append(rankPanel, boardPanel);
    shell.append(head, el.status, grid, el.detail, el.notes);
    root.replaceChildren(shell);
  }

  function renderSaveOptions() {
    el.save.replaceChildren();
    if (!state.saves.length) { el.save.add(new Option('没有可用的阵容方案', '')); el.save.disabled = true; return; }
    el.save.disabled = false;
    state.saves.forEach(save => {
      const label = `${save.name || '未命名方案'}${save.teamName ? ` · ${save.teamName}` : ''}${save.formation ? ` · ${save.formation}` : ''}`;
      el.save.add(new Option(label, save.id));
    });
    el.save.value = state.saveId;
  }

  function renderStatus() {
    el.status.textContent = state.error || state.status || '';
    el.status.classList.toggle('error', Boolean(state.error));
  }

  function scoreClass(fit) { return fit >= 75 ? 'is-good' : fit >= 55 ? 'is-ok' : 'is-weak'; }

  function renderRank() {
    el.rank.replaceChildren();
    if (!state.data || !Array.isArray(state.data.systems) || !state.data.systems.length) { el.rank.append(tag('p', 'tactics-empty', '选择或新建一个阵容方案后，这里会给出各体系的适配打分与薄弱环节。')); return; }
    const best = state.data.best;
    state.data.systems.forEach(system => {
      const card = button('', `tactics-system${system.id === state.systemId ? ' is-active' : ''}`, () => {
        state.systemId = system.id; state.slotKey = null; state.enrichSerial = 0; renderRank(); renderPitch(); renderDetail(); renderNotes();
      });
      const line = tag('div', 'tactics-system-line');
      const name = tag('strong', 'tactics-system-name', system.label);
      if (system.id === best) name.append(tag('span', 'tactics-badge', '最适配'));
      line.append(name, tag('span', `tactics-score ${scoreClass(system.score)}`, String(system.score)));
      const bar = tag('div', 'tactics-bar'); const fill = tag('div', 'tactics-bar-fill'); fill.style.width = `${system.score}%`;
      fill.classList.add(scoreClass(system.score)); bar.append(fill);
      const facts = tag('div', 'tactics-facts');
      const offPosition = system.slots.filter(slot => slot.player && slot.familiarity < 0.9).length;
      facts.append(tag('span', '', `首发质量 ${system.quality}`), tag('span', '', offPosition ? `客串 ${offPosition} 人` : '全部首选位置'),
        tag('span', '', `深度 ${system.depth}`));
      card.append(line, bar, facts, tag('span', 'tactics-system-shape', system.shape));
      el.rank.append(card);
    });
  }

  // 头像优先用市场行带来的身份映射，取不到就退回姓首字母，不让位置卡空着。
  function photo(player) {
    const reference = state.subjectRefs.get(player.id) || '';
    const node = reference && window.fcMedia ? window.fcMedia.image('player', reference, player.name, 'tactics-slot-photo') : null;
    if (node instanceof HTMLElement) {
      if (node.tagName === 'IMG') node.alt = '';
      else node.setAttribute('aria-hidden', 'true');
      return node;
    }
    const initial = tag('span', 'tactics-slot-photo tactics-slot-initial', (player.name || '?').slice(0, 1).toUpperCase());
    initial.setAttribute('aria-hidden', 'true');
    return initial;
  }

  function renderPitch() {
    const stale = el.pitch.querySelector('.tactics-pitch-empty'); if (stale) stale.remove();
    const system = state.data && state.data.systems.find(item => item.id === state.systemId);
    el.slots.replaceChildren();
    if (!system || !Array.isArray(system.slots) || !system.slots.length) {
      el.boardTitle.textContent = '首发位置'; el.boardSub.textContent = '';
      el.pitch.append(tag('p', 'tactics-pitch-empty', '选择一份阵容方案后，这里会排出首发位置与适格分'));
      return;
    }
    el.boardTitle.textContent = `${system.label} 首发位置`;
    el.boardSub.textContent = `${system.shape}　适格分基于位置契合、属性权重与英超逐场表现。`;
    system.slots.forEach(slot => {
      const chip = button('', `tactics-slot ${slot.player ? scoreClass(slot.fit) : 'is-empty'}${state.slotKey === slot.key ? ' is-selected' : ''}`, () => {
        state.slotKey = slot.key; renderPitch(); renderDetail();
      });
      chip.style.setProperty('--x', `${(slot.x * 100).toFixed(2)}%`);
      chip.style.setProperty('--y', `${(slot.y * 100).toFixed(2)}%`);
      const title = tag('span', 'tactics-slot-role', slot.label);
      const name = tag('span', 'tactics-slot-name', slot.player ? slot.player.name : '缺人');
      const score = tag('span', 'tactics-slot-score', slot.player ? String(slot.fit) : '—');
      if (slot.player) chip.append(photo(slot.player));
      chip.append(title, name, score);
      chip.title = slot.player ? `${slot.player.name} · ${slot.label} · 适格 ${slot.fit}` : `${slot.label}没有可用球员`;
      el.slots.append(chip);
    });
  }

  function renderDetail() {
    el.detail.replaceChildren();
    const system = state.data && state.data.systems.find(item => item.id === state.systemId);
    if (!system) return;
    const slot = system.slots.find(item => item.key === state.slotKey) || system.weakest || system.slots[0];
    if (!slot) return;
    const head = tag('div', 'tactics-detail-head');
    head.append(tag('h3', 'tactics-detail-title', `${slot.label}${slot.player ? ` · ${slot.player.name}` : ''}`));
    head.append(tag('span', `tactics-score ${slot.player ? scoreClass(slot.fit) : 'is-empty'}`, slot.player ? String(slot.fit) : '—'));
    el.detail.append(head);
    if (!slot.player) {
      el.detail.append(tag('p', 'tactics-detail-empty', '这个位置在阵容里没有可用球员，先到我的空间补人或换体系。'));
      return;
    }
    const notes = [];
    const fam = slot.familiarity;
    notes.push(fam >= 1 ? '首选位置' : fam >= 0.94 ? '第二位置' : fam >= 0.8 ? '相邻位置客串' : fam >= 0.6 ? '跨位置客串' : '明显错位');
    const facts = tag('div', 'tactics-detail-facts');
    facts.append(tag('span', '', `位置契合 ${notes[0]}`), tag('span', '', `基础分 ${slot.base}`));
    if (slot.player.age) facts.append(tag('span', '', `${slot.player.age} 岁`));
    if (slot.player.position) facts.append(tag('span', '', slot.player.position));
    el.detail.append(facts);

    const bars = tag('div', 'tactics-groups');
    Object.keys(model.GROUPS).forEach(key => {
      if (!model.ROLES[slot.family] || model.ROLES[slot.family][key] === undefined) return;
      const value = slot.scores[key];
      const row = tag('div', 'tactics-group');
      row.append(tag('span', 'tactics-group-label', model.GROUPS[key].label));
      const track = tag('div', 'tactics-group-track'); const fill = tag('div', 'tactics-group-fill');
      fill.style.width = `${value === null ? 0 : Math.max(2, Math.min(100, value))}%`;
      fill.classList.add(value === null ? 'is-missing' : value >= 75 ? 'is-good' : value >= 60 ? 'is-ok' : 'is-weak');
      track.append(fill);
      row.append(track, tag('span', 'tactics-group-value', value === null ? '—' : String(Math.round(value))));
      bars.append(row);
    });
    el.detail.append(bars);

    const real = slot.player.real;
    const realBox = tag('div', 'tactics-real');
    if (real) {
      realBox.append(tag('strong', '', '英超表现'), tag('span', '', `${real.appearances ?? 0} 场 · ${real.timePlayed ?? 0} 分钟`),
        tag('span', '', `${real.goals ?? 0} 球 ${real.assists ?? 0} 助`), tag('span', '', `每 90 分钟参与 ${(real.per90 ?? 0).toFixed(2)}`));
      if (slot.form) realBox.append(tag('span', '', `状态系数 ${slot.form.form.toFixed(2)}`));
    } else {
      realBox.append(tag('strong', '', '英超表现'), tag('span', '', '这名球员没有可用的逐场比赛数据，适格分只按属性计算。'));
    }
    el.detail.append(realBox);
  }

  function renderNotes() {
    el.notes.replaceChildren();
    const system = state.data && state.data.systems.find(item => item.id === state.systemId);
    if (!system) return;
    const head = tag('div', 'tactics-notes-head');
    head.append(tag('h2', 'tactics-panel-title', '结论'), tag('span', 'tactics-notes-coverage',
      `阵容 ${state.data.counts.squad} 人 · 参与评分 ${state.data.counts.rated} 人 · 有英超记录 ${state.data.counts.real} 人`));
    el.notes.append(head);
    const list = tag('ul', 'tactics-note-list');
    system.notes.forEach(note => list.append(tag('li', `tactics-note is-${note.level}`, note.text)));
    if (state.data.counts.unrated) list.append(tag('li', 'tactics-note is-muted', `${state.data.counts.unrated} 人缺少 FC 属性，未参与评分。`));
    el.notes.append(list);
  }

  function toPlayer(row) {
    const attributes = {};
    Object.entries(row.simulatedAttributes || {}).forEach(([key, value]) => { const parsed = Number(value); if (value != null && value !== '' && Number.isFinite(parsed)) attributes[key] = parsed; });
    return {
      id: row.id, name: row.name || row.id, position: row.position || '', age: row.age || null,
      primaryPosition: row.primaryPosition || row.position || '', secondaryPositions: Array.isArray(row.secondaryPositions) ? row.secondaryPositions : [],
      attributes, real: state.real.get(row.id) || null
    };
  }

  function recompute() {
    state.data = model.evaluate(state.players.map(toPlayer), { preferred: state.formation });
    if (!state.systemId || !state.data.systems.some(system => system.id === state.systemId)) state.systemId = state.data.best;
    state.status = state.data.counts.rated
      ? `按 ${state.data.counts.rated} 名有属性的球员评估 ${state.data.systems.length} 套体系。`
      : '这份方案里的球员还没有 FC 属性，无法评估体系。';
    renderStatus(); renderRank(); renderPitch(); renderDetail(); renderNotes();
    el.meta.textContent = `${state.players.length} 人${state.coverage.real ? ` · 英超记录 ${state.coverage.real} 人` : ''}`;
  }

  async function pool(items, limit, worker) {
    let index = 0;
    const runners = Array.from({ length: Math.min(limit, items.length) }, async () => {
      while (index < items.length) { const item = items[index]; index += 1; await worker(item); }
    });
    await Promise.all(runners);
  }

  async function loadRealStats(serial) {
    const release = app.getRelease() || {};
    if (!release.releaseId) return;
    const targets = state.players.filter(player => {
      const ref = state.subjectRefs.get(player.id);
      return ref && String(ref).startsWith('REAL:PL:PLAYER:') && !state.real.has(player.id);
    });
    if (!targets.length) return;
    let changed = false;
    await pool(targets.slice(0, 24), 4, async player => {
      const ref = state.subjectRefs.get(player.id);
      try {
        let stats = cachedReal(release.releaseId + ':' + ref);
        if (!stats) {
          const response = await app.request(`/players/${encodeURIComponent(ref)}/statistics?releaseId=${encodeURIComponent(release.releaseId)}`);
          const data = response && response.data || {};
          const seasons = Array.isArray(data.plSeasonObservations) ? data.plSeasonObservations.slice() : [];
          seasons.sort((left, right) => String(right.seasonId).localeCompare(String(left.seasonId)));
          const latest = seasons[0] || (() => {
            const matches = (data.playerMatches || []).filter(match => Number(match.minutes) > 0);
            if (!matches.length) return null;
            const sum = key => matches.reduce((total, match) => total + (Number(match[key]) || 0), 0);
            return {appearances:matches.length, timePlayed:sum('minutes'), plGoals:sum('goals'), plGoalAssists:sum('fplAssists')};
          })();
          if (!latest) return;
          stats = { appearances: latest.appearances, timePlayed: latest.timePlayed, goals: latest.plGoals, assists: latest.plGoalAssists };
          cacheReal(release.releaseId + ':' + ref, stats);
        }
        if (serial !== state.serial) return;
        const minutes = Number(stats.timePlayed) || 0;
        const per90 = minutes > 0 ? ((Number(stats.goals) || 0) + (Number(stats.assists) || 0)) * 90 / minutes : 0;
        state.real.set(player.id, { ...stats, per90 });
        changed = true;
      } catch (_) { /* 单名球员缺数据不影响整体评估。 */ }
    });
    if (!changed || serial !== state.serial) return;
    state.coverage.real = state.real.size;
    recompute();
  }

  async function load() {
    mount();
    const serial = ++state.serial;
    state.players = []; state.data = null; state.slotKey = '';
    el.rank.replaceChildren(); el.slots.replaceChildren(); el.detail.replaceChildren(); el.notes.replaceChildren();
    el.meta.textContent = ''; el.boardSub.textContent = '';
    state.loading = true; state.error = ''; state.status = '正在读取阵容方案…';
    state.real.clear(); state.subjectRefs.clear(); state.coverage = { total: 0, matched: 0, real: 0 };
    renderStatus();
    try {
      const response = await app.request('/me/lineup-saves');
      if (serial !== state.serial) return;
      const all = Array.isArray(response && response.data) ? response.data : [];
      state.saves = all.filter(save => save && typeof save.id === 'string' && save.saveManaged === true && save.contextId && save.actingClub);
      if (!state.saves.length) {
        el.rank.replaceChildren(tag('p', 'tactics-empty', '还没有可用的阵容方案，创建或启用一份后，这里会列出各体系的适配分与薄弱位置。'));
        el.slots.replaceChildren();
        if (!el.pitch.querySelector('.tactics-pitch-empty')) el.pitch.append(tag('p', 'tactics-pitch-empty', '选择阵容方案后，这里会排出首发位置与适格分'));
        el.detail.replaceChildren(); el.notes.replaceChildren();
        el.boardTitle.textContent = '首发位置'; el.boardSub.textContent = '';
        renderSaveOptions(); el.meta.textContent = '';
        state.status = all.length ? '这些阵容方案还没有启用预算与合同，先到「我的空间」启用后再看体系适配。' : '还没有阵容方案，先到「我的空间」创建一份。';
        renderStatus();
        return;
      }
      renderSaveOptions();
      const preferred = state.saveId || readSavePreference();
      state.saveId = state.saves.some(save => save.id === preferred) ? preferred : state.saves[0].id;
      const save = state.saves.find(item => item.id === state.saveId) || state.saves[0];
      state.scenarioId = save.contextId; state.actingClub = save.actingClub; state.formation = save.formation || '';
      el.save.value = state.saveId;

      state.status = '正在读取阵容名单…'; renderStatus();
      const roster = await app.request(`/scenarios/${encodeURIComponent(state.scenarioId)}/roster?${query({ actingClub: state.actingClub, page: 1, pageSize: 100 })}`);
      if (serial !== state.serial) return;
      state.players = (Array.isArray(roster && roster.data) ? roster.data : []).filter(player => player && player.id);
      for (const player of state.players) {
        const ref = player.playerProfile?.realPlayerId || player.playerProfile?.portraitId;
        if (ref) state.subjectRefs.set(player.id, ref);
      }
      state.coverage.total = state.players.length;
      if (!state.players.length) {
        state.error = '这份方案还没有球员，先在我的空间选择首发与替补。';
        renderStatus(); return;
      }
      state.systemId = null;
      recompute();
      loadRealStats(serial);
    } catch (error) {
      if (serial !== state.serial) return;
      if (error && (error.status === 401 || error.code === 'UNAUTHENTICATED')) {
        state.error = ''; state.status = '登录后可以查看自己阵容的体系适配。';
      } else {
        state.status = ''; state.error = failure(error);
      }
      renderStatus();
    }
  }

  window.addEventListener('fc:navigate', event => {
    const active = Boolean(event.detail && event.detail.view === 'tactics');
    if (active && !state.active) { state.active = true; load(); }
    else if (!active) state.active = false;
  });

  window.addEventListener('fc:session', () => {
    ++state.serial;
    state.saveId = ''; state.saves = []; state.players = []; state.data = null;
    state.real.clear(); state.subjectRefs.clear();
    renderSaveOptions();
    el.slots.replaceChildren(); el.rank.replaceChildren(); el.notes.replaceChildren(); el.detail.replaceChildren();
    if (state.active) load();
  });
  window.addEventListener('fc:release', () => { if (state.active) load(); });
  mount();
  if (document.documentElement.dataset.workspaceView === 'tactics') { state.active = true; load(); }
})();
