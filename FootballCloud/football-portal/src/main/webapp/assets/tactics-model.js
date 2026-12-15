// 用途：按 FC 属性、位置与英超逐场表现计算阵容对各体系的适格度。纯函数，无 DOM 依赖。
(() => {
  'use strict';

  // FC 26 已审定的属性代码分组。缺失的属性在分组内自动跳过，不按 0 分处理。
  const GROUPS = {
    speed: { label: '速度', codes: ['acceleration', 'sprintspeed'] },
    agility: { label: '灵活', codes: ['agility', 'balance', 'reactions', 'composure'] },
    shooting: { label: '射门', codes: ['finishing', 'shotpower', 'longshots', 'volleys'] },
    passing: { label: '传球', codes: ['shortpassing', 'longpassing', 'vision', 'crossing'] },
    control: { label: '控球', codes: ['ballcontrol', 'dribbling'] },
    defending: { label: '防守', codes: ['interceptions', 'defensiveawareness', 'standingtackle', 'slidingtackle'] },
    physical: { label: '身体', codes: ['stamina', 'strength', 'jumping', 'aggression'] },
    gk: { label: '门将', codes: ['gkdiving', 'gkhandling', 'gkkicking', 'gkreflexes', 'gkpositioning'] }
  };

  // 每个角色要看的属性组，权重之和为 1。
  const ROLES = {
    GK: { gk: 1 },
    CB: { defending: 0.5, physical: 0.3, speed: 0.12, passing: 0.08 },
    FB: { speed: 0.3, defending: 0.28, passing: 0.18, physical: 0.14, control: 0.1 },
    DM: { defending: 0.36, passing: 0.24, physical: 0.22, control: 0.12, speed: 0.06 },
    CM: { passing: 0.32, control: 0.2, physical: 0.2, defending: 0.18, speed: 0.1 },
    AM: { passing: 0.28, control: 0.28, shooting: 0.2, agility: 0.14, speed: 0.1 },
    W: { speed: 0.3, control: 0.28, shooting: 0.22, passing: 0.2 },
    ST: { shooting: 0.42, speed: 0.2, physical: 0.2, control: 0.18 }
  };

  const ROLE_LABELS = { GK: '门将', CB: '中后卫', FB: '边后卫', DM: '后腰', CM: '中场', AM: '前腰', W: '边锋', ST: '中锋' };

  const FAMILY_BY_CODE = {
    GK: ['GK', 'GKP', 'GOALKEEPER'],
    CB: ['CB', 'LCB', 'RCB', 'SW', 'CENTRE-BACK', 'CENTER-BACK'],
    FB: ['LB', 'RB', 'LWB', 'RWB', 'LEFT BACK', 'RIGHT BACK', 'LEFT WING BACK', 'RIGHT WING BACK'],
    DM: ['CDM', 'DM', 'LDM', 'RDM', 'DEFENSIVE MIDFIELD'],
    CM: ['CM', 'LCM', 'RCM', 'MID', 'CENTRAL MIDFIELD'],
    AM: ['CAM', 'AM', 'LAM', 'RAM', 'ATTACKING MIDFIELD'],
    W: ['LW', 'RW', 'LM', 'RM', 'LEFT WINGER', 'RIGHT WINGER', 'LEFT MIDFIELD', 'RIGHT MIDFIELD'],
    ST: ['ST', 'CF', 'SS', 'STRIKER', 'CENTRE-FORWARD', 'CENTER-FORWARD', 'SECOND STRIKER']
  };
  const CODE_FAMILY = {};
  Object.keys(FAMILY_BY_CODE).forEach(family => FAMILY_BY_CODE[family].forEach(code => { CODE_FAMILY[code] = family; }));

  const LINES = { GK: ['GK'], DEF: ['CB', 'FB'], MID: ['DM', 'CM', 'AM', 'W'], FWD: ['ST'] };
  const LINE_LABELS = { GK: '门将', DEF: '后卫', MID: '中场', FWD: '前锋' };

  // 相邻角色可以顶替，但适格度要打折。
  const NEIGHBOUR = {
    CB: { FB: 0.86, DM: 0.8 },
    FB: { CB: 0.86, W: 0.88, DM: 0.78 },
    DM: { CM: 0.92, CB: 0.8, FB: 0.78 },
    CM: { DM: 0.92, AM: 0.9 },
    AM: { CM: 0.9, W: 0.9, ST: 0.88 },
    W: { AM: 0.9, ST: 0.86, FB: 0.88 },
    ST: { W: 0.86, AM: 0.88 }
  };

  // 每 90 分钟的进球+助攻预期，用来判断现实产出是否够该角色。
  const OUTPUT_EXPECTATION = { GK: 0, CB: 0.05, FB: 0.12, DM: 0.1, CM: 0.18, AM: 0.3, W: 0.32, ST: 0.45 };

  const slot = (key, family, side, x, y) => ({ key, family, side: side || 'C', x, y });

  const SYSTEMS = [
    { id: '4-2-3-1', label: '4-2-3-1', shape: '双后腰 + 前腰', slots: [
      slot('gk', 'GK', 'C', 0.5, 0.91),
      slot('lb', 'FB', 'L', 0.11, 0.61), slot('lcb', 'CB', 'L', 0.36, 0.67), slot('rcb', 'CB', 'R', 0.64, 0.67), slot('rb', 'FB', 'R', 0.89, 0.61),
      slot('ldm', 'DM', 'L', 0.34, 0.46), slot('rdm', 'DM', 'R', 0.66, 0.46),
      slot('lw', 'W', 'L', 0.13, 0.24), slot('am', 'AM', 'C', 0.5, 0.30), slot('rw', 'W', 'R', 0.87, 0.24),
      slot('st', 'ST', 'C', 0.5, 0.11)
    ] },
    { id: '4-3-3', label: '4-3-3', shape: '单后腰 + 双边锋', slots: [
      slot('gk', 'GK', 'C', 0.5, 0.91),
      slot('lb', 'FB', 'L', 0.11, 0.61), slot('lcb', 'CB', 'L', 0.36, 0.67), slot('rcb', 'CB', 'R', 0.64, 0.67), slot('rb', 'FB', 'R', 0.89, 0.61),
      slot('dm', 'DM', 'C', 0.5, 0.47), slot('lcm', 'CM', 'L', 0.27, 0.37), slot('rcm', 'CM', 'R', 0.73, 0.37),
      slot('lw', 'W', 'L', 0.14, 0.20), slot('st', 'ST', 'C', 0.5, 0.1), slot('rw', 'W', 'R', 0.86, 0.20)
    ] },
    { id: '3-5-2', label: '3-5-2', shape: '三中卫 + 双翼卫', slots: [
      slot('gk', 'GK', 'C', 0.5, 0.91),
      slot('lcb', 'CB', 'L', 0.27, 0.67), slot('ccb', 'CB', 'C', 0.5, 0.65), slot('rcb', 'CB', 'R', 0.73, 0.67),
      slot('lwb', 'FB', 'L', 0.07, 0.42), slot('lcm', 'CM', 'L', 0.31, 0.42), slot('dm', 'DM', 'C', 0.5, 0.48), slot('rcm', 'CM', 'R', 0.69, 0.42), slot('rwb', 'FB', 'R', 0.93, 0.42),
      slot('lst', 'ST', 'L', 0.38, 0.12), slot('rst', 'ST', 'R', 0.62, 0.12)
    ] },
    { id: '4-4-2', label: '4-4-2', shape: '平行中场 + 双前锋', slots: [
      slot('gk', 'GK', 'C', 0.5, 0.91),
      slot('lb', 'FB', 'L', 0.11, 0.61), slot('lcb', 'CB', 'L', 0.36, 0.67), slot('rcb', 'CB', 'R', 0.64, 0.67), slot('rb', 'FB', 'R', 0.89, 0.61),
      slot('lm', 'W', 'L', 0.13, 0.35), slot('lcm', 'CM', 'L', 0.38, 0.42), slot('rcm', 'CM', 'R', 0.62, 0.42), slot('rm', 'W', 'R', 0.87, 0.35),
      slot('lst', 'ST', 'L', 0.38, 0.14), slot('rst', 'ST', 'R', 0.62, 0.14)
    ] },
    { id: '5-3-2', label: '5-3-2', shape: '五后卫 + 双前锋', slots: [
      slot('gk', 'GK', 'C', 0.5, 0.91),
      slot('lwb', 'FB', 'L', 0.07, 0.55), slot('lcb', 'CB', 'L', 0.28, 0.67), slot('ccb', 'CB', 'C', 0.5, 0.65), slot('rcb', 'CB', 'R', 0.72, 0.67), slot('rwb', 'FB', 'R', 0.93, 0.55),
      slot('lcm', 'CM', 'L', 0.29, 0.36), slot('dm', 'DM', 'C', 0.5, 0.42), slot('rcm', 'CM', 'R', 0.71, 0.36),
      slot('lst', 'ST', 'L', 0.38, 0.13), slot('rst', 'ST', 'R', 0.62, 0.13)
    ] }
  ];

  function number(value) {
    if (value === null || value === undefined || value === '') return null;
    const parsed = Number(value);
    return Number.isFinite(parsed) ? parsed : null;
  }

  function familyOf(code) {
    const key = String(code || '').trim().toUpperCase();
    if (!key) return null;
    return CODE_FAMILY[key] || null;
  }

  function sideOf(code) {
    const key = String(code || '').toUpperCase();
    if (!key) return 'C';
    if (/^(L|LEFT)/.test(key) || /LW|LM|LB|LWB|LCB|LDM|LCM|LAM/.test(key)) return 'L';
    if (/^(R|RIGHT)/.test(key) || /RW|RM|RB|RWB|RCB|RDM|RCM|RAM/.test(key)) return 'R';
    return 'C';
  }

  function families(player) {
    const primary = familyOf(player && player.primaryPosition);
    const secondary = Array.isArray(player && player.secondaryPositions)
      ? player.secondaryPositions.map(familyOf).filter(Boolean)
      : [];
    return { primary, secondary, primarySide: sideOf(player && player.primaryPosition) };
  }

  function lineOf(family) {
    for (const line of Object.keys(LINES)) if (LINES[line].indexOf(family) >= 0) return line;
    return null;
  }

  function familiarity(player, target) {
    const own = families(player);
    if (!own.primary && !own.secondary.length) return null;
    if (own.primary === 'GK' || target.family === 'GK') return own.primary === target.family ? 1 : 0.12;
    const sideFactor = (side, targetSide) => (side === 'C' || targetSide === 'C' || side === targetSide ? 1 : 0.96);
    if (own.primary === target.family) return sideFactor(own.primarySide, target.side);
    if (own.secondary.indexOf(target.family) >= 0) return 0.94;
    const near = NEIGHBOUR[own.primary] && NEIGHBOUR[own.primary][target.family];
    if (near) return near;
    for (const secondary of own.secondary) {
      const link = NEIGHBOUR[secondary] && NEIGHBOUR[secondary][target.family];
      if (link) return Math.min(link, 0.9);
    }
    const ownLine = lineOf(own.primary), targetLine = lineOf(target.family);
    if (ownLine && ownLine === targetLine) return 0.75;
    return 0.55;
  }

  function groupScores(attributes) {
    const scores = {};
    Object.keys(GROUPS).forEach(key => {
      const values = GROUPS[key].codes.map(code => number(attributes && attributes[code])).filter(value => value !== null);
      scores[key] = values.length ? values.reduce((sum, value) => sum + value, 0) / values.length : null;
    });
    return scores;
  }

  function roleScore(scores, family) {
    const weights = ROLES[family] || ROLES.CM;
    let total = 0, weight = 0;
    Object.keys(weights).forEach(key => {
      if (scores[key] === null) return;
      total += scores[key] * weights[key]; weight += weights[key];
    });
    return weight >= 0.5 ? total / weight : null;
  }

  function realForm(real, family) {
    if (!real) return null;
    const minutes = number(real.timePlayed), appearances = number(real.appearances);
    const goals = number(real.goals) || 0, assists = number(real.assists) || 0;
    if (minutes === null || minutes <= 0) return null;
    const per90 = (goals + assists) * 90 / minutes;
    const expect = OUTPUT_EXPECTATION[family] === undefined ? 0.2 : OUTPUT_EXPECTATION[family];
    const output = expect <= 0 ? 1 : Math.min(1.25, per90 / expect);
    const availability = Math.min(1, (appearances === null ? 0 : appearances) / 24);
    return { per90, appearanceShare: availability, form: 0.55 * availability + 0.45 * output };
  }

  function weakestGroup(scores, family) {
    const weights = ROLES[family] || ROLES.CM;
    let worst = null;
    Object.keys(weights).forEach(key => {
      if (scores[key] === null) return;
      const gap = scores[key] - weights[key] * 100;
      if (!worst || gap < worst.gap) worst = { key, gap, score: scores[key] };
    });
    return worst;
  }

  function fitPlayer(player, target) {
    const attributes = player.attributes || {};
    const scores = groupScores(attributes);
    const role = roleScore(scores, target.family);
    if (role === null) return null;
    const overall = number(attributes.overallrating);
    const base = overall === null ? role : 0.72 * role + 0.28 * overall;
    const fam = familiarity(player, target);
    if (fam === null) return null;
    const form = realForm(player.real, target.family);
    const factor = form ? 0.93 + 0.07 * Math.min(form.form, 1.25) : 1;
    const fit = Math.max(1, Math.min(99, Math.round(base * fam * factor)));
    const weak = weakestGroup(scores, target.family);
    return {
      fit, base: Math.round(base), familiarity: fam, role: Math.round(role), form,
      scores, weak: weak && weak.key, weakScore: weak && Math.round(weak.score)
    };
  }

  function assess(system, players) {
    const pairs = [];
    system.slots.forEach((target, index) => {
      players.forEach((player, playerIndex) => {
        const result = fitPlayer(player, target);
        if (result) pairs.push({ index, playerIndex, player, target, ...result });
      });
    });
    pairs.sort((left, right) => right.fit - left.fit
      || (number(right.player.attributes && right.player.attributes.overallrating) || 0) - (number(left.player.attributes && left.player.attributes.overallrating) || 0)
      || left.index - right.index
      || String(left.player.name).localeCompare(String(right.player.name), 'zh-CN'));

    const taken = new Set(), slots = [];
    pairs.forEach(pair => {
      if (slots[pair.index] || taken.has(pair.playerIndex)) return;
      taken.add(pair.playerIndex);
      slots[pair.index] = {
        key: pair.target.key, family: pair.target.family, line: lineOf(pair.target.family),
        label: ROLE_LABELS[pair.target.family], x: pair.target.x, y: pair.target.y,
        player: pair.player, fit: pair.fit, base: pair.base, familiarity: pair.familiarity,
        role: pair.role, scores: pair.scores, weak: pair.weak, form: pair.form
      };
    });
    for (let index = 0; index < system.slots.length; index += 1) {
      if (!slots[index]) {
        const target = system.slots[index];
        slots[index] = { key: target.key, family: target.family, line: lineOf(target.family), label: ROLE_LABELS[target.family], x: target.x, y: target.y, player: null, fit: 0, form: null };
      }
    }

    const assigned = slots.filter(entry => entry.player);
    const quality = assigned.length ? assigned.reduce((sum, entry) => sum + entry.fit, 0) / assigned.length : 0;
    const covered = assigned.filter(entry => entry.fit >= 55).length;
    const coverage = covered / slots.length;

    const bench = players.filter((player, index) => !taken.has(index));
    const depthByLine = {};
    Object.keys(LINES).forEach(line => {
      const usable = bench.filter(player => LINES[line].some(family => {
        const result = fitPlayer(player, { family, side: 'C' });
        return result && result.fit >= 65;
      })).length;
      depthByLine[line] = usable;
    });
    const depth = Object.keys(depthByLine).reduce((sum, line) => sum + Math.min(1, depthByLine[line] / 2), 0) / 4;

    // 体系分以首发质量为主，位置覆盖与替补深度作为上下浮动的系数，避免分数被统一拉到高位。
    const score = Math.max(1, Math.min(100, Math.round(quality * (0.72 + 0.28 * coverage) * (0.9 + 0.1 * depth))));

    const notes = [];
    const empty = slots.filter(entry => !entry.player);
    if (empty.length) notes.push({ level: 'warn', text: `${empty.map(entry => entry.label).join('、')}没有可用球员，体系缺 ${empty.length} 个位置。` });
    const offPosition = assigned.filter(entry => entry.familiarity < 0.9);
    if (offPosition.length) {
      notes.push({ level: 'warn', text: `${offPosition.length} 名首发不在首选位置：${offPosition.slice(0, 3).map(entry => `${entry.player.name}（${entry.label}）`).join('、')}${offPosition.length > 3 ? ' 等' : ''}。` });
    }
    const weakest = assigned.slice().sort((left, right) => left.fit - right.fit)[0];
    if (weakest && weakest.fit < 62) notes.push({ level: 'warn', text: `最弱一环是${weakest.label}：${weakest.player.name} 适格 ${weakest.fit}，${GROUPS[weakest.weak] ? GROUPS[weakest.weak].label : '综合能力'}只有 ${weakest.weakScore}。` });
    Object.keys(depthByLine).forEach(line => {
      if (depthByLine[line] === 0) notes.push({ level: 'muted', text: `${LINE_LABELS[line]}没有达到轮换标准的替补。` });
    });
    const withReal = assigned.filter(entry => entry.form).length;
    if (withReal) notes.push({ level: 'muted', text: `${withReal} 名首发有英超逐场表现，已按出场与产出修正适格分。` });
    if (!empty.length && !offPosition.length) notes.push({ level: 'ok', text: '首发 11 人全部在首选位置，这套体系不需要客串。' });

    return { id: system.id, label: system.label, shape: system.shape, score, quality: Math.round(quality), coverage: Math.round(coverage * 100), depth: Math.round(depth * 100), slots, notes, weakest, depthByLine, bench, offPosition: offPosition.length };
  }

  function evaluate(players, options) {
    const preferred = options && typeof options.preferred === 'string' ? options.preferred : '';
    const list = (Array.isArray(players) ? players : []).filter(player => player && player.id);
    const rated = list.filter(player => {
      const scores = groupScores(player.attributes || {});
      return Object.keys(scores).some(key => scores[key] !== null);
    });
    const systems = SYSTEMS.map(system => assess(system, rated)).sort((left, right) => right.score - left.score
      || left.offPosition - right.offPosition
      || right.depth - left.depth
      || (left.id === preferred ? -1 : right.id === preferred ? 1 : left.id.localeCompare(right.id)));
    return {
      systems,
      best: rated.length ? systems[0].id : null,
      counts: { squad: list.length, rated: rated.length, unrated: list.length - rated.length, real: list.filter(player => player.real).length }
    };
  }

  window.fcTacticsModel = Object.freeze({ SYSTEMS, GROUPS, ROLES, ROLE_LABELS, LINE_LABELS, evaluate, fitPlayer, familiarity, groupScores, familyOf });
})();
