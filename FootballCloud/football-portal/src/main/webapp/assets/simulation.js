// 用途：控制引援评估、预算、阵容归属与交易操作。
(() => {
  'use strict';
  let marketDrawer = null, marketFiltersApplying = false;
  const app = window.fcApp;
  if (!app) return;
  const $ = (selector, root = document) => root.querySelector(selector);
  const els = {
    loginPanel: $('#login-panel'), loginForm: $('#login-form'), loginStatus: $('#login-status'), signedIn: $('#signed-in-panel'),
    scenarioSummary: $('#scenario-summary'),
    clockTime: $('#clock-new-time'), advanceClock: $('#advance-clock'), clockStatus: $('#clock-status'), clockPreview: $('#clock-preview'), marketKeyword: $('#market-keyword'),
    marketLeague: $('#market-league'), marketClub: $('#market-club'), marketOrigin: $('#market-origin'), marketSearch: $('#market-search'), marketRows: $('#market-rows'),
    marketAttribute: $('#market-attribute'), initClub: $('#market-init-club'), initReason: $('#market-init-reason'),
    marketStatus: $('#market-status'), marketCount: $('#market-count'), offerPlayer: $('#offer-player'), targetClub: $('#offer-target-club'),
    offerForm: $('#offer-form'), offerStatus: $('#offer-status'), loanEnd: $('.loan-end-field'), actingClub: $('#acting-club'),
    offerBox: $('#offer-box'), offerStatusFilter: $('#offer-status-filter'), offerRows: $('#offer-rows'), offersStatus: $('#offers-status'),
    loadOffers: $('#load-offers'), transfers: $('#transfer-rows'), transferStatus: $('#transfer-status'), loadTransfers: $('#load-transfers'),
    transferPlayer: $('#transfer-player-filter'), transferClub: $('#transfer-club-filter'), transferType: $('#transfer-type-filter'), membershipHistory: $('#membership-history')
    ,     shortlistForm: $('#shortlist-form'), shortlistClub: $('#shortlist-club'), shortlistPlayer: $('#shortlist-player'), shortlistContent: $('#shortlist-content'), shortlistStatus: $('#shortlist-status')
  };
  const state = { user: null, saves: [], selectedSave: null, saveLoading: false, scenario: null, clubs: [], candidates: [], offers: [], playerNames: new Map(), playerCandidates: new Map(), clubNames: new Map(), leagueNames: new Map(), serial: 0, membershipSerial: 0, editingOffer: null,
    marketPage: 1, marketTotal: 0, marketPageSize: 25, marketSerial: 0, marketKey: '', offersPage: 1, offersTotal: 0, offersPageSize: 20, offersSerial: 0, offersKey: '',
    finance: null, context: null, roster: null, obligations: [], selectedOffer: null, rules: null, savedSelection: null, dismissedSigningCards: new Set(), attributeRanges: [], tradeSerial: 0, pendingSerial: 0, commandKeys: new Map() };
  function createDirectoryPager(kind, rows, status, load) {
    const root = document.createElement('nav'); root.className = 'pagination'; root.style.cssText = 'display:flex;align-items:center;justify-content:flex-end;flex-wrap:wrap;gap:10px;margin-top:18px'; root.setAttribute('aria-label', kind === 'market' ? '引援评估分页' : '模拟报价分页');
    const prev = document.createElement('button'), next = document.createElement('button'), text = document.createElement('span');
    prev.type = next.type = 'button'; prev.className = next.className = 'pager-button'; prev.textContent = '‹'; next.textContent = '›'; prev.setAttribute('aria-label', '上一页'); next.setAttribute('aria-label', '下一页');
    const jump = document.createElement('div'); jump.className = 'fc-page-jump'; const label = document.createElement('label'); label.textContent = '跳至';
    const input = document.createElement('input'); input.id = `${kind}-page-jump`; input.type = 'number'; input.min = '1'; input.step = '1'; input.setAttribute('aria-label', kind === 'market' ? '引援评估页码' : '模拟报价页码');
    const button = document.createElement('button'); button.type = 'button'; button.className = 'quiet-button'; button.textContent = '跳转'; label.append(input); jump.append(label, button); const numbers = document.createElement('div');
    numbers.className = 'coach-pages';
    root.append(prev, numbers, next, text, jump); rows.closest('.table-scroll').after(root);
    function pages() { return Math.max(1, Math.ceil(state[`${kind}Total`] / state[`${kind}PageSize`])); }
    function update(busy = false) { const page = state[`${kind}Page`], total = state[`${kind}Total`], count = pages(); text.textContent = `第 ${page} / ${count} 页 · 共 ${total} 项`; input.value = String(page); input.max = String(count); prev.disabled = busy || page <= 1; next.disabled = busy || page >= count; input.disabled = button.disabled = busy || total === 0;
      window.fcCoachShell?.renderPages(numbers,page,count,load,busy || total===0); }
    function go() { const page = Number(input.value); if (!/^\d+$/.test(input.value.trim()) || !Number.isSafeInteger(page) || page < 1 || page > pages()) { showStatus(status, `请输入 1 到 ${pages()} 之间的整数页码。`, true); return; } load(page); }
    prev.addEventListener('click', () => load(state[`${kind}Page`] - 1)); next.addEventListener('click', () => load(state[`${kind}Page`] + 1)); button.addEventListener('click', go);
    input.addEventListener('keydown', event => { if (event.key === 'Enter') { event.preventDefault(); event.stopPropagation(); go(); } }); update(); return { update };
  }
  const marketPager = createDirectoryPager('market', els.marketRows, els.marketStatus, loadMarket);
  const offersPager = createDirectoryPager('offers', els.offerRows, els.offersStatus, loadOffers);
  function directoryTotal(response, length) { const total = Number(response.meta && response.meta.total !== undefined ? response.meta.total : response.data && response.data.total !== undefined ? response.data.total : length); if (!Number.isSafeInteger(total) || total < 0) throw new Error('分页总数无效。'); return total; }
  function invalidateDirectories() { state.marketSerial++; state.offersSerial++; state.marketPage = state.offersPage = 1; state.marketTotal = state.offersTotal = 0; state.marketKey = state.offersKey = ''; marketPager.update(); offersPager.update(); }
  function display(value, fallback = '—') { return value === null || value === undefined || value === '' ? fallback : String(value); }
  function array(data) { return Array.isArray(data) ? data : data && Array.isArray(data.items) ? data.items : []; }
  const typeLabels = { PERMANENT: '永久转会', LOAN: '租借' };
  const statusLabels = { DRAFT: '草稿', SUBMITTED: '谈判中', COUNTERED: '对方还价', ACCEPTED: '俱乐部已接受', READY_TO_SETTLE: '待签约结算', PLAYER_REJECTED: '球员拒绝', COMPLETED: '已成交', REJECTED: '已拒绝', EXPIRED: '已过期', CANCELLED: '已取消', WITHDRAWN: '已撤回' };
  const availabilityLabels = { AVAILABLE: '可报价', FREE_AGENT:'自由球员', PENDING_REVIEW: '待核对归属', NOT_PROVIDED: '未提供', UNMATCHED: '未匹配', UNKNOWN: '待核对', UNAVAILABLE: '不可用' };
  const contractLabels = { UNKNOWN:'—', CONTRACTED:'合同有效', EXPIRING:'合同临近到期', FREE_AGENT:'自由球员', ACTIVE:'已签模拟合同' };
  function explicitFreeAgent(player) { return Boolean(player && player.contractStatus === 'FREE_AGENT' && !player.owningClub && player.availability === 'FREE_AGENT'); }
  function canQuotePlayer(player) { return Boolean(player && player.id && (explicitFreeAgent(player) || player.owningClub && player.availability === 'AVAILABLE')); }
  function clubName(id) { if (state.selectedSave && id === state.selectedSave.actingClub && state.selectedSave.teamName) return state.selectedSave.teamName; return id === 'SIMULATION:FREE_AGENT' ? '自由球员' : state.clubNames.get(id) || '—'; }
  function playerName(id) { return state.playerNames.get(id) || '场景球员'; }
  function media(kind, id, name) {
    if (window.fcMedia && typeof window.fcMedia.image === 'function') return window.fcMedia.image(kind, id, name, 'entity-thumb');
    const fallback = document.createElement('span'); fallback.className = 'entity-thumb fc-media-fallback'; fallback.textContent = kind === 'team' ? '◈' : 'FC'; fallback.setAttribute('aria-label', `${name}暂无图片`); return fallback;
  }
  function originalPlayerId(player) {
    if (player.originType === 'GAME' && String(player.subjectRef || '').startsWith('GAME:FC26:PLAYER:')) return player.subjectRef;
    if (player.originType === 'REAL' && String(player.subjectRef || '').startsWith('REAL:')) return player.subjectRef;
    return null;
  }
  function originalTeamId(club) {
    const id = String(club.sourceTeamId || '');
    return id.startsWith('GAME:FC26:TEAM:') || id.startsWith('REAL:') ? id : null;
  }
  function showStatus(element, text, error = false) { element.textContent = text; element.classList.toggle('error', Boolean(error)); element.setAttribute('role', 'status'); element.setAttribute('aria-live', error ? 'assertive' : 'polite'); }
  function query(values) { const params = new URLSearchParams(); Object.entries(values).forEach(([key, value]) => { if (value !== undefined && value !== null && String(value).trim() !== '') params.set(key, String(value).trim()); }); return params.toString(); }
  function money(value) { return app.formatMoney(value, { missing: '—', prefix: 'GBP ', locale: 'zh-CN', minimumFractionDigits: 2 }); }
  function formNumber(value) { return /^[0-9]+(?:\.[0-9]{1,2})?$/.test(String(value || '').trim()); }
  const profileRangeFilters = [
    { key:'age', id:'trade-age', label:'模拟年龄', integer:true, ceiling:120 },
    { key:'simulatedValue', id:'trade-value', label:'模拟身价（GBP）' },
    { key:'salary', id:'trade-salary', label:'模拟年薪（GBP）' }
  ];
  function mountSimulationProfileFilters(root) {
    profileRangeFilters.forEach(filter => ['min','max'].forEach(bound => {
      const input = tradeInput('',filter.integer ? 'number' : 'text');
      input.id = `${filter.id}-${bound}`; input.min = '0'; input.inputMode = filter.integer ? 'numeric' : 'decimal';
      if (filter.integer) { input.step = '1'; input.max = String(filter.ceiling); }
      input.placeholder = '不限';
      input.addEventListener('change',() => loadMarket(1));
      root.append(tradeField(`${filter.label}${bound === 'min' ? '下限' : '上限'}`,input));
    }));
    const contracts = tradeSelect([['UNKNOWN','—'],['CONTRACTED','合同有效'],['EXPIRING','合同临近到期'],['FREE_AGENT','自由球员']]);
    contracts.id = 'trade-contract-status'; contracts.multiple = true; contracts.size = 4;
    [...contracts.options].forEach(option => { option.selected = false; });
    contracts.addEventListener('change',() => loadMarket(1));
    root.append(tradeField('模拟合同状态（可多选）',contracts));
  }
  function simulationProfileOptions() {
    const values = {};
    profileRangeFilters.forEach(filter => ['min','max'].forEach(bound => {
      values[`${filter.key}${bound === 'min' ? 'Min' : 'Max'}`] = $(`#${filter.id}-${bound}`).value.trim();
    }));
    values.contractStatus = [...$('#trade-contract-status').selectedOptions].map(option => option.value).join(',');
    return values;
  }
  function tradeLimit(name, offer) {
    const config = offer && offer.terms && offer.terms.engineConfig || state.rules || {};
    const value = Number(config[name]);
    return Number.isSafeInteger(value) && value >= 0 ? value : 0;
  }
  function selectionStorageKey() { return state.user && state.user.id ? `fc-trade-save-v2:${state.user.id}` : null; }
  function readTradeSelection() {
    try {
      const key = selectionStorageKey(), value = key && JSON.parse(window.localStorage.getItem(key));
      return value && typeof value.lineupId === 'string' && value.lineupId.length <= 160 ? { lineupId: value.lineupId } : null;
    } catch (_) { return null; }
  }
  function persistTradeSelection() {
    const key = selectionStorageKey(); if (!key) return;
    const value = state.selectedSave ? { lineupId: state.selectedSave.id } : null;
    state.savedSelection = value;
    try { if (value) window.localStorage.setItem(key, JSON.stringify(value)); else window.localStorage.removeItem(key); } catch (_) { /* Server ownership is checked on every reload. */ }
  }
  async function restoreSelectedOffer() { /* A saved lineup is restored; no stale offer is replayed. */ }
  async function refreshSelectedOffer(offerId) {
    const serial = state.serial, selectionSerial = state.offerSelectionSerial || 0, scenarioId = state.scenario && state.scenario.id, actingClub = selectedClubId();
    if (!scenarioId || !actingClub) return;
    try {
      const response = await api(`/offers/${encodeURIComponent(offerId)}?${query({ actingClub })}`);
      if (serial !== state.serial || selectionSerial !== (state.offerSelectionSerial || 0) || !state.scenario || state.scenario.id !== scenarioId || selectedClubId() !== actingClub) return;
      const offer = response.data;
      if (offer && offer.id === offerId && offer.scenarioId === scenarioId && [offer.fromClub, offer.toClub].includes(actingClub)) renderTradeWorkbench(offer);
    } catch (error) {
      if (serial === state.serial && selectionSerial === (state.offerSelectionSerial || 0) && state.scenario && state.scenario.id === scenarioId && selectedClubId() === actingClub) {
        renderTradeWorkbench(null); persistTradeSelection();
        showStatus($('#trade-workbench-status'), `上次报价暂不可读取：${app.failureMessage(error)}`, true);
      }
    }
  }
  function tradeUI() {
    const tabs = $('.simulation-tabs'), marketPanel = $('[data-sim-section="market"].market-panel'), offerPanel = $('.offer-compose-panel');
    $('.panel-heading .subtle', offerPanel).textContent = '以当前代表球队发起买入或出售。';
    $('[data-sim-tab="market"]').textContent = '球员市场';
    $('[data-sim-tab="offers"]').textContent = '我的谈判';
    $('[data-sim-tab="history"]').textContent = '转会记录';
    const pendingTab = document.createElement('button'); pendingTab.type = 'button'; pendingTab.dataset.simTab = 'pending'; pendingTab.textContent = '待办结算';
    tabs.insertBefore(pendingTab, $('[data-sim-tab="history"]'));
    const bar = document.createElement('section'); bar.className = 'panel trade-context-panel';
    bar.innerHTML = '<div class="panel-heading"><h2>阵容方案</h2><span class="state-tag">SIMULATION</span></div><div class="trade-scenario-row"><label class="filter-field"><span>当前方案</span><select id="trade-save-select"><option value="">请选择阵容方案</option></select></label><button id="trade-save-refresh" class="quiet-button" type="button">↻ 更新</button><button id="trade-save-personal" class="small-action" type="button">我的空间</button></div><select id="trade-lineup" hidden aria-hidden="true" tabindex="-1"></select><div class="trade-budget-readout" id="trade-budget-readout" role="status">选择方案后读取预算。</div><div id="trade-context-status" class="form-status" role="status"></div><div id="trade-roster-summary" class="trade-roster-summary"></div>';
    tabs.before(bar);
    // The legacy scenario controls are removed, while their internal clock state remains part of the save.
    $('.scenario-create-panel')?.remove();
    const oldManagement = $('.simulation-grid');
    els.actingClub.closest('label').hidden = true; els.shortlistClub.closest('label').hidden = true;
    els.offerBox.insertBefore(new Option('全部', 'all', true, true), els.offerBox.firstChild);
    const pending = document.createElement('section'); pending.className = 'panel trade-pending-panel'; pending.dataset.simSection = 'pending'; pending.hidden = true;
    pending.innerHTML = '<div class="panel-heading"><div><h2>待办结算</h2></div><button id="trade-pending-refresh" class="quiet-button" type="button">↻ 更新</button></div><div id="trade-pending-status" class="directory-status" role="status"></div><div id="trade-obligations" class="trade-obligations"></div>';
    tabs.parentNode.insertBefore(pending, $('.transfer-history-panel'));
    pending.append(els.scenarioSummary);
    oldManagement?.remove(); $('#save-clock-source')?.remove();
    const structure = document.createElement('section'); structure.className = 'panel squad-structure-panel'; structure.dataset.simSection = 'structure'; structure.hidden = true;
    structure.innerHTML = '<div class="squad-structure-bar"><div class="squad-structure-title"><span class="section-kicker">经理视角 · 阵容规划</span><span id="squad-structure-save" class="subtle"></span></div><button id="squad-structure-refresh" class="quiet-button" type="button">↻ 更新</button></div><div id="squad-structure-body" class="squad-structure-body" role="status">选择方案后读取阵容结构。</div>';
    tabs.parentNode.insertBefore(structure, $('.market-panel'));
    $('#squad-structure-refresh').addEventListener('click', async () => { const ok = await loadTradeContext(); if (ok) renderSquadStructure(); });
    const workbench = document.createElement('section'); workbench.className = 'panel trade-workbench'; workbench.dataset.simSection = 'offers'; workbench.hidden = true;
    workbench.innerHTML = '<div class="panel-heading"><div><h2>交易工作台</h2></div><span id="trade-stage" class="state-tag">选择报价</span></div><div id="trade-workbench-summary" class="trade-workbench-summary"></div><div class="trade-workbench-grid"><div id="trade-workbench-main"></div><aside id="trade-workbench-aside"></aside></div><div id="trade-workbench-status" class="form-status" role="status"></div>';
    offerPanel.parentNode.insertBefore(workbench, offerPanel.nextSibling);
    const upfront = document.createElement('label'); upfront.className = 'filter-field'; upfront.innerHTML = '<span>立即支付（GBP）</span><input name="upfrontAmount" inputmode="decimal" pattern="[0-9]+(\\.[0-9]{1,2})?" placeholder="默认全额">';
    const installments = document.createElement('label'); installments.className = 'filter-field'; installments.innerHTML = '<span>后续分期（每行一期金额）</span><textarea name="installments" rows="2" placeholder="例如：5000000.00"></textarea>';
    els.offerForm.insertBefore(upfront, els.offerForm.querySelector('button[type="submit"]'));
    els.offerForm.insertBefore(installments, els.offerForm.querySelector('button[type="submit"]'));
    const filterRoot = $('.market-filters', marketPanel);
    const advanced = document.createElement('details'); advanced.className = 'trade-advanced'; advanced.innerHTML = '<summary>高级筛选</summary><div class="trade-advanced-fields trade-base-filters"></div><section class="trade-advanced-group"><h3>FC 26 已审定能力</h3><div class="trade-advanced-fields trade-fc-filters"></div><div class="trade-range-actions"><button id="trade-add-attribute" class="small-action" type="button">添加能力范围</button></div><div id="trade-range-chips" class="trade-range-chips"></div></section><section class="trade-advanced-group"><h3>模拟资料</h3><div class="trade-advanced-fields trade-profile-filters"></div></section><div class="trade-range-actions"><button id="trade-clear-filters" class="quiet-button" type="button">清除全部</button></div>';
    filterRoot.after(advanced);
    ['#market-origin', '#market-potential-min', '#market-potential-max', '#market-attribute', '#market-attribute-min', '#market-attribute-max', '#market-init-club', '#market-init-reason'].forEach(selector => {
      const field = $(selector).closest('.filter-field'); $(selector.startsWith('#market-potential') || selector.startsWith('#market-attribute') ? '.trade-fc-filters' : '.trade-base-filters', advanced).append(field);
    });
    mountSimulationProfileFilters($('.trade-profile-filters',advanced));
    const position = $('#market-position'); position.multiple = true; position.size = 3;
    position.setAttribute('aria-label', '位置，可选择多项');
    const marketHead = marketPanel.querySelector('thead tr');
    ['位置', 'FC 综合', '年龄', '模拟参考价', '合同'].forEach(label => {
      const heading = document.createElement('th'); heading.textContent = label; marketHead.insertBefore(heading, marketHead.lastElementChild);
    });
    const sort = document.createElement('label'); sort.className = 'filter-field'; sort.innerHTML = '<span>排序</span><select id="trade-market-sort"><option value="name:asc">姓名 A–Z</option><option value="name:desc">姓名 Z–A</option><option value="club:asc">球队 A–Z</option><option value="club:desc">球队 Z–A</option></select>';
    [['age','模拟年龄'],['simulatedValue','模拟身价'],['salary','模拟年薪']].forEach(([key,label]) => {
      $('select',sort).add(new Option(`${label} 低→高`,`${key}:asc`));
      $('select',sort).add(new Option(`${label} 高→低`,`${key}:desc`));
    });
    filterRoot.insertBefore(sort, els.marketSearch);
    const size = document.createElement('label'); size.className = 'filter-field'; size.innerHTML = '<span>每页</span><select id="trade-market-size"><option>25</option><option>50</option><option>100</option></select>';
    filterRoot.insertBefore(size, els.marketSearch);
    const drawer = document.createElement('dialog'); drawer.id = 'trade-player-dialog'; drawer.className = 'trade-player-dialog'; drawer.innerHTML = '<div class="trade-dialog-head"><h2>球员资料</h2><button type="button" id="trade-player-close" class="quiet-button">关闭</button></div><div id="trade-player-detail"></div>';
    document.body.append(drawer);
    $('#trade-player-close').addEventListener('click', () => drawer.close());
    $('#trade-add-attribute').addEventListener('click', addAttributeRange);
    $('#trade-clear-filters').addEventListener('click', clearMarketFilters);
    $('#trade-market-sort').addEventListener('change', () => loadMarket(1));
    $('#trade-market-size').addEventListener('change', event => { state.marketPageSize = Number(event.target.value); loadMarket(1); });
    $('#trade-save-select').addEventListener('change', event => loadLineupSaves(event.target.value));
    $('#trade-save-refresh').addEventListener('click', () => loadLineupSaves(state.selectedSave && state.selectedSave.id));
    $('#trade-save-personal').addEventListener('click', () => app.navigate('personal', 'workspace'));
    $('#trade-pending-refresh').addEventListener('click', loadObligations);
    const extras = document.createElement('div'); extras.className = 'trade-wide';
    els.offerForm.insertBefore(extras, els.offerForm.querySelector('button[type="submit"]'));
    els.offerForm.tradeExtrasHost = extras;
    resetDraftExtras();
    els.targetClub.addEventListener('change', () => resetDraftExtras());
    els.offerForm.elements.type.addEventListener('change', () => resetDraftExtras());
  }
  const clauseLabels = { SELL_ON: '转售分成', BUYBACK: '回购权', FIRST_REFUSAL: '优先购买权', BONUS: '表现奖金', BUYOUT: '租借买断' };
  const conditionLabels = { APPEARANCES: '出场', GOALS: '进球', ASSISTS: '助攻', HONOUR: '荣誉' };
  function resetDraftExtras(offer) {
    if (!els.offerForm.tradeExtrasHost) return;
    const player = state.playerCandidates.get(els.offerPlayer.value);
    const fromClub = offer ? offer.fromClub : explicitFreeAgent(player) ? 'SIMULATION:FREE_AGENT' : player && player.owningClub;
    mountTradeExtras(els.offerForm.tradeExtrasHost, { type: els.offerForm.elements.type.value, fromClub, toClub: els.targetClub.value, playerId: els.offerPlayer.value, releaseClauseAmount: player && player.releaseClauseAmount, terms: offer && offer.terms || {} });
  }
  function tradeField(label, input) { const field = document.createElement('label'); field.className = 'filter-field'; const title = document.createElement('span'); title.textContent = label; field.append(title, input); return field; }
  function tradeInput(value = '', kind = 'text') { const input = document.createElement('input'); input.type = kind; input.value = value; return input; }
  function tradeSelect(options, value) { const select = document.createElement('select'); options.forEach(([id, name]) => select.add(new Option(name, id))); if (value !== undefined && value !== null) select.value = value; return select; }
  function removeExtraRow(row) { const button = document.createElement('button'); button.type = 'button'; button.className = 'quiet-button'; button.textContent = '移除'; button.addEventListener('click', () => row.remove()); row.append(button); }
  function mountTradeExtras(host, offer) {
    host.replaceChildren(); host.classList.add('trade-extras'); host.tradeOffer = offer;
    const details = document.createElement('details'); const summary = document.createElement('summary'); summary.textContent = '交换与附加条款'; details.append(summary); host.append(details);
    const terms = offer.terms || {}, options = [[offer.toClub, `${clubName(offer.toClub)} 支付`], [offer.fromClub, `${clubName(offer.fromClub)} 支付`]].filter(([id]) => id && id !== 'SIMULATION:FREE_AGENT');
    const payer = tradeSelect(options, terms.cashPayerClub || offer.toClub); payer.dataset.extra = 'payer';
    details.append(tradeField('现金补差方向', payer));
    const releaseAmount=offer.releaseClauseAmount || terms.releaseClauseSnapshot || (state.playerCandidates.get(offer.playerId) || {}).releaseClauseAmount;
    if (releaseAmount && offer.type !== 'LOAN' && offer.fromClub !== 'SIMULATION:FREE_AGENT') {
      const release=tradeInput('', 'checkbox'); release.dataset.extra='use-release'; release.checked=terms.useReleaseClause === true;
      details.append(tradeField(`支付模拟解约金 ${money(releaseAmount)}`,release)); host.releaseAmount=releaseAmount;
    }
    if (offer.type === 'LOAN') {
      const share = tradeInput(terms.borrowerSalarySharePercent || '0'); share.inputMode = 'decimal'; share.dataset.extra = 'salary-share'; details.append(tradeField('租入方工资承担（%）', share));
    }
    const assets = document.createElement('div'); assets.className = 'trade-extra-rows'; assets.dataset.extra = 'assets'; details.append(assets);
    const addAsset = document.createElement('button'); addAsset.type = 'button'; addAsset.className = 'quiet-button'; addAsset.textContent = `添加交换球员（最多 ${tradeLimit('maxExchangePlayers', offer)} 名）`; addAsset.hidden = offer.type === 'LOAN' || offer.fromClub === 'SIMULATION:FREE_AGENT';
    addAsset.addEventListener('click', () => { if (assets.children.length < tradeLimit('maxExchangePlayers', offer)) addExchangeRow(assets, offer); }); details.append(addAsset);
    if (state.desk && host === els.offerForm.tradeExtrasHost) addAsset.hidden = true;
    (terms.exchangeAssets || []).forEach(asset => {
      addExchangeRow(assets, offer, asset).then(() => {
        if (state.desk && host === els.offerForm.tradeExtrasHost && host.tradeOffer === offer) state.desk.update();
      });
    });
    const clauses = document.createElement('div'); clauses.className = 'trade-extra-rows'; clauses.dataset.extra = 'clauses'; details.append(clauses);
    const addClause = document.createElement('button'); addClause.type = 'button'; addClause.className = 'quiet-button'; addClause.textContent = '添加条款（最多 3 项）';
    addClause.hidden = offer.fromClub === 'SIMULATION:FREE_AGENT';
    addClause.addEventListener('click', () => { if (clauses.children.length < 3) addClauseRow(clauses, offer.type); }); details.append(addClause);
    (terms.clauses || []).forEach(clause => addClauseRow(clauses, offer.type, clause));
  }
  async function addExchangeRow(root, offer, asset = {}) {
    const row = document.createElement('div'); row.className = 'trade-extra-row'; root.append(row);
    const picker = tradeSelect([['', '正在读取可交换球员…']]); picker.dataset.extra = 'player';
    const salary = tradeInput(asset.annualSalary || ''); salary.dataset.extra = 'salary'; salary.inputMode = 'decimal';
    const years = tradeInput(asset.contractYears || '3', 'number'); years.min = '1'; years.max = '5'; years.dataset.extra = 'years';
    const role = tradeSelect([['CORE','核心'],['STARTER','首发'],['ROTATION','轮换'],['BENCH','替补']], asset.squadRole || 'STARTER'); role.dataset.extra = 'role';
    row.append(tradeField('由转入方提供的球员', picker), tradeField('新年薪（GBP）', salary), tradeField('合同年限', years), tradeField('队内角色', role)); removeExtraRow(row);
    if (!state.scenario || !offer.toClub) { picker.replaceChildren(new Option('请先选择交易双方', '')); return; }
    const scenarioId = state.scenario.id; const path = currentScenarioPath();
    try {
      const players = []; let page = 1, total;
      do {
        const response = await api(`${path}/market?${query({ clubId: offer.toClub, page, pageSize: 100 })}`);
        const batch = array(response.data); players.push(...batch); total = directoryTotal(response, batch.length); page++;
        if (!batch.length) break;
      } while (players.length < total);
      if (!row.isConnected || !state.scenario || state.scenario.id !== scenarioId) return;
      picker.replaceChildren(new Option('请选择交换球员', ''));
      players.filter(player => player.id !== offer.playerId && player.owningClub === offer.toClub && player.playingClub === offer.toClub && player.availability === 'AVAILABLE')
        .forEach(player => picker.add(new Option(player.name, player.id)));
      if (asset.playerId && [...picker.options].some(option => option.value === asset.playerId)) picker.value = asset.playerId;
    } catch (error) { picker.replaceChildren(new Option(`读取失败：${app.failureMessage(error)}`, '')); }
  }
  function addClauseRow(root, tradeType, clause = {}) {
    const row = document.createElement('div'); row.className = 'trade-extra-row'; root.append(row);
    const kinds = Object.entries(clauseLabels).filter(([id]) => tradeType === 'LOAN' || id !== 'BUYOUT');
    const type = tradeSelect(kinds, clause.type || ''); type.dataset.extra = 'clause-type';
    type.add(new Option('选择条款类型…', ''), 0); type.value = clause.type || '';
    const fields = document.createElement('div'); fields.className = 'trade-clause-fields';
    row.append(tradeField('附加条款', type), fields); removeExtraRow(row);
    function render() {
      fields.replaceChildren();
      if (!type.value) { fields.append(tradeField('条款详情', Object.assign(document.createElement('span'), { className: 'subtle', textContent: '选择类型后填写具体数值' }))); return; }
      function input(label, key, value, kind) { const node = tradeInput(value, kind); node.dataset.extra = key; fields.append(tradeField(label,node)); return node; }
      if (['BUYBACK','BONUS','BUYOUT'].includes(type.value)) input('金额（GBP）','amount',clause.amount || '');
      if (type.value === 'SELL_ON') input('转售金额分成（0–40%）','percentage',clause.percentage || '');
      if (type.value === 'BONUS') {
        const condition = tradeSelect(Object.entries(conditionLabels),clause.conditionType || 'APPEARANCES'); condition.dataset.extra = 'condition'; fields.append(tradeField('模拟触发指标',condition));
        const count = input('达到次数','threshold',clause.threshold || '1','number'); count.min='1'; count.max='10000';
      }
      if (type.value === 'BUYOUT') { const kind = tradeSelect([['OPTIONAL','可选买断'],['MANDATORY','强制买断']],clause.buyoutType || 'OPTIONAL'); kind.dataset.extra='buyout-type'; fields.append(tradeField('买断方式',kind)); }
    }
    type.addEventListener('change', render); render();
  }
  function readTradeExtras(host, status) {
    const get = (root,key) => root.querySelector(`[data-extra="${key}"]`);
    const text = (root,key) => get(root,key).value.trim(); const offer = host.tradeOffer;
    try {
      const exchangeAssets = [...get(host,'assets').children].map(row => ({ playerId:text(row,'player'), annualSalary:text(row,'salary'), contractYears:Number(text(row,'years')), squadRole:text(row,'role') }));
      if (exchangeAssets.length > tradeLimit('maxExchangePlayers', offer) || (offer.type === 'LOAN' && exchangeAssets.length) || exchangeAssets.some(asset => !asset.playerId || asset.playerId === offer.playerId || !formNumber(asset.annualSalary) || !Number.isInteger(asset.contractYears) || asset.contractYears < 1 || asset.contractYears > 5 || !['CORE','STARTER','ROTATION','BENCH'].includes(asset.squadRole)) || new Set(exchangeAssets.map(asset => asset.playerId)).size !== exchangeAssets.length) throw new Error('请检查交换球员、年薪和 1–5 年合同，不能重复选择球员。');
      const clauses = [...get(host,'clauses').children].map(row => {
        const type = text(row,'clause-type');
        if (!type) return null; // 未选择条款类型的空行，提交时忽略
        const result = { type };
        if (!Object.hasOwn(clauseLabels,type) || (type === 'BUYOUT' && offer.type !== 'LOAN')) throw new Error('不支持此交易类型的附加条款。');
        if (['BUYBACK','BONUS','BUYOUT'].includes(type)) { result.amount=text(row,'amount'); if (!formNumber(result.amount) || Number(result.amount)<=0) throw new Error('条款金额须为正数 GBP。'); }
        if (type === 'SELL_ON') { result.percentage=text(row,'percentage'); if (!formNumber(result.percentage) || Number(result.percentage)<=0 || Number(result.percentage)>40) throw new Error('转售分成须大于 0 且不超过 40%。'); }
        if (type === 'BONUS') { result.conditionType=text(row,'condition'); result.threshold=text(row,'threshold'); if (!Object.hasOwn(conditionLabels,result.conditionType) || !/^\d+$/.test(result.threshold) || Number(result.threshold)<1 || Number(result.threshold)>10000) throw new Error('奖金指标须有效，触发次数须为 1–10000 的整数。'); }
        if (type === 'BUYOUT') { result.buyoutType=text(row,'buyout-type'); if (!['OPTIONAL','MANDATORY'].includes(result.buyoutType)) throw new Error('请选择有效买断方式。'); }
        return result;
      }).filter(Boolean);
      const keys = clauses.map(clause => clause.type === 'BONUS' ? `${clause.type}:${clause.conditionType}` : clause.type);
      if (clauses.length>3 || new Set(keys).size!==keys.length) throw new Error('最多三项条款，同类条款不能重复。');
      const cashPayerClub=text(host,'payer');
      if (![offer.toClub,offer.fromClub].includes(cashPayerClub)) throw new Error('现金付款方必须是交易双方之一。');
      if (cashPayerClub !== offer.toClub && !exchangeAssets.length) throw new Error('反向现金补差需要选择交换球员。');
      const result={exchangeAssets,clauses,cashPayerClub,useReleaseClause:Boolean(get(host,'use-release') && get(host,'use-release').checked)};
      if (offer.type==='LOAN') { result.borrowerSalarySharePercent=text(host,'salary-share'); if (!formNumber(result.borrowerSalarySharePercent) || Number(result.borrowerSalarySharePercent)>100) throw new Error('工资承担比例须为 0–100%。'); }
      return result;
    } catch(error) { showStatus(status,error.message,true); return null; }
  }
  function iso(input) { return input ? new Date(input).toISOString() : ''; }
  function randomKey() { return window.crypto && crypto.randomUUID ? crypto.randomUUID() : `fc-${Date.now()}-${Math.random().toString(16).slice(2)}`; }
  function commandKey(action, id, version, payload) {
    const key = `${action}|${id}|${version}|${JSON.stringify(payload)}`;
    if (!state.commandKeys.has(key)) state.commandKeys.set(key, randomKey());
    return { signature: key, idempotencyKey: state.commandKeys.get(key) };
  }
  function api(path, options) { return app.request(path, options); }
  function cancelTradeEntry() { state.tradeEntrySerial = (state.tradeEntrySerial || 0) + 1; }
  function beginTradeEntry() {
    cancelTradeEntry(); state.serial++; state.tradeSerial++;
    return { serial:state.tradeEntrySerial, userId:state.user && state.user.id };
  }
  function tradeEntryCurrent(entry) { return Boolean(entry && state.user && state.user.id === entry.userId && state.tradeEntrySerial === entry.serial); }
  function tradeOperationContext(offer, requireSelected = false) {
    if (state.saveLoading || state.scenarioLoading || !state.selectedSave || state.selectedSave.saveManaged !== true || !state.context || state.context.lineupId !== state.selectedSave.id || !state.scenario || !selectedClubId() || offer && offer.scenarioId && offer.scenarioId !== state.scenario.id) return null;
    const serial = state.serial, scenarioId = state.scenario.id, actingClub = selectedClubId(), lineupId = state.selectedSave.id;
    const selectedOfferId = state.selectedOffer && state.selectedOffer.id || null, selectionSerial = state.offerSelectionSerial || 0;
    if (requireSelected && (!offer || selectedOfferId !== offer.id)) return null;
    const isContextCurrent = () => serial === state.serial && !state.saveLoading && state.selectedSave && state.selectedSave.id === lineupId && state.context && state.context.lineupId === lineupId && state.scenario && state.scenario.id === scenarioId && selectedClubId() === actingClub;
    const isCurrent = () => isContextCurrent() && selectionSerial === (state.offerSelectionSerial || 0) && selectedOfferId === (state.selectedOffer && state.selectedOffer.id || null);
    return { scenarioId, actingClub, lineupId, selectedOfferId, isCurrent, isContextCurrent };
  }
  function showLoginState() {
    const signed = Boolean(state.user);
    els.loginPanel.hidden = signed; els.signedIn.hidden = !signed;
    $('#personal-auth-message').hidden = signed;
    if (signed) loadLineupSaves();
    else {
      state.saves = []; state.selectedSave = null; state.savedSelection = null;
      resetSaveContext(); renderSavePicker();
    }
  }
  function renderScenarioSummary() {
    els.scenarioSummary.textContent = state.scenario ? `电脑系统时间：${display(state.scenario.currentTime || state.scenario.simulationClock)} · ${state.scenario.timeZone || ''}` : '时间由服务器自动读取电脑系统时间。';
    els.advanceClock.disabled = true;
  }
  function selectedClubId() { return state.selectedSave && state.selectedSave.saveManaged === true ? state.selectedSave.actingClub || '' : ''; }
  function renderClubs() {
    [els.targetClub, els.actingClub, els.shortlistClub].forEach(select => select.replaceChildren());
    state.clubs.forEach(club => {
      els.targetClub.add(new Option(club.name, club.id));
      if (club.id === selectedClubId() && club.canManage === true) {
        const name = state.selectedSave.teamName || club.name;
        els.actingClub.add(new Option(name, club.id)); els.shortlistClub.add(new Option(name, club.id));
      }
    });
    const ready = Boolean(state.scenario && selectedClubId() && !state.saveLoading);
    const reason = ready ? '' : !state.scenario ? '先选择一份模拟场景，才能读取挂牌名单与报价。' : !selectedClubId() ? '先选择一份已启用的阵容方案，才能读取挂牌名单与报价。' : '正在读取这份方案…';
    els.marketSearch.disabled = !ready; els.loadOffers.disabled = !ready; els.loadTransfers.disabled = !ready;
    $('#load-shortlist').disabled = !ready; refreshOfferButton();
    if (typeof app.explain === 'function') [els.loadOffers, els.loadTransfers, $('#load-shortlist')].forEach(button => app.explain(button, reason, { inline: false }));
  }
  function offerBlockReason(selected) {
    if (!state.user || !state.user.id) return '登录后才能保存报价草稿。';
    if (!state.scenario) return '先选择一份模拟场景。';
    if (state.saveLoading || state.scenarioLoading) return '正在读取阵容方案，稍等再试。';
    if (!state.selectedSave) return '先在交易台选择一份已启用的阵容方案。';
    if (!state.context || state.context.lineupId !== state.selectedSave.id) return '阵容方案还在读取，稍等再试。';
    if (!state.clubs.some(club => club.id === selectedClubId() && club.canManage === true)) return '这份方案对应的球队没有管理权限。';
    if (state.savingOffer) return '正在保存上一份草稿。';
    if (state.editingOffer) return '';
    if (!selected) return '先在「候选球员」里选一名球员。';
    return quoteBlockReason(selected);
  }
  function refreshOfferButton() {
    const button = els.offerForm.querySelector('button[type="submit"]');
    const selected = state.playerCandidates.get(els.offerPlayer.value);
    const blocked = state.saveLoading || state.scenarioLoading || !state.context || state.context.lineupId !== (state.selectedSave && state.selectedSave.id) || !state.scenario || !state.clubs.some(club => club.id === selectedClubId() && club.canManage === true)
      || !(state.editingOffer || canQuotePlayer(selected)) || Boolean(state.savingOffer);
    button.disabled = blocked;
    if (typeof app.explain === 'function') app.explain(button, offerBlockReason(selected));
  }
  function syncTradeDesk() {
    if (!state.desk) return;
    const key = `${state.user && state.user.id || ''}|${!state.scenarioLoading && state.scenario && state.scenario.id || ''}|${selectedClubId()}|${state.selectedSave && state.selectedSave.id || ''}`;
    if (key !== state.deskContextKey) {
      state.deskContextKey = key; state.draftGeneration = (state.draftGeneration || 0) + 1;
      state.offerSaveSerial = (state.offerSaveSerial || 0) + 1; state.savingOffer = false; state.editingOffer = null; els.offerForm.inert = false;
    }
    state.desk.update();
    state.workspace?.setReady(Boolean(state.user && !state.saveLoading && !state.scenarioLoading && state.scenario && state.context && state.selectedSave && state.context.lineupId===state.selectedSave.id));
  }
  function setupTradeDesk() {
    if (!window.fcTradeDesk) throw new Error('交易台组件未加载，请刷新页面。');
    state.desk = window.fcTradeDesk.create({
      host: els.signedIn, tabs: $('.simulation-tabs'), marketPanel: $('.market-panel'), shortlistPanel: $('.shortlist-panel'),
      composePanel: $('.offer-compose-panel'), form: els.offerForm,
      getContext: () => ({ scenarioId: !state.scenarioLoading && !state.saveLoading && state.scenario && state.scenario.id, lineupId: state.selectedSave && state.selectedSave.id, userId: state.user && state.user.id,
        actingClub: selectedClubId(), clubs: state.clubs.map(club => club.id === selectedClubId() && state.selectedSave.teamName ? { ...club, name: state.selectedSave.teamName } : club), finance: state.finance, rules: state.rules,
        contextSelected: Boolean(!state.saveLoading && state.selectedSave && state.context && state.context.lineupId === state.selectedSave.id), simulationClock: state.scenario && state.scenario.simulationClock }),
      getPlayer: id => state.playerCandidates.get(id), playerName, clubName, positionLabel: app.positionLabel,
      media: (kind, item, name) => {
        const team = kind === 'club' || kind === 'team';
        const record = typeof item === 'string' ? team ? state.clubs.find(club => club.id === item) : state.playerCandidates.get(item) : item;
        return media(team ? 'team' : 'player', record ? team ? originalTeamId(record) : originalPlayerId(record) : null, name);
      },
      canQuote: canQuotePlayer, isFree: explicitFreeAgent,
      getDirectory: () => ({ players: state.candidates, page: state.marketPage, pageSize: state.marketPageSize, total: state.marketTotal }),
      loadPage: page => loadMarket(page),
      prepare: player => {
        state.draftGeneration = (state.draftGeneration || 0) + 1;
        state.savingOffer = false; state.offerSaveSerial = (state.offerSaveSerial || 0) + 1; els.offerForm.inert = false;
        els.offerForm.reset(); els.offerForm.elements.type.value = 'PERMANENT';
        els.offerForm.elements.loanEndAt.required = false;
        els.offerForm.elements.loanEndAt.closest('label').hidden = true;
        const clock = state.scenario && new Date(state.scenario.simulationClock).getTime();
        if (Number.isFinite(clock)) els.offerForm.elements.expiresAt.value = inputLocalTime(clock + 30 * 86400000);
        selectOfferPlayer(player, { fromDesk: true });
        return els.offerPlayer.value === player.id;
      },
      configureTarget: clubId => { els.targetClub.value = clubId; resetDraftExtras(); refreshOfferButton(); },
      setCashPayer: clubId => { const picker = els.offerForm.tradeExtrasHost.querySelector('[data-extra="payer"]'); if (picker) picker.value = clubId; },
      syncExchange: async players => {
        const host = els.offerForm.tradeExtrasHost, root = host && host.querySelector('[data-extra="assets"]');
        if (!root) throw new Error('请先选择主交易球员。');
        const serial = state.exchangeSyncSerial = (state.exchangeSyncSerial || 0) + 1;
        const draft = state.draftGeneration, scenarioId = state.scenario && state.scenario.id, acting = selectedClubId();
        const retained = new Map([...root.children].map(row => {
          const field = key => row.querySelector(`[data-extra="${key}"]`).value;
          return [field('player'), { annualSalary: field('salary'), contractYears: field('years'), squadRole: field('role') }];
        }));
        const current = () => serial === state.exchangeSyncSerial && draft === state.draftGeneration && state.scenario && state.scenario.id === scenarioId && selectedClubId() === acting && host === els.offerForm.tradeExtrasHost;
        root.replaceChildren();
        const offer = host.tradeOffer;
        for (const player of players) {
          if (!current()) return;
          await addExchangeRow(root, offer, { playerId: player.id, annualSalary: player.annualSalary ?? '', contractYears: 3, squadRole: 'STARTER', ...(retained.get(player.id) || {}) });
          if (!current()) return;
        }
        [...root.children].forEach(row => {
          const picker = row.querySelector('[data-extra="player"]'); if (picker) picker.closest('label').hidden = true;
          const remove = row.querySelector('button'); if (remove) remove.hidden = true;
        });
      },
      search: async clubId => {
        const scope = clubId || '';
        if (state.deskSearchScope !== scope) {
          els.marketKeyword.value = '';
          state.deskSearchScope = scope;
        }
        els.marketRows.replaceChildren();
        const contracts = $('#trade-contract-status');
        if (state.deskFreeFilter) {
          [...contracts.options].forEach(option => { option.selected = state.deskFreeFilter.includes(option.value); });
          state.deskFreeFilter = null;
        }
        if (clubId === 'SIMULATION:FREE_AGENT') {
          state.deskFreeFilter = [...contracts.selectedOptions].map(option => option.value);
          [...contracts.options].forEach(option => { option.selected = option.value === 'FREE_AGENT'; });
          els.marketClub.value = '';
        } else els.marketClub.value = clubId || '';
        await loadMarket(1);
      },
      navigationToken:()=>state.workspace?.version(), showTab: showSimTab, confirm: message => app.confirm(message),
      status: (message, error) => showStatus(els.offerStatus, message, error), showDetail: showPlayerDetail
    });
    resetDraftExtras(); syncTradeDesk();
  }
  function currentScenarioPath() { return `/scenarios/${encodeURIComponent(state.scenario.id)}`; }
  function renderWorkbenchFinance() {
    const line = $('#trade-workbench-aside .trade-current-budget'); if (!line) return;
    line.textContent = state.finance && state.finance.initialized ? `当前可用预算 ${money(state.finance.availableBudget)}` : '请在我的空间创建并设定方案预算。';
  }
  function renderTradeFinance() {
    syncTradeDesk();
    const root = $('#trade-budget-readout'), finance = state.finance;state.workspace?.setFinance(finance);
    if (!root) return;
    renderWorkbenchFinance();
    renderBudgetReadout(root, finance);
  }
  function renderBudgetReadout(root, finance) {
    root.replaceChildren();
    if (!finance) { root.textContent = '预算尚未读取。'; return; }
    if (!finance.initialized) { root.textContent = '该方案预算未就绪，请在我的空间完成创建。'; return; }
    const fields = [['账户余额', finance.cashBalance], ['已预留义务', finance.reservedObligations], ['可用预算', finance.availableBudget], ['年度工资承诺', finance.annualSalaryCommitment]];
    fields.forEach(([label, value]) => {
      const item = document.createElement('div'); item.className = 'trade-budget-item';
      const name = document.createElement('span'); name.textContent = label;
      const number = document.createElement('strong'); number.textContent = money(value);
      item.append(name, number); root.append(item);
    });
  }
  function renderTradeRoster() {
    syncTradeDesk();
    const root = $('#trade-roster-summary'); if (!root) return;
    root.replaceChildren();
    if (!state.roster) { root.textContent = '阵容名单尚未读取。'; return; }
    const data = state.roster, players = array(data);
    const title = document.createElement('strong'); title.textContent = `可用球员 ${state.rosterTotal !== undefined ? state.rosterTotal : players.length} 名`;
    root.append(title);
  }
  // ---- 阵容结构（经理视角）：年龄、位置深度、合同与工资，全部来自 roster 只读字段 ----
  const SQUAD_GROUPS = [
    { key: 'GK', label: '门将', codes: ['GK', 'GKP', 'GOALKEEPER'] },
    { key: 'DEF', label: '后卫', codes: ['CB', 'LCB', 'RCB', 'LB', 'RB', 'LWB', 'RWB', 'DEF', 'DEFENDER', 'CENTRE-BACK', 'CENTER-BACK'] },
    { key: 'MID', label: '中场', codes: ['CDM', 'DM', 'CM', 'CAM', 'AM', 'LM', 'RM', 'MID', 'MIDFIELDER', 'DEFENSIVE MIDFIELD', 'CENTRAL MIDFIELD', 'ATTACKING MIDFIELD'] },
    { key: 'FWD', label: '前锋', codes: ['ST', 'CF', 'SS', 'LW', 'RW', 'FW', 'FWD', 'FORWARD', 'STRIKER', 'LEFT WINGER', 'RIGHT WINGER', 'CENTRE-FORWARD', 'CENTER-FORWARD'] }
  ];
  function squadGroup(player) {
    const primary = String(player.primaryPosition || '').toUpperCase();
    for (const group of SQUAD_GROUPS) if (group.codes.includes(primary)) return group.key;
    const codes = String(player.position || '').split(/[,/;|]/).map(code => code.trim().toUpperCase()).filter(Boolean);
    for (const code of codes) for (const group of SQUAD_GROUPS) if (group.codes.includes(code)) return group.key;
    return 'UNKNOWN';
  }
  function formationNeeds(formation) {
    const parts = String(formation || '').split('-').map(Number).filter(value => Number.isInteger(value) && value >= 0);
    const needs = { GK: 1, DEF: 0, MID: 0, FWD: 0 };
    if (parts.length >= 3) { needs.DEF = parts[0]; needs.FWD = parts[parts.length - 1]; needs.MID = parts.slice(1, -1).reduce((sum, value) => sum + value, 0); }
    return needs;
  }
  function compactMoney(value) {
    const number = Number(value);
    if (!Number.isFinite(number)) return '—';
    const sign = number < 0 ? '-' : '', size = Math.abs(number);
    if (size >= 1e9) return `${sign}£${(size / 1e9).toFixed(2)}b`;
    if (size >= 1e6) return `${sign}£${(size / 1e6).toFixed(1)}m`;
    if (size >= 1e3) return `${sign}£${Math.round(size / 1e3)}k`;
    return `${sign}£${Math.round(size)}`;
  }
  function average(values) { const known = values.filter(value => Number.isFinite(value)); return known.length ? known.reduce((sum, value) => sum + value, 0) / known.length : null; }
  // 接口用 null 表示"没有登记"，Number(null) 会变成 0，必须先判空再转换。
  function squadNumber(value) { if (value === null || value === undefined || value === '') return null; const number = Number(value); return Number.isFinite(number) ? number : null; }
  function squadRow(player) {
    const attributes = player.simulatedAttributes || {};
    const endAt = player.contractEndAt ? new Date(player.contractEndAt) : null;
    return {
      id: player.id, name: player.name, position: player.position, group: squadGroup(player),
      age: squadNumber(player.age), overall: squadNumber(attributes.overallrating), potential: squadNumber(attributes.potential),
      value: squadNumber(player.simulatedValue), salary: squadNumber(player.annualSalary), years: squadNumber(player.contractYears),
      role: player.squadRole, status: player.contractStatus || 'UNKNOWN',
      endAt: endAt && !Number.isNaN(endAt.getTime()) ? endAt : null,
      daysRemaining: squadNumber(player.contractDaysRemaining)
    };
  }
  function structureCell(text, className) { const cell = document.createElement('td'); if (className) cell.className = className; cell.textContent = display(text); return cell; }
  function structureHead(labels, alignments) { const row = document.createElement('tr'); labels.forEach((label, index) => { const cell = document.createElement('th'); cell.textContent = label; cell.style.textAlign = alignments[index] || 'left'; row.append(cell); }); return row; }
  function renderSquadStructure() {
    // 单元测试按片段执行本文件，没有 DOM 时直接跳过，不参与交易状态机。
    const root = typeof document === 'undefined' ? null : $('#squad-structure-body'); if (!root) return;
    const caption = $('#squad-structure-save');
    const save = state.selectedSave;
    if (caption) caption.textContent = save ? `${save.teamName || save.name}${save.formation ? ' · ' + save.formation : ''}` : '';
    root.replaceChildren();
    if (!save) { root.textContent = '先在上方选择一份阵容方案。'; return; }
    if (save.saveManaged !== true) { root.textContent = '只有启用后的独立方案才有预算与合同，请先在「我的空间」启用方案。'; return; }
    if (!state.roster) { root.textContent = '阵容尚未读取，请点「更新」重试。'; return; }
    const players = array(state.roster).map(squadRow);
    if (!players.length) { root.textContent = '这份方案暂时没有可用球员。'; return; }
    const slots = Array.isArray(save.slots) ? save.slots : [];
    const starters = slots.filter(slot => slot.starter !== false).length;
    const needs = formationNeeds(save.formation);
    const ages = players.map(player => player.age);
    const salaries = players.map(player => player.salary).filter(value => Number.isFinite(value));
    const values = players.map(player => player.value).filter(value => Number.isFinite(value));
    const contracts = players.filter(player => player.years !== null);
    const averageAge = average(ages), averageOverall = average(players.map(player => player.overall));
    const totalValue = values.length ? values.reduce((sum, value) => sum + value, 0) : null;
    const salaryTotal = salaries.length ? salaries.reduce((sum, value) => sum + value, 0) : null;

    const metrics = document.createElement('div'); metrics.className = 'squad-metrics';
    const metric = (label, value, hint) => {
      const card = document.createElement('article'); card.className = 'squad-metric';
      const name = document.createElement('span'); name.textContent = label;
      const number = document.createElement('strong'); number.textContent = value;
      const note = document.createElement('em'); note.textContent = hint;
      card.append(name, number, note); metrics.append(card);
    };
    metric('阵容人数', String(players.length), `首发 ${starters} 人 · 替补 ${Math.max(0, players.length - starters)} 人`);
    metric('平均年龄', averageAge === null ? '—' : averageAge.toFixed(1), ages.filter(Number.isFinite).length ? `已知 ${ages.filter(Number.isFinite).length} 人 · 平均能力 ${averageOverall === null ? '—' : averageOverall.toFixed(1)}` : '年龄数据未提供');
    metric('阵容身价', compactMoney(totalValue), values.length === players.length ? '全部球员已估值' : `${values.length} / ${players.length} 人有估值`);
    metric('年薪总额', salaryTotal === null ? '未登记' : compactMoney(salaryTotal), salaryTotal === null ? '合同资料尚未初始化' : `${salaries.length} 人已登记 · 均薪 ${compactMoney(salaryTotal / salaries.length)}`);
    metric('合同年限', `${contracts.length} / ${players.length}`, contracts.length ? '已登记到期日的合同' : '尚无签约合同，到期分析待登记');
    root.append(metrics);

    const columns = document.createElement('div'); columns.className = 'squad-columns';

    const depth = document.createElement('section'); depth.className = 'squad-block';
    const depthTitle = document.createElement('h3'); depthTitle.textContent = '位置深度';
    const depthNote = document.createElement('p'); depthNote.className = 'squad-hint'; depthNote.textContent = `按 ${save.formation || '当前'} 阵型核对首发需求；同一球员只计入其首选位置。`;
    const depthTable = document.createElement('table'); depthTable.className = 'squad-table';
    const depthHead = document.createElement('thead'); depthHead.append(structureHead(['位置', '人数', '首发需求', '平均能力', '平均年龄', '身价合计', '判断'], ['left', 'right', 'right', 'right', 'right', 'right', 'left']));
    const depthBody = document.createElement('tbody');
    [...SQUAD_GROUPS, { key: 'UNKNOWN', label: '未标注' }].forEach(group => {
      const groupPlayers = players.filter(player => player.group === group.key);
      if (group.key === 'UNKNOWN' && !groupPlayers.length) return;
      const need = needs[group.key] || 0;
      const gap = group.key === 'UNKNOWN' ? 0 : need - groupPlayers.length;
      const verdict = group.key === 'UNKNOWN' ? '待补位置资料' : gap > 0 ? `缺 ${gap} 人` : gap < 0 ? `富余 ${-gap} 人` : '正好够用';
      const row = document.createElement('tr');
      row.append(structureCell(group.label), structureCell(String(groupPlayers.length), 'squad-num'), structureCell(String(need), 'squad-num'),
        structureCell(average(groupPlayers.map(player => player.overall)) === null ? '—' : average(groupPlayers.map(player => player.overall)).toFixed(1), 'squad-num'),
        structureCell(average(groupPlayers.map(player => player.age)) === null ? '—' : average(groupPlayers.map(player => player.age)).toFixed(1), 'squad-num'),
        structureCell(groupPlayers.some(player => Number.isFinite(player.value)) ? compactMoney(groupPlayers.filter(player => Number.isFinite(player.value)).reduce((sum, player) => sum + player.value, 0)) : '—', 'squad-num'));
      const stateCell = document.createElement('td'); stateCell.textContent = verdict;
      stateCell.className = group.key !== 'UNKNOWN' && gap > 0 ? 'squad-gap' : group.key !== 'UNKNOWN' && gap < 0 ? 'squad-surplus' : '';
      row.append(stateCell); depthBody.append(row);
    });
    depthTable.append(depthHead, depthBody); const depthScroll = document.createElement('div'); depthScroll.className = 'squad-table-scroll'; depthScroll.append(depthTable); depth.append(depthTitle, depthNote, depthScroll);

    const ageBlock = document.createElement('section'); ageBlock.className = 'squad-block';
    const ageTitle = document.createElement('h3'); ageTitle.textContent = '年龄结构';
    const buckets = [{ label: '20 岁及以下', test: age => age <= 20 }, { label: '21–23 岁', test: age => age >= 21 && age <= 23 }, { label: '24–26 岁', test: age => age >= 24 && age <= 26 }, { label: '27–29 岁', test: age => age >= 27 && age <= 29 }, { label: '30–32 岁', test: age => age >= 30 && age <= 32 }, { label: '33 岁及以上', test: age => age >= 33 }];
    const maxCount = Math.max(1, ...buckets.map(bucket => players.filter(player => Number.isFinite(player.age) && bucket.test(player.age)).length));
    const ageChart = document.createElement('div'); ageChart.className = 'squad-ages';
    buckets.forEach(bucket => {
      const count = players.filter(player => Number.isFinite(player.age) && bucket.test(player.age)).length;
      const line = document.createElement('div'); line.className = 'squad-age-line';
      const label = document.createElement('span'); label.textContent = bucket.label;
      const track = document.createElement('div'); track.className = 'squad-age-track';
      const bar = document.createElement('div'); bar.className = 'squad-age-bar'; bar.style.width = `${(count / maxCount) * 100}%`;
      if (bucket.label === '33 岁及以上') bar.classList.add('is-old');
      if (bucket.label === '20 岁及以下') bar.classList.add('is-young');
      track.append(bar);
      const value = document.createElement('strong'); value.textContent = String(count);
      line.append(label, track, value); ageChart.append(line);
    });
    const ageNote = document.createElement('p'); ageNote.className = 'squad-hint';
    const oldCount = players.filter(player => Number.isFinite(player.age) && player.age >= 30).length;
    const youngCount = players.filter(player => Number.isFinite(player.age) && player.age <= 21).length;
    ageNote.textContent = `30 岁以上 ${oldCount} 人，21 岁及以下 ${youngCount} 人。`;
    ageBlock.append(ageTitle, ageChart, ageNote);

    columns.append(depth, ageBlock); root.append(columns);

    const contractBlock = document.createElement('section'); contractBlock.className = 'squad-block';
    const contractTitle = document.createElement('h3'); contractTitle.textContent = '合同与到期';
    const contractNote = document.createElement('p'); contractNote.className = 'squad-hint';
    contractNote.textContent = contracts.length ? '按合同到期日排序；未登记年限的球员列在最后，不会推算日期。' : '这份方案还没有签约合同，只有初始化过的年薪会显示在「年薪」列。';
    const contractTable = document.createElement('table'); contractTable.className = 'squad-table squad-contract-table';
    const contractHead = document.createElement('thead'); contractHead.append(structureHead(['球员', '位置', '年龄', '能力', '年薪', '合同', '到期', '角色'], ['left', 'left', 'right', 'right', 'right', 'right', 'right', 'left']));
    const contractBody = document.createElement('tbody');
    const roleLabels = { CORE: '核心', STARTER: '首发', ROTATION: '轮换', BENCH: '替补' };
    const ordered = [...players].sort((left, right) => {
      if (left.endAt && right.endAt) return left.endAt - right.endAt;
      if (left.endAt) return -1;
      if (right.endAt) return 1;
      return (right.age || 0) - (left.age || 0);
    });
    ordered.forEach(player => {
      const row = document.createElement('tr');
      const nameCell = document.createElement('td'); nameCell.className = 'squad-name';
      const nameButton = document.createElement('button'); nameButton.type = 'button'; nameButton.className = 'squad-player-link';
      nameButton.textContent = player.name; nameButton.title = `查看 ${player.name} 的资料`;
      nameButton.addEventListener('click', () => openRosterPlayer(player));
      nameCell.append(nameButton);
      row.append(nameCell,
        structureCell(player.position ? app.positionLabel(player.position) : '未标注'),
        structureCell(player.age === null ? '—' : String(player.age), 'squad-num'),
        structureCell(player.overall === null ? '—' : String(player.overall), 'squad-num'),
        structureCell(Number.isFinite(player.salary) ? compactMoney(player.salary) : '—', 'squad-num'),
        structureCell(player.years === null ? '未登记' : `${player.years} 年`, 'squad-num'),
        structureCell(player.endAt ? player.endAt.toISOString().slice(0, 10) : player.years === null ? '—' : '待签约日期', 'squad-num'),
        structureCell(player.role ? roleLabels[player.role] || player.role : '—'));
      if (player.daysRemaining !== null && player.daysRemaining <= 365) row.classList.add('squad-expiring');
      contractBody.append(row);
    });
    contractTable.append(contractHead, contractBody); const contractScroll = document.createElement('div'); contractScroll.className = 'squad-table-scroll'; contractScroll.append(contractTable); contractBlock.append(contractTitle, contractNote, contractScroll); root.append(contractBlock);

    const notes = [];
    if (averageAge !== null && averageAge >= 28) notes.push({ level: 'warn', text: `阵容平均年龄 ${averageAge.toFixed(1)} 岁，30 岁以上 ${oldCount} 人；轮换与接班需要提前安排。` });
    if (averageAge !== null && averageAge < 25 && oldCount <= 2) notes.push({ level: 'ok', text: `阵容平均年龄 ${averageAge.toFixed(1)} 岁，处于建设期；即战力与经验可能不足。` });
    SQUAD_GROUPS.forEach(group => {
      const count = players.filter(player => player.group === group.key).length;
      const need = needs[group.key] || 0;
      if (need && count < need) notes.push({ level: 'warn', text: `${group.label}只有 ${count} 人，${save.formation || '当前阵型'} 需要 ${need} 人，缺 ${need - count} 人。` });
      else if (need && count - need >= 3) notes.push({ level: 'muted', text: `${group.label} ${count} 人而阵型只用 ${need} 人，多出的 ${count - need} 人需要出场时间，可考虑轮换或外租。` });
    });
    const expiring = players.filter(player => player.daysRemaining !== null && player.daysRemaining <= 365);
    if (expiring.length) notes.push({ level: 'warn', text: `${expiring.length} 人合同一年内到期：${expiring.map(player => player.name).join('、')}。` });
    const missingContracts = players.filter(player => player.years === null).length;
    if (missingContracts) notes.push({ level: 'muted', text: `${missingContracts} 人没有登记合同年限，工资与到期结论只覆盖已登记部分。` });
    if (values.length === players.length && totalValue) {
      const top = [...players].filter(player => Number.isFinite(player.value)).sort((left, right) => right.value - left.value).slice(0, 3);
      const share = top.reduce((sum, player) => sum + player.value, 0) / totalValue;
      if (share >= 0.4) notes.push({ level: 'muted', text: `身价最高的三人（${top.map(player => player.name).join('、')}）占全队 ${Math.round(share * 100)}%，资产集中度偏高。` });
    }
    if (!notes.length) notes.push({ level: 'ok', text: '阵容人数、年龄与位置分布都没有明显缺口。' });
    const noteBlock = document.createElement('section'); noteBlock.className = 'squad-block squad-notes';
    const noteTitle = document.createElement('h3'); noteTitle.textContent = '结论与建议';
    const noteList = document.createElement('ul');
    notes.slice(0, 5).forEach(note => { const item = document.createElement('li'); item.className = `squad-note is-${note.level}`; item.textContent = note.text; noteList.append(item); });
    noteBlock.append(noteTitle, noteList); root.append(noteBlock);
  }
  async function loadTradeContext() {
    const serial = ++state.tradeSerial, save = state.selectedSave;
    if (!save || save.saveManaged !== true || !state.scenario || !selectedClubId()) { state.finance = state.context = state.roster = null; renderTradeFinance(); renderTradeRoster(); if (typeof renderSquadStructure === 'function') renderSquadStructure(); return false; }
    const scenarioId = state.scenario.id, actingClub = selectedClubId(), path = currentScenarioPath(), suffix = `?${query({ actingClub })}`;
    const current = () => serial === state.tradeSerial && state.selectedSave && state.selectedSave.id === save.id && state.scenario && state.scenario.id === scenarioId && selectedClubId() === actingClub;
    const results = await Promise.allSettled([api(`${path}/context${suffix}`), api(`${path}/finance${suffix}`), api(`${path}/roster${suffix}&page=1&pageSize=100`)]);
    if (!current()) return false;
    const [context, finance, roster] = results;
    const errors = results.filter(result => result.status === 'rejected').map(result => app.failureMessage(result.reason));
    if (errors.length) { showStatus($('#trade-context-status'), errors.join('；'), true); return false; }
    state.context = context.value.data || null;
    if (!state.context || state.context.lineupId !== save.id) {
      const response = await api(`${path}/context`, { method: 'POST', body: JSON.stringify({ actingClub, lineupId: save.id, ...(state.context && state.context.version !== undefined ? { expectedVersion: state.context.version } : {}) }) });
      if (!current()) return false;
      state.context = response.data || null;
    }
    if (!state.context || state.context.lineupId !== save.id) throw new Error('方案加载失败，请刷新。');
    $('#trade-lineup').replaceChildren(new Option(save.name, save.id)); $('#trade-lineup').value = save.id;
    state.finance = finance.value.data || null; state.roster = roster.value.data || null;
    state.rosterTotal = roster.value.meta && roster.value.meta.total;
    renderTradeFinance(); renderTradeRoster(); if (typeof renderSquadStructure === 'function') renderSquadStructure(); refreshOfferButton(); return true;
  }
  async function openTradeLineup(detail) {
    if (!state.user || !state.user.id) { showStatus($('#trade-context-status'), '请先登录。', true); return false; }
    if (!detail || typeof detail.lineupId !== 'string' || !detail.lineupId.trim() || detail.lineupId.length > 160) {
      showStatus($('#trade-context-status'), '阵容方案入口无效。', true); return false;
    }
    // The ID is only a hint; the owned save and all context fields are re-read from the server.
    const result = await loadLineupSaves(detail.lineupId);
    if (!result) return false;
    if (!detail.recommendation) { showSimTab('market'); return true; }
    if (document.documentElement.dataset.workspaceView !== 'simulation' ||
        state.selectedSave?.id !== detail.lineupId || state.workspace?.current() !== 'hub') return false;
    return locateRecommendation(detail.recommendation);
  }
  async function locateRecommendation({playerId,sourceType}) {
    const serial = state.serial, view = state.workspace.version();
    const current = () => serial === state.serial && state.workspace.isCurrent(view) &&
      document.documentElement.dataset.workspaceView === 'simulation';
    const status = $('#trade-context-status');
    showStatus(status,'正在定位推荐球员…');
    try {
      const params = query({targetSource:sourceType,targetPlayerId:playerId,page:1,pageSize:2});
      const response = await api(`${currentScenarioPath()}/market?${params}`);
      if (!current()) return false;
      const matches = array(response.data);
      if (matches.length !== 1 || Number(response.meta?.total ?? matches.length) !== 1) {
        showStatus(status,'该存档中未找到唯一对应的球员，请返回俱乐部选择其他存档。',true);
        return false;
      }
      showStatus(status,'');
      showPlayerDetail(matches[0]);
      return true;
    } catch (error) {
      if (current()) showStatus(status,app.failureMessage(error),true);
      return false;
    }
  }
  // 阵容表里的球员不在候选目录中，先把名单字段还原成详情所需的形状再打开同一张资料卡。
  function openRosterPlayer(row) {
    const cached = state.playerCandidates.get(row.id) || {};
    const save = state.selectedSave || {};
    const player = {
      ...cached,
      id: row.id, name: cached.name || row.name,
      position: row.position || cached.position,
      age: row.age === null ? cached.age : row.age,
      gameAttributes: { ...(cached.gameAttributes || {}), overallrating: row.overall, potential: row.potential },
      annualSalary: row.salary === null ? cached.annualSalary : row.salary,
      simulatedValuation: row.value === null ? cached.simulatedValuation : row.value,
      contractStatus: row.status || cached.contractStatus,
      clubName: cached.clubName || (cached.playingClub ? clubName(cached.playingClub) : null) || save.teamName || save.name
    };
    showPlayerDetail(player, { hideQuote: true });
  }
  // 报价按钮被挡住时说清楚缺哪一步，而不是只变灰。
  function quoteBlockReason(player) {
    if (!state.user || !state.user.id) return '登录后才能起草报价。';
    if (!state.scenario) return '先在「我的空间」选择一份模拟场景。';
    if (!player || !player.id) return '这名球员在场景里没有身份，暂时不能报价。';
    const club = selectedClubId();
    if (!club) return '先在交易台选择一份已启用的阵容方案。';
    if (player.owningClub && player.owningClub === club) return '他已经在你的球队里，不需要报价。';
    if (explicitFreeAgent(player)) return '';
    if (!player.owningClub) return '他还没有归属球队，等归属核对后再报价。';
    if (player.availability !== 'AVAILABLE') return `${clubName(player.owningClub)}没有把他挂牌，不能直接报价。`;
    return '';
  }
  const squadGroupLabels = { GK: '门将', DEF: '后卫', MID: '中场', FWD: '前锋' };
  function squadOverall(player) {
    const known = Number(player && player.overall);
    if (Number.isFinite(known)) return known;
    const attributes = player && (player.gameAttributes || player.simulatedAttributes) || {};
    const value = Number(attributes.overallrating);
    return Number.isFinite(value) ? value : null;
  }
  // 队内同位置对照只用手上已读到的名单，不额外请求接口。
  function squadPeers(player) {
    const roster = Array.isArray(state.roster) ? state.roster : [];
    if (!state.selectedSave || !roster.length) return null;
    const own = squadOverall(player);
    if (own === null) return null;
    const group = squadGroup(player);
    if (!squadGroupLabels[group]) return null;
    const starters = new Set((Array.isArray(state.selectedSave.slots) ? state.selectedSave.slots : [])
      .filter(slot => slot.playerId && slot.starter !== false).map(slot => slot.playerId));
    const cohort = roster.map(squadRow).filter(row => row.group === group && row.overall !== null)
      .map(row => ({ ...row, starter: starters.has(row.id), self: row.id === player.id }));
    if (cohort.length < 2) return null;
    const rank = 1 + cohort.filter(row => row.overall > own).length;
    const starter = cohort.filter(row => row.starter).sort((left, right) => right.overall - left.overall)[0] || null;
    return { label: squadGroupLabels[group], own, rank, total: cohort.length, starter, selfRow: cohort.find(row => row.self) || null };
  }
  function renderSquadCompare(root, player) {
    const peers = squadPeers(player);
    if (!peers) return;
    const section = document.createElement('section'); section.className = 'trade-compare';
    const title = document.createElement('h4'); title.textContent = `队内同位置 · ${peers.label}`;
    const line = document.createElement('p'); line.className = 'trade-compare-line';
    const total = document.createElement('span'); total.textContent = `${peers.total} 人`;
    const rank = document.createElement('strong'); rank.textContent = `能力第 ${peers.rank}`;
    const share = document.createElement('span');
    share.textContent = `高于 ${Math.round((peers.total - peers.rank) / Math.max(1, peers.total - 1) * 100)}% 的同位置队友`;
    line.append(total, rank, share);
    const note = document.createElement('p'); note.className = 'trade-compare-note';
    const starter = peers.starter, diff = starter ? starter.overall - peers.own : 0;
    const who = peers.selfRow ? '你' : '这名球员';
    if (starter && starter.id === player.id) note.textContent = '他现在就在这个位置的首发名单里。';
    else if (starter) {
      const link = document.createElement('button'); link.type = 'button'; link.className = 'trade-compare-link'; link.textContent = starter.name;
      link.title = `查看 ${starter.name} 的资料`;
      link.addEventListener('click', () => openRosterPlayer(starter));
      const lead = document.createElement('span');
      lead.textContent = `${peers.selfRow ? '同位置首发' : '若加盟，同位置首发'} `;
      const tail = document.createElement('span');
      tail.textContent = diff === 0 ? `（${starter.overall}），能力持平。` : `（${starter.overall}），比${who}${diff > 0 ? '高' : '低'} ${Math.abs(diff)} 分。`;
      note.append(lead, link, tail);
    } else note.textContent = '这份方案还没有指定这个位置的首发。';
    section.append(title, line, note); root.append(section);
  }
  function showPlayerDetail(player, options = {}) {
    const root = $('#trade-player-detail'); root.replaceChildren(); root.dataset.playerId = player.id;
    const heading = document.createElement('div'); heading.className = 'trade-player-heading';
    const name = document.createElement('h3'); name.textContent = display(player.name); heading.append(media('player', originalPlayerId(player), display(player.name)), name); root.append(heading);
    const facts = [
      ['当前球队', player.clubName || (player.playingClub ? clubName(player.playingClub) : null)], ['位置', player.position],
      ['FC 综合能力', player.gameAttributes && player.gameAttributes.overallrating], ['FC 成长空间', player.gameAttributes && player.gameAttributes.potential],
      ['年龄', player.age], ['模拟参考价', player.simulatedValuation === undefined || player.simulatedValuation === null ? '读取中…' : money(player.simulatedValuation)],
      ['合同状态', contractLabels[player.contractStatus] || player.contractStatus], ['工资', player.annualSalary === undefined || player.annualSalary === null ? null : `${money(player.annualSalary)}`],
      ['数据来源', player.originType === 'GAME' ? 'FC 26 快照' : player.originType === 'REAL' ? '英超发布目录' : player.originType]
    ];
    const grid = document.createElement('dl'); grid.className = 'trade-player-facts';
    facts.forEach(([label, value]) => { const term = document.createElement('dt'); term.textContent = label; const detail = document.createElement('dd'); detail.textContent = display(value, '—'); grid.append(term, detail); });
    root.append(grid);
    const valuationCell = grid.querySelectorAll('dd')[5];
    renderSquadCompare(root, player);
    const actions = document.createElement('div'); actions.className = 'trade-quote-actions';
    const manual = document.createElement('button'), agent = document.createElement('button');
    manual.type = agent.type = 'button';
    manual.className = 'primary-button'; manual.textContent = '我来起草报价';
    agent.className = 'quiet-button'; agent.textContent = 'Agent帮我起草报价';
    actions.append(manual, agent);
    const lineupId = state.selectedSave?.id;
    manual.addEventListener('click', () => { $('#trade-player-dialog').close(); selectOfferPlayer(player); });
    agent.addEventListener('click', () => {
      if (quoteBlockReason(player) || !lineupId || state.selectedSave?.id !== lineupId) return;
      $('#trade-player-dialog').close();
      showSimTab('hub');
      window.fcTradeAgent.openPlayer(lineupId, player.id);
    });
    function refreshQuoteActions() {
      const blocked = quoteBlockReason(player);
      manual.disabled = agent.disabled = Boolean(blocked);
      manual.title = agent.title = blocked;
      if (app.explain) app.explain(manual, blocked);
    }
    if (!options.hideQuote) { root.append(actions); refreshQuoteActions(); }
    $('#trade-player-dialog').showModal();
    loadPlayerProfile(root,player,refreshQuoteActions);
    if (state.scenario) api(`${currentScenarioPath()}/valuation?${query({ playerId: player.id })}`)
      .then(response => { if (root.dataset.playerId !== player.id) return; const value = response.data || {}; valuationCell.textContent = money(value.amount); })
      .catch(error => { if (root.dataset.playerId === player.id) valuationCell.textContent = app.failureMessage(error); });
  }
  async function loadPlayerProfile(root,player,refreshQuoteActions) {
    if (!state.scenario) return;
    const scenarioId=state.scenario.id,path=`${currentScenarioPath()}/profiles/${encodeURIComponent(player.id)}`;
    const section=document.createElement('details'); section.className='trade-profile-editor'; const summary=document.createElement('summary'); summary.textContent='模拟资料设定'; section.append(summary); root.append(section);

    const status=document.createElement('p'); status.setAttribute('role','status'); section.append(status);
    try {
      const response=await api(path); if (!state.scenario || state.scenario.id!==scenarioId || root.dataset.playerId!==player.id) return;
      const profile=response.data && (response.data.profile || response.data) || {};
      const info=document.createElement('p'); info.textContent=`合同：${contractLabels[profile.contractStatus] || '—'} · 模拟身价：${money(profile.simulatedValue)} · 解约金：${money(profile.releaseClauseAmount)}`; section.insertBefore(info,status);
      const owner=state.scenario.ownerId === (state.user && (state.user.id || state.user.userId));
      if (!owner) return;
      const form=document.createElement('form'); form.className='trade-profile-form';
      const fields={ contractStatus:tradeSelect(Object.entries(contractLabels).filter(([id])=>id!=='ACTIVE'),profile.contractStatus || 'UNKNOWN'), age:tradeInput(profile.age ?? '', 'number'), annualSalary:tradeInput(profile.annualSalary ?? ''), simulatedValue:tradeInput(profile.simulatedValue ?? ''), releaseClauseAmount:tradeInput(profile.releaseClauseAmount ?? ''), reason:tradeInput(profile.reason || '') };
      fields.age.min='16'; fields.age.max='55'; fields.reason.maxLength=500; fields.reason.required=true;
      const labels={contractStatus:'模拟合同状态',age:'模拟年龄（可留空）',annualSalary:'模拟年薪（GBP，可留空）',simulatedValue:'模拟身价（GBP，可留空）',releaseClauseAmount:'模拟解约金（GBP，可留空）',reason:'设定依据'};
      Object.entries(fields).forEach(([key,node])=>{node.name=key;form.append(tradeField(labels[key],node));});
      const button=document.createElement('button'); button.type='submit'; button.className='small-action'; button.textContent='保存模拟资料'; form.append(button);section.insertBefore(form,status);
      form.addEventListener('submit',async event=>{
        event.preventDefault(); const body={contractStatus:fields.contractStatus.value,confirmSimulationOnly:true,reason:fields.reason.value.trim()};
        if(!body.reason) {showStatus(status,'请填写模拟设定依据。',true);return;}
        const age=fields.age.value.trim();if(age && (!/^\d+$/.test(age) || Number(age)<16 || Number(age)>55)) {showStatus(status,'模拟年龄须为 16–55 的整数。',true);return;} body.age=age?Number(age):null;
        for(const name of ['annualSalary','simulatedValue','releaseClauseAmount']) {const text=fields[name].value.trim();if(text && !formNumber(text)) {showStatus(status,'金额须为非负 GBP 数值，最多两位小数。',true);return;}body[name]=text || null;}
        if(profile.version!==undefined && profile.version!==null) body.expectedVersion=profile.version;
        if(body.contractStatus==='FREE_AGENT' && player.owningClub) {
          if(!(await app.confirm(`确认将 ${player.name} 设为自由球员？这会解除其在当前模拟场景的球队归属，并移除当前选定阵容中的球员槽位。真实资料不受影响。`))) return;
          body.releaseToFreeAgency=true;
        }
        if (!state.scenario || state.scenario.id!==scenarioId || root.dataset.playerId!==player.id) return;
        const key=commandKey('profile',player.id,profile.version,body);button.disabled=true;
        try {
          const saved=await api(path,{method:'PUT',body:JSON.stringify({...body,idempotencyKey:key.idempotencyKey})});state.commandKeys.delete(key.signature);
          if (!state.scenario || state.scenario.id!==scenarioId || root.dataset.playerId!==player.id) return;
          Object.assign(profile,saved.data && (saved.data.profile || saved.data) || body);
          Object.assign(player,{contractStatus:profile.contractStatus,annualSalary:profile.annualSalary,releaseClauseAmount:profile.releaseClauseAmount,simulatedValuation:profile.simulatedValue,contractSource:'SIMULATED',...(profile.contractStatus==='FREE_AGENT'?{owningClub:null,playingClub:null,availability:'FREE_AGENT'}:{})});
          refreshQuoteActions();info.textContent=`合同：${contractLabels[profile.contractStatus] || '—'} · 模拟身价：${money(profile.simulatedValue)} · 解约金：${money(profile.releaseClauseAmount)}`;
          showStatus(status,'模拟资料已保存。');await Promise.all([loadMarket(1),loadTradeContext()]);button.disabled=false;
        } catch(error) {showStatus(status,app.failureMessage(error),true);button.disabled=false;}
      });
    } catch(error) { if(root.dataset.playerId===player.id) showStatus(status,app.failureMessage(error),true); }
  }
  function renderHistoryFinance() {
    const section=$('.transfer-history-panel');let root=$('#trade-history-finance');
    if(!root){root=document.createElement('div');root.id='trade-history-finance';root.className='trade-history-finance';$('.panel-heading',section).append(root);}
    root.replaceChildren();const open=document.createElement('button');open.type='button';open.className='quiet-button';open.textContent='财务流水';
    open.addEventListener('click',()=>{const dialog=state.workspace.ledger,token=dialog.open('财务流水');const labels={INIT:'初始资金',INIT_AI_SIMULATED:'球队初始资金',INITIAL_BUDGET_ADJUSTMENT:'预算调整',SALE_INCOME:'转会收入',SIGNING_FEE:'签字费',OBLIGATION_PAYMENT:'到期付款',OBLIGATION_INCOME:'到期收款',INITIAL_BUDGET:'初始资金',TRANSFER_INCOME:'转会收入',TRANSFER_EXPENSE:'转会支出',TRANSFER_FEE:'转会费',INSTALLMENT:'分期付款',SIGNING_BONUS:'签字费',AGENT_FEE:'经纪费',LOAN_FEE:'租借费',BUYOUT:'买断',BONUS:'奖金',SELL_ON:'转售分成'};
      dialog.render(token,(state.finance?.entries||[]).map(entry=>[timestamp(entry.recordedAt),labels[entry.type]||'收支记录',money(entry.amount)]));});root.append(open);
  }
  async function loadObligations() {
    const root = $('#trade-obligations'); if (!root) return;
    if (!state.scenario || !selectedClubId()) { root.textContent = '请先选择阵容方案。'; return; }
    const scenarioId = state.scenario.id, clubId = selectedClubId(), serial = state.serial, requestSerial = ++state.pendingSerial;
    root.textContent = '正在读取待办…';
    try {
      const [obligationResult, loanResult, clauseResult, rosterResult] = await Promise.allSettled([
        api(`${currentScenarioPath()}/obligations?${query({ actingClub: clubId })}`),
        api(`${currentScenarioPath()}/loans?${query({ actingClub: clubId })}`),
        loadAllTradeRows(`${currentScenarioPath()}/extras/clauses`, { actingClub: clubId }),
        loadAllTradeRows(`${currentScenarioPath()}/roster`, { actingClub: clubId })
      ]);
      if (serial !== state.serial || requestSerial !== state.pendingSerial || !state.scenario || state.scenario.id !== scenarioId || selectedClubId() !== clubId) return;
      if (obligationResult.status === 'rejected') throw obligationResult.reason;
      const obligations = array(obligationResult.value.data); state.obligations = obligations; root.replaceChildren();
      obligations.filter(item => !item.clauseId).forEach(item => {
        const card = document.createElement('article'); card.className = 'trade-obligation';
        const title = document.createElement('strong'); title.textContent = `${item.type === 'INSTALLMENT' ? `分期付款 · 第 ${item.sequenceNumber} 期` : display(item.type || item.kind, '待处理义务')} · ${money(item.amount)}`;
        const info = document.createElement('p'); info.textContent = [item.playerName || playerName(item.playerId), item.dueAt ? `到期 ${timestamp(item.dueAt)}` : '', item.status === 'SETTLED' ? '已支付' : item.status === 'PENDING' ? '待支付' : item.status ? `状态 ${item.status}` : ''].filter(Boolean).join(' · ');
        card.append(title, info);
        if (!item.clauseId && (item.status === 'PENDING' || item.status === 'TRIGGERED_PENDING_SETTLEMENT' || item.status === 'DUE')) {
          const button = document.createElement('button'); button.type = 'button'; button.className = 'small-action'; button.textContent = '确认结算';
          button.addEventListener('click', () => settleObligation(item, button)); card.append(button);
        }
        root.append(card);
      });
      const loans = loanResult.status === 'fulfilled' ? array(loanResult.value.data).filter(item => item.status === 'ACTIVE') : [];
      loans.forEach(item => {
        const card = document.createElement('article'); card.className = 'trade-obligation';
        const title = document.createElement('strong'); title.textContent = `租借待办 · ${playerName(item.playerId)}`;
        const info = document.createElement('p'); info.textContent = `${clubName(item.ownerClub)} → ${clubName(item.borrowerClub)} · 原定结束 ${timestamp(item.endsAt)}`;
        card.append(title, info);
        if (item.buyoutType !== 'MANDATORY') {
          const button = document.createElement('button'); button.type = 'button'; button.className = 'small-action'; button.textContent = '手动归还';
          button.addEventListener('click', () => returnLoan(item, button)); card.append(button);
        }
        if (item.borrowerClub === clubId && item.buyoutType && item.buyoutType !== 'NONE') {
          const clauseRow = clauseResult.status === 'fulfilled' ? clauseResult.value.find(row => row.clause.type === 'BUYOUT' && row.clause.transferId === item.transferId) : null;
          const amount = document.createElement('p'); amount.textContent = `${item.buyoutType === 'MANDATORY' ? '强制' : '可选'}买断 · ${money(item.buyoutAmount)}`; card.append(amount);
          if (clauseRow) { const button = document.createElement('button'); button.type = 'button'; button.className = 'small-action'; button.textContent = '确认买断'; button.addEventListener('click', () => executeExtra('buyout', item, clauseRow.clause, button)); card.append(button); }
        }
        root.append(card);
      });
      if (!obligations.length && !loans.length) root.textContent = '暂无待办';
      if (clauseResult.status === 'fulfilled') renderSignedClauses(root, clauseResult.value);
      if (rosterResult.status === 'fulfilled') renderPerformanceSimulator(root, rosterResult.value);
      const errors = [loanResult,clauseResult,rosterResult].filter(result => result.status === 'rejected').map(result => app.failureMessage(result.reason));
      showStatus($('#trade-pending-status'), errors.length ? `部分内容读取失败：${errors.join('；')}` : '', errors.length > 0);
    } catch (error) { if (serial !== state.serial || requestSerial !== state.pendingSerial || !state.scenario || state.scenario.id !== scenarioId || selectedClubId() !== clubId) return; root.replaceChildren(); showStatus($('#trade-pending-status'), app.failureMessage(error), true); }
  }
  async function loadAllTradeRows(path, filters) {
    const rows=[]; let page=1,total;
    do { const response=await api(`${path}?${query({...filters,page,pageSize:100})}`); const batch=array(response.data); rows.push(...batch); total=directoryTotal(response,batch.length); page++; if (!batch.length) break; } while(rows.length<total);
    return rows;
  }
  function renderSignedClauses(root, rows) {
    const pending = rows.filter(row => row.clause.status === 'TRIGGERED_PENDING_SETTLEMENT' && row.clause.type !== 'BUYOUT');
    const rest = rows.filter(row => !pending.includes(row));
    function card(row, target) {
      const clause=row.clause, article=document.createElement('article'); article.className='trade-obligation';
      const title=document.createElement('strong'); title.textContent=`${clauseLabels[clause.type] || clause.type} · ${row.player && row.player.displayName || playerName(row.transfer.playerId)}`;
      const right=['BUYBACK','FIRST_REFUSAL'].includes(clause.type);
      const info=document.createElement('p'); info.textContent=[clause.amount ? money(clause.amount) : '',clause.percentage ? `${clause.percentage}%` : '',clause.conditionType ? `模拟${conditionLabels[clause.conditionType]}达到 ${clause.threshold} 次` : '',`${right ? '权利方' : '受益方'} ${clubName(clause.beneficiaryClub)}`, `${right ? '履约方' : '付款方'} ${clubName(clause.debtorClub)}`,({ACTIVE:'有效',TRIGGERED_PENDING_SETTLEMENT:'已触发，待手动结算',SETTLED:'已结算',EXERCISE_REQUESTED:'已申请，待另行谈判',EXERCISED:'已行使',LAPSED:'已失效'})[clause.status] || clause.status].filter(Boolean).join(' · ');
      article.append(title,info);
      if(clause.status==='TRIGGERED_PENDING_SETTLEMENT' && ['SELL_ON','BONUS'].includes(clause.type) && clause.debtorClub===selectedClubId()) {
        const button=document.createElement('button'); button.type='button'; button.className='small-action'; button.textContent='确认结算条款'; button.addEventListener('click',()=>executeExtra('clause-settle',row,clause,button)); article.append(button);
      }
      if(clause.status==='ACTIVE' && ['BUYBACK','FIRST_REFUSAL'].includes(clause.type) && clause.beneficiaryClub===selectedClubId()) {
        const button=document.createElement('button'); button.type='button'; button.className='small-action'; button.textContent='申请行使权利'; button.addEventListener('click',()=>executeExtra('exercise',row,clause,button)); article.append(button);
      }
      target.append(article);
    }
    pending.forEach(row=>card(row,root));
    if(rest.length) { const details=document.createElement('details'); details.className='trade-clause-overview'; const summary=document.createElement('summary'); summary.textContent=`已签条款 ${rest.length} 项`; details.append(summary); const grid=document.createElement('div'); grid.className='trade-clause-grid'; rest.forEach(row=>card(row,grid)); details.append(grid); root.append(details); }
  }
  function renderPerformanceSimulator(root, players) {
    const details=document.createElement('div');details.className='trade-performance';const launch=document.createElement('button');launch.type='button';launch.className='quiet-button';launch.textContent='表现事件';root.append(launch);
    const form=document.createElement('form'); form.className='trade-performance-form';
    const picker=tradeSelect([['','选择当前可用球员'],...players.map(player=>[player.id,player.name])]); picker.required=true;
    const seed=tradeInput(); seed.inputMode='numeric';
    const button=document.createElement('button'); button.type='submit'; button.className='small-action'; button.textContent='生成模拟事件';
    const output=document.createElement('p'); output.setAttribute('role','status');
    form.append(tradeField('球员',picker),tradeField('随机种子（可选）',seed),button); details.append(form,output);launch.addEventListener('click',()=>{const dialog=state.workspace.performance;dialog.open('表现事件');dialog.body.replaceChildren(details);});
    form.addEventListener('submit',async event=>{
      event.preventDefault(); const seedText=seed.value.trim();
      if(!picker.value || (seedText && (!/^-?\d+$/.test(seedText) || !Number.isSafeInteger(Number(seedText))))) { showStatus(output,'请选择球员，并填写有效整数种子。',true); return; }
      const scenarioId=state.scenario.id,clubId=selectedClubId(),body={actingClub:clubId,playerId:picker.value,...(seedText?{seed:Number(seedText)}:{})};
      const key=commandKey('performance',picker.value,state.tradeSerial,body); button.disabled=true;
      try {
        const response=await api(`${currentScenarioPath()}/extras/events/simulate`,{method:'POST',body:JSON.stringify({...body,idempotencyKey:key.idempotencyKey})}); state.commandKeys.delete(key.signature);
        if(!state.scenario || scenarioId!==state.scenario.id || clubId!==selectedClubId()) return;
        const data=response.data || {},totals=data.totals || {}; await loadObligations();
        showStatus($('#trade-pending-status'),`已生成模拟事件：${Object.entries(conditionLabels).map(([name,label])=>`${label}累计 ${display(totals[name])}`).join(' · ')}；触发 ${(data.triggeredClauseIds || []).length} 项条款，待手动结算。`);
      } catch(error) { showStatus(output,app.failureMessage(error),true); button.disabled=false; }
    });
  }
  async function executeExtra(action,item,clause,button) {
    if (!state.scenario) return;
    const scenarioId=state.scenario.id,clubId=selectedClubId(),serial=state.tradeSerial;
    const question=action==='buyout'?`确认支付 ${money(item.buyoutAmount)} 买断 ${playerName(item.playerId)}？`:action==='clause-settle'?`确认手动结算 ${money(clause.amount)}？`:'确认申请行使此权利？申请后仍须另行谈判、签约与结算。';
    if(!(await app.confirm(question))) return;
    if (!state.scenario || state.scenario.id!==scenarioId || selectedClubId()!==clubId || state.tradeSerial!==serial) return;
    const body={actingClub:clubId,expectedVersion:clause.version},key=commandKey(action,clause.id,clause.version,body);
    const suffix=action==='buyout'?`loans/${encodeURIComponent(item.id)}/buyout`:`clauses/${encodeURIComponent(clause.id)}/${action==='exercise'?'exercise':'settle'}`;
    button.disabled=true;
    try {
      await api(`${currentScenarioPath()}/extras/${suffix}`,{method:'POST',body:JSON.stringify({...body,idempotencyKey:key.idempotencyKey})}); state.commandKeys.delete(key.signature);
      if (!state.scenario || state.scenario.id!==scenarioId || selectedClubId()!==clubId || state.tradeSerial!==serial) return;
      await Promise.all([loadObligations(),loadTradeContext(),loadMarket(1),loadTransfers()]);
      showStatus($('#trade-pending-status'),action==='exercise'?'权利申请已记录。请从市场为该球员另建报价，继续谈判。':'服务器已确认结算。');
    } catch(error) { if (!state.scenario || state.scenario.id!==scenarioId || selectedClubId()!==clubId || state.tradeSerial!==serial) return; showStatus($('#trade-pending-status'),app.failureMessage(error),true); button.disabled=false; }
  }
  async function settleObligation(item, button) {
    const operation = tradeOperationContext(null); if (!operation) return;
    if (!(await app.confirm(`确认手动结算 ${money(item.amount)}？`)) || !operation.isContextCurrent()) return;
    button.disabled = true;
    try {
      const body = { actingClub: operation.actingClub, expectedVersion: item.version };
      const key = commandKey('obligation-settle', item.id, item.version, body);
      await api(`/scenarios/${encodeURIComponent(operation.scenarioId)}/obligations/${encodeURIComponent(item.id)}/settle`, { method: 'POST', body: JSON.stringify({ ...body, idempotencyKey: key.idempotencyKey }) });
      state.commandKeys.delete(key.signature);
      if (!operation.isContextCurrent()) return;
      showStatus($('#trade-pending-status'), '结算已由服务端确认。');
      await Promise.all([loadTradeContext(), loadObligations()]);
      if (operation.isContextCurrent()) renderHistoryFinance();
    } catch (error) { if (operation.isContextCurrent()) { showStatus($('#trade-pending-status'), app.failureMessage(error), true); button.disabled = false; } }
  }
  async function returnLoan(item, button) {
    const operation = tradeOperationContext(null); if (!operation) return;
    if (!(await app.confirm(`确认手动归还 ${playerName(item.playerId)}？此操作会更新当前模拟阵容。`)) || !operation.isContextCurrent()) return;
    const body = { actingClub: operation.actingClub }, key = commandKey('loan-return', item.id, item.status, body);
    button.disabled = true;
    try {
      await api(`/scenarios/${encodeURIComponent(operation.scenarioId)}/loans/${encodeURIComponent(item.id)}/return`, { method: 'POST', body: JSON.stringify({ ...body, idempotencyKey: key.idempotencyKey }) });
      state.commandKeys.delete(key.signature);
      if (!operation.isContextCurrent()) return;
      showStatus($('#trade-pending-status'), '球员已按模拟租借协议手动归还。');
      await Promise.all([loadObligations(), loadTradeContext(), loadMarket(1), loadTransfers()]);
    } catch (error) { if (operation.isContextCurrent()) { showStatus($('#trade-pending-status'), app.failureMessage(error), true); button.disabled = false; } }
  }
  function tradePayload(value) {
    if (value && typeof value === 'object') return value;
    try { const parsed = JSON.parse(value); return parsed && typeof parsed === 'object' ? parsed : {}; } catch (_) { return {}; }
  }
  function revisionDifference(previous, current) {
    if (!previous || previous.stage !== current.stage) return '';
    const before = tradePayload(previous.payloadJson), after = tradePayload(current.payloadJson), changes = [];
    const fields = current.stage === 'CLUB' ? [['fee','总价',money],['upfrontAmount','立即支付',money],['futureInstallments','后续分期总额',money],['cashPayerClub','补差支付方',clubName]] :
      [['annualSalary','年薪',money],['contractYears','年限',value => `${value} 年`],['squadRole','角色',value => ({CORE:'核心',STARTER:'首发',ROTATION:'轮换',BENCH:'替补'})[value] || value],['signingFee','签字费',money],['agentFee','经纪人费',money]];
    fields.forEach(([key,label,format]) => {
      if (before[key] !== undefined && after[key] !== undefined && String(before[key]) !== String(after[key])) changes.push(`${label} ${format(before[key])} → ${format(after[key])}`);
    });
    if (current.stage === 'CLUB' && Array.isArray(before.installments) && Array.isArray(after.installments) && JSON.stringify(before.installments) !== JSON.stringify(after.installments)) changes.push(`分期 ${before.installments.length} → ${after.installments.length} 期`);
    if (current.stage === 'CLUB') [['exchangeAssets','交换球员'],['clauses','附加条款']].forEach(([key,label]) => {
      if (Array.isArray(before[key]) && Array.isArray(after[key]) && JSON.stringify(before[key]) !== JSON.stringify(after[key])) changes.push(`${label}已调整`);
    });
    return changes.length ? changes.join('；') : '本轮主要条件与上一轮相同';
  }
  function renderTradeSignals(panel, offer) {
    const root = document.createElement('div'); root.className = 'trade-signals';
    [['出售意愿',offer.sellingWillingness],['加盟兴趣',offer.playerInterest]].forEach(([label, signal]) => {
      if (!signal || !signal.labelZh) return;
      const item = document.createElement('details'), title = document.createElement('summary'), note = document.createElement('p');
      title.textContent = `${label} · ${signal.labelZh}`;
      note.textContent = [signal.explanation, signal.source ? `来源 ${signal.source}` : ''].filter(Boolean).join(' · ');
      item.append(title,note); root.append(item);
    });
    if (root.children.length) panel.append(root);
  }
  function renderMarketEvents(panel, offer) {
    const events = Array.isArray(offer.marketEvents) ? offer.marketEvents : [], eligible = ['DRAFT','SUBMITTED','COUNTERED'].includes(offer.status) && offer.fromClub !== 'SIMULATION:FREE_AGENT';
    if (!events.length && !eligible) return;
    const details = document.createElement('details'); details.className = 'trade-market-events';
    const title = document.createElement('summary'); title.textContent = events.length ? '模拟事件 · 已生成' : '模拟事件'; details.append(title);
    events.forEach(event => {
      const data = tradePayload(event.eventPayload), line = document.createElement('p');
      line.textContent = data.explanation || event.reason || '已记录转会市场事件'; details.append(line);
    });
    if (eligible && !events.length) {
      const note = document.createElement('p'); note.textContent = '每笔交易可生成一次。竞争与意愿变化作用于下一轮报价；经纪人建议费由你填入合同。';
      const button = document.createElement('button'); button.type = 'button'; button.className = 'quiet-button'; button.textContent = '生成模拟事件';
      button.addEventListener('click', () => generateMarketEvent(offer, button)); details.append(note,button);
    }
    panel.append(details);
  }
  async function generateMarketEvent(offer, button) {
    const scenarioId = state.scenario && state.scenario.id, actingClub = selectedClubId(), serial = state.serial;
    if (!scenarioId || !actingClub || offer.fromClub === 'SIMULATION:FREE_AGENT' || !['DRAFT','SUBMITTED','COUNTERED'].includes(offer.status) || (offer.marketEvents || []).length) return;
    const body = { actingClub, offerId: offer.id }, key = commandKey('market-event',offer.id,'once',body); button.disabled = true;
    const current = () => serial === state.serial && state.scenario && state.scenario.id === scenarioId && selectedClubId() === actingClub;
    try {
      const response = await api(`/scenarios/${encodeURIComponent(scenarioId)}/extras/events/market`, { method:'POST', body:JSON.stringify({...body,idempotencyKey:key.idempotencyKey}) });
      state.commandKeys.delete(key.signature);
      if (!current()) return;
      if (state.selectedOffer && state.selectedOffer.id === offer.id) await refreshSelectedOffer(offer.id);
      if (current() && state.selectedOffer && state.selectedOffer.id === offer.id) showStatus($('#trade-workbench-status'), response.data && response.data.simulation && response.data.simulation.explanation || '模拟事件已记录。');
    } catch (error) { if (current()) { showStatus($('#trade-workbench-status'),app.failureMessage(error),true); button.disabled=false; } }
  }
  function renderSigningCard(root, offer) {
    if (offer.status !== 'COMPLETED' || state.dismissedSigningCards.has(offer.id)) return;
    const card = document.createElement('section'); card.className = 'trade-signing-card'; card.setAttribute('aria-label','模拟签约完成');
    const title = document.createElement('strong'); title.textContent = `${playerName(offer.playerId)} · 签约完成`;
    const summary = document.createElement('p'); summary.textContent = `${clubName(offer.toClub)} · ${typeLabels[offer.type] || offer.type} · ${money(offer.fee)}`;
    const roster = document.createElement('a'); roster.className = 'small-action'; roster.href = '#personal'; roster.textContent = '查看当前阵容';
    roster.addEventListener('click',event => {
      event.preventDefault(); app.navigate('personal','workspace');
      window.dispatchEvent(new CustomEvent('fc:open-lineup',{detail:{lineupId:state.context && state.context.lineupId}}));
    });
    const close = document.createElement('button'); close.type='button'; close.className='quiet-button'; close.textContent='关闭';
    close.addEventListener('click',() => { state.dismissedSigningCards.add(offer.id); card.remove(); });
    card.append(title,summary,roster,close); root.append(card);
  }
  function renderTradeWorkbench(offer) {
    state.offerSelectionSerial = (state.offerSelectionSerial || 0) + 1;
    state.selectedOffer = offer;
    if (state.desk) state.desk.showOffer(offer);
    const main = $('#trade-workbench-main'), aside = $('#trade-workbench-aside'), summary = $('#trade-workbench-summary');
    main.replaceChildren(); aside.replaceChildren(); summary.replaceChildren();
    if (!offer) { $('#trade-stage').textContent = '选择报价'; return; }
    persistTradeSelection();
    const terms = offer.terms || {}, stage = offer.status;
    $('#trade-stage').textContent = statusLabels[stage] || display(stage);
    [`${playerName(offer.playerId)} · ${typeLabels[offer.type] || offer.type}`, `${clubName(offer.fromClub)} → ${clubName(offer.toClub)}`, `总费用 ${money(offer.fee)}`, `俱乐部 ${display(terms.clubRound, '0')} / ${tradeLimit('maxClubRounds',offer)} 轮`, `球员 ${display(terms.contractRound, '0')} / ${tradeLimit('maxContractRounds',offer)} 轮`]
      .forEach(value => { const chip = document.createElement('span'); chip.textContent = value; summary.append(chip); });
    const panel = document.createElement('div'); const heading = document.createElement('strong'); heading.textContent = '模拟交易参考'; panel.append(heading);
    [terms.valuationAmount != null ? `参考估值 ${money(terms.valuationAmount)}${terms.valuationSource?' · '+terms.valuationSource:''}` : '',
      terms.aiTargetAmount != null ? `对方目标价格 ${money(terms.aiTargetAmount)}` : '',
      terms.aiResponse ? `最新回应：${({ACCEPTED:'条件已接受',COUNTERED:'希望改善条件',REJECTED:'本次条件被拒绝'})[terms.aiResponse] || terms.aiResponse}` : '']
      .filter(Boolean).forEach(value => { const line = document.createElement('p'); line.textContent = value; panel.append(line); });
    if (terms.preview) {
      [['立即支出', terms.preview.immediateCost], ['未来义务', terms.preview.newReservedObligations], ['年薪承诺', terms.preview.annualSalaryCommitment]]
        .filter(([,value]) => value !== undefined && value !== null).forEach(([label,value]) => { const line = document.createElement('p'); line.textContent = `${label} ${money(value)}`; panel.append(line); });
    }
    aside.append(panel);
    const budgetLine = document.createElement('p'); budgetLine.className = 'trade-current-budget'; panel.append(budgetLine); renderWorkbenchFinance();
    renderTradeSignals(panel,offer); renderMarketEvents(panel,offer);
    const revisions = [...(offer.revisions || [])].sort((a,b) => Number(a.createdAt)-Number(b.createdAt) || Number(a.roundNumber)-Number(b.roundNumber));
    const latestRevision = revisions[revisions.length-1];
    if (latestRevision) {
      const previous = revisions.slice(0,-1).filter(item => item.stage === latestRevision.stage).pop();
      const difference = revisionDifference(previous,latestRevision);
      if (difference) { const line = document.createElement('p'); line.textContent = `较上一轮：${difference}`; panel.append(line); }
    }
    if (offer.clubPersonality) {
      const personality=document.createElement('p'); personality.textContent=`对手风格：${({HARDLINE:'强硬谈判',FINANCE_DRIVEN:'财务优先',TALENT_DEVELOPER:'培养潜力',RELATIONSHIP_DRIVEN:'重视关系',BALANCED:'均衡'})[offer.clubPersonality] || offer.clubPersonality}`; panel.append(personality);
    }
    if ((terms.exchangeAssets || []).length || (terms.clauses || []).length) {
      const signed=document.createElement('details'), heading=document.createElement('summary'); heading.textContent='报价结构'; signed.append(heading);
      (terms.exchangeAssets || []).forEach(asset=>{const line=document.createElement('p'); line.textContent=`交换：${playerName(asset.playerId)} · 新年薪 ${money(asset.annualSalary)} · ${asset.contractYears} 年`; signed.append(line);});
      (terms.clauses || []).forEach(clause=>{const line=document.createElement('p'); line.textContent=[clauseLabels[clause.type],clause.amount?money(clause.amount):'',clause.percentage?`${clause.percentage}%`:'',clause.conditionType?`${conditionLabels[clause.conditionType]} ${clause.threshold} 次`:'',clause.buyoutType?({OPTIONAL:'可选',MANDATORY:'强制'})[clause.buyoutType]:''].filter(Boolean).join(' · '); signed.append(line);});
      panel.append(signed);
    }
    if ((offer.revisions || []).length) {
      const history=document.createElement('details'),heading=document.createElement('summary'); heading.textContent=`谈判记录 ${offer.revisions.length} 轮`; history.append(heading);
      const previous = new Map();
      revisions.forEach(revision=>{
        const line=document.createElement('p'), difference=revisionDifference(previous.get(revision.stage),revision);
        line.textContent=`${revision.stage==='CLUB'?'俱乐部':'个人合同'}第 ${revision.roundNumber} 轮 · ${statusLabels[revision.responseType] || revision.responseType} · ${timestamp(revision.createdAt)}${difference ? ` · ${difference}` : ''}`;
        history.append(line); previous.set(revision.stage,revision);
      }); panel.append(history);
    }
    if (['DRAFT','SUBMITTED','COUNTERED'].includes(stage)) {
      const form = document.createElement('form'); form.className = 'trade-negotiate-form';
      form.innerHTML = '<label class="filter-field"><span>本轮总价（GBP）</span><input name="fee" inputmode="decimal" required></label><label class="filter-field"><span>立即支付（GBP）</span><input name="upfrontAmount" inputmode="decimal" required></label><label class="filter-field trade-wide"><span>后续分期，每行一期</span><textarea name="installments" rows="2"></textarea></label><button class="primary-button trade-wide" type="submit">提交本轮报价</button>';
      form.elements.fee.value = offer.fee || '';
      form.elements.upfrontAmount.value = offer.upfrontAmount || terms.upfrontAmount || offer.fee || '';
      const schedule = Array.isArray(offer.installments) ? offer.installments : Array.isArray(terms.installments) ? terms.installments : [];
      form.elements.installments.value = schedule.map(item => item.amount).join('\n');
      const payment=document.createElement('details');payment.className='market-payment-options trade-wide';const paymentTitle=document.createElement('summary');paymentTitle.textContent='分期与首付款（可选）';payment.append(paymentTitle);
      ['upfrontAmount','installments'].forEach(name=>payment.append(form.elements[name].closest('.filter-field')));
      payment.open=schedule.length>0;form.insertBefore(payment,form.querySelector('button[type="submit"]'));
      window.fcMarketWorkspace.trackFullPayment(form);window.fcMarketWorkspace.revealInvalidFields(payment);

      const extras = document.createElement('div'); extras.className = 'trade-wide';
      form.insertBefore(extras, form.querySelector('button[type="submit"]')); form.tradeExtrasHost = extras;
      mountTradeExtras(extras, offer);
      form.addEventListener('submit', event => submitClubNegotiation(event, offer)); main.append(form);
      if (Number(terms.clubRound) >= tradeLimit('maxClubRounds',offer)) form.querySelector('button[type="submit"]').disabled = true;
    } else if (stage === 'ACCEPTED') {
      const form = document.createElement('form'); form.className = 'trade-contract-form';
      form.innerHTML = '<label class="filter-field"><span>年薪（GBP）</span><input name="annualSalary" inputmode="decimal" required></label><label class="filter-field"><span>合同年限</span><input name="contractYears" type="number" min="1" max="5" required></label><label class="filter-field"><span>队内角色</span><select name="squadRole"><option value="CORE">核心</option><option value="STARTER">首发</option><option value="ROTATION">轮换</option><option value="BENCH">替补</option></select></label><label class="filter-field"><span>签字费（GBP）</span><input name="signingFee" inputmode="decimal" value="0"></label><label class="filter-field"><span>经纪人费（GBP）</span><input name="agentFee" inputmode="decimal" value="0"></label><button class="primary-button trade-wide" type="submit">向球员提出合同</button>';
      form.elements.annualSalary.value = terms.annualSalary || '';
      form.elements.contractYears.value = terms.contractYears || '3';
      form.elements.squadRole.value = terms.squadRole || 'STARTER';
      form.elements.signingFee.value = terms.signingFee || '0';
      form.elements.agentFee.value = terms.agentFee || '0';
      form.addEventListener('submit', event => submitPlayerContract(event, offer)); main.append(form);
      if (Number(terms.contractRound) >= tradeLimit('maxContractRounds',offer)) form.querySelector('button[type="submit"]').disabled = true;
    } else if (stage === 'READY_TO_SETTLE') {
      const detail = document.createElement('p'); detail.textContent = '俱乐部与球员条件已谈妥。确认前请核对资金影响；只有服务端结算成功才会变更归属。';
      const button = document.createElement('button'); button.type = 'button'; button.className = 'primary-button'; button.textContent = '确认签约与结算';
      button.addEventListener('click', () => settleOffer(offer, button)); main.append(detail, button);
    } else if (stage === 'COMPLETED') {
      const status = document.createElement('p'); status.textContent = '交易已成交，模拟阵容与财务记录已更新。'; main.append(status); renderSigningCard(main,offer);
    } else {
      const status = document.createElement('p'); status.textContent = '此报价当前没有可继续的谈判操作。'; main.append(status);
    }
  }
  function parseInstallments(text, status) {
    const amounts = text.split(/\r?\n/).map(value => value.trim()).filter(Boolean);
    const limit = tradeLimit('maxInstallments',state.selectedOffer);
    if (amounts.length > limit || amounts.some(value => !formNumber(value))) { showStatus(status, `分期最多 ${limit} 期，每行填写一笔非负金额。`, true); return null; }
    return amounts.map(amount => ({ amount }));
  }
  async function submitClubNegotiation(event, offer) {
    event.preventDefault();
    const operation = tradeOperationContext(offer,true); if (!operation) return;
    const form = event.currentTarget, status = $('#trade-workbench-status'), fee = form.elements.fee.value.trim(), upfrontAmount = form.elements.upfrontAmount.value.trim();
    const installments = parseInstallments(form.elements.installments.value, status);
    if (!installments) return;
    if (!formNumber(fee) || !formNumber(upfrontAmount) || Math.abs(Number(fee) - Number(upfrontAmount) - installments.reduce((sum, item) => sum + Number(item.amount), 0)) > 0.001) {
      showStatus(status, '总价必须等于立即支付与各期分期之和。', true); return;
    }
    const extras = readTradeExtras(form.tradeExtrasHost, status); if (!extras) return;
    if (extras.useReleaseClause && Number(fee)<Number(form.tradeExtrasHost.releaseAmount)) {showStatus(status,'报价须达到已设定的模拟解约金。',true);return;}
    const body = { actingClub: operation.actingClub, expectedVersion: offer.version, fee, upfrontAmount, installments, ...extras };
    const key = commandKey('negotiate', offer.id, offer.version, body), button = form.querySelector('button[type="submit"]'); button.disabled = true;
    try {
      const response = await api(`/offers/${encodeURIComponent(offer.id)}/negotiate`, { method: 'POST', body: JSON.stringify({ ...body, idempotencyKey: key.idempotencyKey }) });
      state.commandKeys.delete(key.signature);
      if (!operation.isCurrent()) return;
      const latest = response.data && (response.data.offer || response.data) || offer;
      renderTradeWorkbench(latest); showStatus(status, `俱乐部回应：${statusLabels[latest.status] || display(latest.status)}。`);
      await loadOffers();
    } catch (error) { if (operation.isCurrent()) { showStatus(status, app.failureMessage(error), true); button.disabled = false; } }
  }
  async function submitPlayerContract(event, offer) {
    event.preventDefault(); const form = event.currentTarget, status = $('#trade-workbench-status');
    const operation = tradeOperationContext(offer,true); if (!operation) return;
    const data = new FormData(form), annualSalary = String(data.get('annualSalary')).trim(), contractYears = Number(data.get('contractYears')),
      signingFee = String(data.get('signingFee')).trim(), agentFee = String(data.get('agentFee')).trim();
    if (![annualSalary, signingFee, agentFee].every(formNumber) || !Number.isInteger(contractYears) || contractYears < 1 || contractYears > 5) {
      showStatus(status, '请检查年薪、合同年限与费用。', true); return;
    }
    const body = { actingClub: operation.actingClub, expectedVersion: offer.version, annualSalary, contractYears, squadRole: data.get('squadRole'), signingFee, agentFee };
    const key = commandKey('contract', offer.id, offer.version, body), button = form.querySelector('button[type="submit"]'); button.disabled = true;
    try {
      const response = await api(`/offers/${encodeURIComponent(offer.id)}/contract`, { method: 'POST', body: JSON.stringify({ ...body, idempotencyKey: key.idempotencyKey }) });
      state.commandKeys.delete(key.signature);
      if (!operation.isCurrent()) return;
      const latest = response.data && (response.data.offer || response.data) || offer;
      renderTradeWorkbench(latest); showStatus(status, `球员回应：${statusLabels[latest.status] || display(latest.status)}。`);
      await loadOffers();
    } catch (error) { if (operation.isCurrent()) { showStatus(status, app.failureMessage(error), true); button.disabled = false; } }
  }
  async function settleOffer(offer, button) {
    const operation = tradeOperationContext(offer,true); if (!operation) return;
    if (!(await app.confirm(`确认以 ${money(offer.fee)} 完成转会操作？`)) || !operation.isCurrent()) return;
    const status = $('#trade-workbench-status'), body = { actingClub: operation.actingClub, expectedVersion: offer.version };
    const key = commandKey('settle', offer.id, offer.version, body); button.disabled = true;
    try {
      const response = await api(`/offers/${encodeURIComponent(offer.id)}/settle`, { method: 'POST', body: JSON.stringify({ ...body, idempotencyKey: key.idempotencyKey }) });
      state.commandKeys.delete(key.signature);
      if (!operation.isCurrent()) return;
      const latest = response.data && (response.data.offer || response.data);
      if (latest && latest.id) renderTradeWorkbench(latest);
      showStatus(status, '已结算。');
      await Promise.all([loadOffers(), loadMarket(1), loadTransfers(), loadTradeContext(), loadObligations()]);
      if (operation.isContextCurrent() && state.selectedOffer && state.selectedOffer.id === offer.id) renderHistoryFinance();
    } catch (error) { if (operation.isCurrent()) { showStatus(status, app.failureMessage(error), true); button.disabled = false; } }
  }
  function renderSavePicker() {
    const picker = $('#trade-save-select'); picker.replaceChildren(new Option('请选择阵容方案', ''));
    state.saves.forEach(save => picker.add(new Option(`${save.name}${save.teamName ? ` · ${save.teamName}` : ''}${save.saveManaged === true ? '' : '（需启用）'}`, save.id)));
    picker.value = state.selectedSave && state.selectedSave.id || '';
    state.workspace?.setSaveName(state.selectedSave?.name);
  }
  function resetSaveContext() {
    state.workspace?.show('hub');
    state.serial++; state.tradeSerial++; state.lineupBindSerial = (state.lineupBindSerial || 0) + 1;
    state.scenario = null; state.scenarioLoading = false; state.clubs = []; state.candidates = []; state.offers = [];
    state.finance = state.context = state.roster = state.rules = state.selectedOffer = state.editingOffer = null;
    state.rosterTotal = undefined; state.membershipSerial++; els.membershipHistory.hidden = true; els.membershipHistory.replaceChildren(); $('#trade-obligations').replaceChildren(); $('#trade-pending-status').textContent = ''; els.clockPreview.replaceChildren(); els.clockStatus.textContent = ''; state.playerCandidates.clear(); state.playerNames.clear(); state.clubNames.clear(); state.commandKeys.clear();
    state.deskSearchScope = undefined; state.deskFreeFilter = null; invalidateDirectories();
    els.marketRows.replaceChildren(); els.offerRows.replaceChildren(); els.transfers.replaceChildren(); els.shortlistPlayer.replaceChildren();
    els.shortlistContent.replaceChildren(); els.offerPlayer.replaceChildren(new Option('选择可报价球员', '')); $('#trade-lineup').replaceChildren();
    els.offerPlayer.disabled = false; els.targetClub.disabled = false; els.offerForm.reset();
    els.clockTime.value = ''; els.marketKeyword.value = ''; els.marketClub.value = '';
    const detail = $('#trade-player-dialog'); if (detail && detail.open && typeof detail.close === 'function') detail.close();
    state.offerSaveSerial = (state.offerSaveSerial || 0) + 1; state.savingOffer = false; els.offerForm.inert = false; els.offerForm.removeAttribute('aria-busy');
    renderTradeWorkbench(null); renderClubs(); renderScenarioSummary(); renderTradeFinance(); renderTradeRoster(); syncTradeDesk();
  }
  async function loadLineupSaves(preferredId) {
    if (!state.user) return false;
    const navigation = beginTradeEntry(), oldId = state.selectedSave && state.selectedSave.id;
    const desired = preferredId !== undefined ? preferredId : oldId || state.savedSelection && state.savedSelection.lineupId || '';
    state.saveLoading = true; resetSaveContext(); syncTradeDesk();
    showStatus($('#trade-context-status'), '正在读取阵容方案…');
    try {
      const response = await api('/me/lineup-saves');
      if (!tradeEntryCurrent(navigation)) return false;
      state.saves = array(response.data).filter(save => save && typeof save.id === 'string');
      state.selectedSave = state.saves.find(save => save.id === desired) || null; renderSavePicker();
      const save = state.selectedSave;
      if (!save || save.saveManaged !== true) {
        state.saveLoading = false; resetSaveContext(); persistTradeSelection();
        showStatus($('#trade-context-status'), save ? '此阵容尚未启用交易方案，请到我的空间设定预算并启用。' : desired ? '该方案已不可访问，请重新选择。' : state.saves.length ? '选择一份阵容存档开始交易。' : '请到我的空间创建阵容方案并设定预算。', Boolean(desired && !save));
        return false;
      }
      if (!save.contextId || !save.actingClub) throw new Error('该方案缺少球队状态，请到我的空间检查。');
      const selected = await selectScenario(save.contextId, navigation);
      if (!tradeEntryCurrent(navigation)) return false;
      if (!selected) throw new Error('无法读取当前方案，请更新后重试。');
      state.saveLoading = false; syncTradeDesk(); renderClubs(); renderScenarioSummary(); refreshOfferButton(); persistTradeSelection();
      window.dispatchEvent(new CustomEvent('fc:agent-context', { detail: { lineupId: save.id } }));
      showStatus($('#trade-context-status'), ''); return true;
    } catch (error) {
      if (tradeEntryCurrent(navigation)) {
        state.saveLoading = false; state.selectedSave = null; resetSaveContext(); renderSavePicker();
        showStatus($('#trade-context-status'), app.failureMessage(error), true);
      }
      return false;
    }
  }
  function resetScenarioDirectories() {
    state.editingOffer = null;
    state.rules = null;
    renderTradeWorkbench(null);
    state.candidates = [];
    state.offers = [];
    els.marketRows.replaceChildren();
    els.offerRows.replaceChildren();
    els.transfers.replaceChildren();
    els.shortlistPlayer.replaceChildren();
    els.offerPlayer.replaceChildren(new Option('选择可报价球员', ''));
    els.offerPlayer.disabled = false;
    els.targetClub.disabled = false;
    refreshOfferButton();
  }
  async function selectScenario(id, navigation) {
    if (!id || !state.selectedSave || state.selectedSave.saveManaged !== true || state.selectedSave.contextId !== id) return false;
    navigation = navigation || beginTradeEntry();
    if (!tradeEntryCurrent(navigation)) return false;
    const serial = ++state.serial;
    state.scenarioLoading = !state.scenario || state.scenario.id !== id; syncTradeDesk();
    invalidateDirectories(); state.playerCandidates.clear();
    if (!state.scenario || state.scenario.id !== id) resetScenarioDirectories();
    showStatus($('#trade-context-status'), '正在读取方案…');
    try {
      const [scenarioResponse, clubResponse, clockResponse, rulesResponse] = await Promise.all([
        api(`/scenarios/${encodeURIComponent(id)}`),
        api(`/scenarios/${encodeURIComponent(id)}/clubs`),
        api(`/scenarios/${encodeURIComponent(id)}/clock`),
        api(`/scenarios/${encodeURIComponent(id)}/rules`)
      ]);
      if (serial !== state.serial || !tradeEntryCurrent(navigation)) return false;
      state.scenario = scenarioResponse.data || null; state.scenarioLoading = false;
      if (!state.scenario || state.scenario.id !== id) throw new Error('方案状态读取结果无效。');
      state.rules = rulesResponse.data && (rulesResponse.data.defaults || rulesResponse.data) || null;
      state.clubs = array(clubResponse.data);
      state.clubNames.clear(); state.clubs.forEach(club => { if (club.id && club.name) state.clubNames.set(club.id, club.name); });
      if (clockResponse.data && state.scenario) state.scenario.clockState = clockResponse.data;
      renderScenarioSummary(); renderClubs(); resetDraftExtras();
      // 方案骨架到手就收掉“加载中”，目录姓名与名单细节随后补，不占用户等待时间。
      showStatus($('#trade-context-status'), '');
      loadScenarioNames(id, serial).catch(() => {});
      if (!state.clubs.some(club => club.id === selectedClubId() && club.canManage === true)) throw new Error('你没有该方案球队的操作权限。');
      if (!(await loadTradeContext())) return false;
      if (serial !== state.serial || !tradeEntryCurrent(navigation)) return false;
      renderHistoryFinance();
      await Promise.all([loadMarketDefinitions(), loadMarket(), loadOffers(), loadTransfers()]);
      if (serial !== state.serial || !tradeEntryCurrent(navigation)) return false;
      persistTradeSelection();
      await restoreSelectedOffer();
      if (serial !== state.serial || !tradeEntryCurrent(navigation)) return false;
      if (els.shortlistClub.value) await loadShortlist();
      return serial === state.serial && tradeEntryCurrent(navigation);
    } catch (error) {
      if (serial !== state.serial || !tradeEntryCurrent(navigation)) return false;
      showStatus($('#trade-context-status'), app.failureMessage(error), true);
      return false;
    }
  }
  async function loadScenarioNames(scenarioId, serial = state.serial) {
    const competitionResponse = await api('/competitions?page=1&pageSize=100').catch(() => null);
    if (serial !== state.serial) return;
    state.leagueNames.clear();
    array(competitionResponse && competitionResponse.data).forEach(item => { if (item.id && item.name) state.leagueNames.set(item.id, item.name); });
    const leagues = new Map(); state.clubs.forEach(club => { if (club.leagueId) leagues.set(club.leagueId, state.leagueNames.get(club.leagueId) || '已发布联赛'); });
    els.marketLeague.replaceChildren(new Option('英超场景范围内全部联赛', ''));
    [...leagues].forEach(([id, name]) => els.marketLeague.add(new Option(name, id)));
    [els.marketClub, els.transferClub].forEach(select => { const first = select.options[0] ? select.options[0].cloneNode(true) : new Option('全部球队', ''); select.replaceChildren(first); state.clubs.forEach(club => select.add(new Option(club.name, club.id))); });
    // 目录姓名只用于把球员 ID 还原成名字，分两批并发取完即可，不再逐页串行。
    const collect = response => {
      const data = response && response.data || {};
      array(data).forEach(player => { if (player.id) state.playerCandidates.set(player.id, player); if (player.id && player.name) state.playerNames.set(player.id, player.name); });
      return Number(data.total ?? (response && response.meta && response.meta.total) ?? 0);
    };
    try {
      const first = await api(`/scenarios/${encodeURIComponent(scenarioId)}/market?${query({ page: 1, pageSize: 100 })}`).catch(() => null);
      if (serial !== state.serial || !first) return;
      const total = collect(first), pages = Math.min(20, Math.ceil(total / 100));
      if (pages <= 1) return;
      const rest = await Promise.all(Array.from({ length: pages - 1 }, (_, index) => api(`/scenarios/${encodeURIComponent(scenarioId)}/market?${query({ page: index + 2, pageSize: 100 })}`).catch(() => null)));
      if (serial !== state.serial) return;
      rest.forEach(collect);
    } catch (_) { /* Directory interaction remains available if name preloading is unavailable. */ }
  }
  function marketOptions(page = state.marketPage) {
    const sortValue = $('#trade-market-sort') ? $('#trade-market-sort').value : 'name:asc';
    const sortBy = sortValue.slice(0, sortValue.lastIndexOf(':')), sortDirection = sortValue.slice(sortValue.lastIndexOf(':') + 1);
    const positions = [...$('#market-position').selectedOptions].map(option => option.value).filter(Boolean);
    return query({ page, pageSize: state.marketPageSize, keyword: els.marketKeyword.value, leagueId: els.marketLeague.value, clubId: els.marketClub.value,
      originType: els.marketOrigin.value, overallMin: $('#market-overall-min').value, overallMax: $('#market-overall-max').value,
      potentialMin: $('#market-potential-min').value, potentialMax: $('#market-potential-max').value,
      ...simulationProfileOptions(),
      positions: positions.join(','), ranges: state.attributeRanges.length ? JSON.stringify(state.attributeRanges) : '', sortBy, sortDirection });
  }
  function validMarketRanges() {
    const pairs = [['综合能力', '#market-overall-min', '#market-overall-max'], ['成长空间', '#market-potential-min', '#market-potential-max']];
    for (const [name, minSelector, maxSelector] of pairs) {
      const min = $(minSelector).value, max = $(maxSelector).value;
      if (min && max && Number(min) > Number(max)) { showStatus(els.marketStatus, `${name}下限不能高于上限。`, true); return false; }
    }
    for (const filter of profileRangeFilters) {
      const min = $(`#${filter.id}-min`).value.trim(), max = $(`#${filter.id}-max`).value.trim();
      if ([min,max].some(value => value && (!formNumber(value) || filter.integer && (!Number.isInteger(Number(value)) || Number(value) > filter.ceiling)))) {
        showStatus(els.marketStatus,`${filter.label}范围无效${filter.integer ? '，请填写 0–120 的整数' : '，请填写非负金额'}。`,true); return false;
      }
      if (min && max && Number(min) > Number(max)) { showStatus(els.marketStatus,`${filter.label}下限不能高于上限。`,true); return false; }
    }
    return true;
  }
  function addAttributeRange() {
    const code = els.marketAttribute.value, min = $('#market-attribute-min').value, max = $('#market-attribute-max').value;
    if (!code || (!min && !max) || (min && max && Number(min) > Number(max))) { showStatus(els.marketStatus, '请选择能力，并输入有效的最小值或最大值。', true); return; }
    const definition = els.marketAttribute.selectedOptions[0];
    state.attributeRanges = state.attributeRanges.filter(item => item.code !== code);
    state.attributeRanges.push({ code, ...(min ? { min: Number(min) } : {}), ...(max ? { max: Number(max) } : {}) });
    renderRangeChips(); loadMarket(1);
    showStatus(els.marketStatus, `已添加 ${definition ? definition.textContent : code} 范围。`);
  }
  function renderRangeChips() {
    const root = $('#trade-range-chips'); if (!root) return;
    root.replaceChildren();
    state.attributeRanges.forEach(item => {
      const chip = document.createElement('span'); chip.className = 'trade-range-chip';
      const definition = [...els.marketAttribute.options].find(option => option.value === item.code);
      const label = document.createElement('span'); label.textContent = `${definition ? definition.textContent.split(' · ')[0] : item.code} ${item.min === undefined ? '任意' : item.min}–${item.max === undefined ? '任意' : item.max}`;
      const remove = document.createElement('button'); remove.type = 'button'; remove.textContent = '×'; remove.setAttribute('aria-label', `移除 ${label.textContent}`);
      remove.addEventListener('click', () => { state.attributeRanges = state.attributeRanges.filter(value => value.code !== item.code); renderRangeChips(); loadMarket(1); });
      chip.append(label, remove); root.append(chip);
    });
  }
  function clearMarketFilters() {
    [els.marketKeyword, $('#market-overall-min'), $('#market-overall-max'), $('#market-potential-min'), $('#market-potential-max'), $('#market-attribute-min'), $('#market-attribute-max')].forEach(input => { input.value = ''; });
    [els.marketLeague, els.marketClub, els.marketOrigin, els.marketAttribute].forEach(select => { select.value = ''; });
    [...$('#market-position').options].forEach(option => { option.selected = false; });
    profileRangeFilters.forEach(filter => ['min','max'].forEach(bound => { $(`#${filter.id}-${bound}`).value = ''; }));
    [...$('#trade-contract-status').options].forEach(option => { option.selected = false; });
    if (state.deskSearchScope) {
      const freeScope = state.deskSearchScope === 'SIMULATION:FREE_AGENT';
      els.marketClub.value = freeScope ? '' : state.deskSearchScope;
      if (freeScope) [...$('#trade-contract-status').options].forEach(option => { option.selected = option.value === 'FREE_AGENT'; });
    }
    $('#trade-market-sort').value = 'name:asc'; state.attributeRanges = []; renderRangeChips(); loadMarket(1);
  }
  async function loadMarketDefinitions() {
    const serial = state.serial;
    const release = app.getRelease() || {}; const snapshotId = state.scenario && state.scenario.gameSnapshotId || release.gameSnapshotId;
    els.marketAttribute.replaceChildren(new Option('不按能力筛选', ''));
    if (!snapshotId) return;
    try {
      const response = await api(`/game/attribute-definitions?${query({ snapshotId })}`);
      if (serial !== state.serial) return;
      array(response.data).filter(item => item.interpretationStatus === 'APPROVED').forEach(item => els.marketAttribute.add(new Option(`${display(item.label, item.rawCode)} · ${item.rawCode}`, item.rawCode)));
      const sort = $('#trade-market-sort');
      [...sort.options].filter(option => option.dataset.attribute).forEach(option => option.remove());
      array(response.data).filter(item => item.interpretationStatus === 'APPROVED').forEach(item => {
        const option = new Option(`${display(item.label, item.rawCode)} 高→低`, `${item.rawCode}:desc`); option.dataset.attribute = 'true'; sort.add(option);
      });
    } catch (error) { if (serial === state.serial) showStatus(els.marketStatus, `能力筛选定义不可用：${app.failureMessage(error)}`, true); }
  }
  async function loadMarket(page = state.marketPage) {
    if (marketDrawer && marketDrawer.dialog.open && !marketFiltersApplying) return;
    state.desk?.setDirectoryLoading?.(true);
    const serial = ++state.marketSerial, scenarioSerial = state.serial;
    if (!validMarketRanges()) return;
    if (!state.scenario) { state.marketTotal = 0; state.marketPage = 1; marketPager.update(); return; }
    const scenarioId = state.scenario.id, key = `${scenarioId}|${marketOptions(1)}`;
    page = typeof page === 'number' ? page : 1;
    if (key !== state.marketKey) page = 1;
    if (!Number.isSafeInteger(page) || page < 1 || page > 1000000) { showStatus(els.marketStatus, '市场页码无效。', true); return; }
    state.marketKey = key; marketPager.update(true);
    showStatus(els.marketStatus, '正在读取场景球员目录…');
    try {
      const response = await api(`/scenarios/${encodeURIComponent(scenarioId)}/market?${marketOptions(page)}`);
      if (serial !== state.marketSerial || scenarioSerial !== state.serial || !state.scenario || state.scenario.id !== scenarioId || key !== `${scenarioId}|${marketOptions(1)}`) return;
      const total = directoryTotal(response, array(response.data).length), pages = Math.max(1, Math.ceil(total / state.marketPageSize));
      if (page > pages) { await loadMarket(pages); return; }
      state.marketTotal = total; state.marketPage = page; els.marketRows.replaceChildren();
      const positions = response.meta && response.meta.availablePositions;
      if (Array.isArray(positions)) {
        const select = $('#market-position'), selected = new Set([...select.selectedOptions].map(option => option.value));
        select.replaceChildren(...positions.map(value => new Option(value, value, false, selected.has(value))));
      }
      state.candidates = array(response.data);
      state.candidates.forEach(player => { if (player.id) { state.playerCandidates.set(player.id, player); if (player.name) state.playerNames.set(player.id, player.name); } });
      els.initClub.replaceChildren(); state.clubs.filter(club => club.canManage === true).forEach(club => els.initClub.add(new Option(club.name, club.id)));
      const previousPlayer = els.offerPlayer.value, previousOption = [...els.offerPlayer.options].find(option => option.value === previousPlayer);
      els.offerPlayer.replaceChildren(new Option('选择可报价球员', ''));
      state.candidates.filter(canQuotePlayer)
        .forEach(player => els.offerPlayer.add(new Option(`${display(player.name, player.id)} · ${display(player.clubName || player.owningClub)}`, player.id)));
      if (previousPlayer && previousOption && ![...els.offerPlayer.options].some(option => option.value === previousPlayer)) els.offerPlayer.add(new Option(previousOption.textContent, previousPlayer));
      if (previousPlayer) els.offerPlayer.value = previousPlayer;
      els.marketCount.textContent = String(total);
      state.candidates.forEach(player => {
        const row = document.createElement('tr');
        const name = document.createElement('td'); const button = document.createElement('button'); button.type = 'button'; button.className = 'data-link workspace-entity'; button.title = display(player.name); const nameText = document.createElement('span'); nameText.className = 'workspace-entity-name'; nameText.textContent = display(player.name); button.append(media('player', originalPlayerId(player), display(player.name)), nameText); button.addEventListener('click', () => showPlayerDetail(player)); name.append(button);
        row.append(name, cell(player.originType === 'GAME' ? 'FC 快照' : player.originType === 'REAL' ? '英超目录' : display(player.originType)), cell(player.clubName || clubName(player.playingClub)), cell(state.leagueNames.get(player.leagueId) || (player.leagueId ? '英超' : '未提供')), cell(availabilityLabels[player.availability] || display(player.availability)));
        row.append(cell(player.position || '—'), cell(player.gameAttributes && player.gameAttributes.overallrating, 'fee-text'), cell(player.age === undefined ? '—' : player.age),
          cell(player.simulatedValuation === undefined || player.simulatedValuation === null ? '未提供' : money(player.simulatedValuation), 'fee-text'), cell(contractLabels[player.contractStatus] || display(player.contractStatus)));
        const actionCell = document.createElement('td'); const actions = document.createElement('div'); actions.className = 'market-actions'; const choose = document.createElement('button'); choose.type = 'button'; choose.className = 'small-action'; choose.textContent = explicitFreeAgent(player) ? '起草自由签约' : '起草报价'; choose.disabled = !canQuotePlayer(player); choose.title = choose.disabled ? '该球员的初始归属待核对或不可报价' : '';
        choose.dataset.playerId = player.id; choose.classList.add('desk-pick-player');
        choose.addEventListener('click', () => selectOfferPlayer(player)); actions.append(choose);
        const initialize = document.createElement('button'); initialize.type = 'button'; initialize.className = 'small-action'; initialize.textContent = '设定模拟归属';
        initialize.hidden = explicitFreeAgent(player);
        const targetClub = state.clubs.find(club => club.id === els.initClub.value && club.canManage === true);
        initialize.disabled = Boolean(player.owningClub) || !targetClub || !state.scenario || state.scenario.ownerId !== (state.user && (state.user.id || state.user.userId));
        initialize.title = initialize.disabled ? '仅场景所有者可为待定球员初始化归属，并且须管理目标球队' : '';
        initialize.addEventListener('click', () => initializePlayer(player)); actions.append(initialize);
        const history = document.createElement('button'); history.type = 'button'; history.className = 'small-action'; history.textContent = '归属轨迹'; history.addEventListener('click', () => loadMembershipHistory(player)); actions.append(history); actionCell.append(actions);
        row.append(actionCell); els.marketRows.append(row);
      });
      const previousShortlist = els.shortlistPlayer.value, previousShortlistOption = [...els.shortlistPlayer.options].find(option => option.value === previousShortlist);
      els.shortlistPlayer.replaceChildren(new Option('选择场景球员', ''));
      state.candidates.forEach(player => els.shortlistPlayer.add(new Option(`${display(player.name)} · ${player.clubName || clubName(player.playingClub)}`, player.id)));
      if (previousShortlist && previousShortlistOption && ![...els.shortlistPlayer.options].some(option => option.value === previousShortlist)) els.shortlistPlayer.add(new Option(previousShortlistOption.textContent, previousShortlist));
      if (previousShortlist) els.shortlistPlayer.value = previousShortlist;
      els.shortlistForm.querySelector('button[type="submit"]').disabled = !state.candidates.length || !state.clubs.some(club => club.canManage === true);
      if (!state.candidates.length) { const row = document.createElement('tr'); const td = document.createElement('td'); td.colSpan = 11; td.textContent = '当前场景没有符合条件的候选。'; row.append(td); els.marketRows.append(row); }
      showStatus(els.marketStatus, '');
      refreshOfferButton();
      state.desk?.setDirectoryLoading?.(false);
      if (state.desk) state.desk.refreshPicker();
    } catch (error) { if (serial !== state.marketSerial || scenarioSerial !== state.serial || !state.scenario || state.scenario.id !== scenarioId || key !== `${scenarioId}|${marketOptions(1)}`) return; showStatus(els.marketStatus, app.failureMessage(error), true); }
    finally { if (serial === state.marketSerial && scenarioSerial === state.serial) marketPager.update(); }
  }
  function cell(value, className) { const td = document.createElement('td'); if (className) td.className = className; td.textContent = display(value); return td; }
  function selectOfferPlayer(player, options = {}) {
    if (state.desk && !options.fromDesk) { state.desk.choose(player); return; }
    const id = player.id;
    if (!canQuotePlayer(player)) {
      showStatus(els.offerStatus, '该球员缺少可靠模拟归属，不能起草交易报价。', true); return;
    }
    state.editingOffer = null; els.offerPlayer.disabled = false; els.targetClub.disabled = false;
    els.offerForm.querySelector('button[type="submit"]').textContent = '保存草稿 →';
    state.playerCandidates.set(id, player); if (player.name) state.playerNames.set(id, player.name);
    if (![...els.offerPlayer.options].some(option => option.value === id)) els.offerPlayer.add(new Option(player.name || id, id));
    els.offerPlayer.value = id;
    const free=explicitFreeAgent(player);
    if(free) {els.offerForm.elements.type.value='PERMANENT';els.offerForm.elements.fee.value='0';els.offerForm.elements.upfrontAmount.value='0';els.offerForm.elements.installments.value='';els.loanEnd.hidden=true;els.offerForm.elements.loanEndAt.required=false;}
    els.offerForm.elements.type.disabled=free;els.offerForm.elements.fee.readOnly=free;els.offerForm.elements.upfrontAmount.readOnly=free;els.offerForm.elements.installments.readOnly=free;
    const actingClub = selectedClubId(), selling = actingClub === player.owningClub;
    const targets = state.clubs.filter(club => club.id !== player.owningClub && (selling || club.id === actingClub));
    els.targetClub.replaceChildren();
    targets.forEach(club => els.targetClub.add(new Option(club.name, club.id)));
    els.targetClub.disabled = !selling;
    els.targetClub.closest('.filter-field').querySelector('span').textContent = selling ? '买方球队' : '我方球队';
    if (!targets.length) showStatus(els.offerStatus, '没有可代表且不同于球员当前归属的目标球队。', true);
    else showStatus(els.offerStatus, free ? '已明确设定为自由球员：转会费为 0，仍须谈妥个人合同。' : `${selling ? '出售' : '买入'} · ${player.clubName || clubName(player.owningClub)}。`);
    refreshOfferButton();
    resetDraftExtras();
    if (!options.fromDesk) { showSimTab('offers'); $('#offer-form').scrollIntoView({ behavior: 'smooth', block: 'center' }); }
  }
  function localTimeToIso(value) {
    if (!value) return '';
    const date = new Date(value);
    return Number.isNaN(date.getTime()) ? '' : date.toISOString();
  }
  function readOfferDraft() {
    const form = new FormData(els.offerForm);
    const toClub = els.targetClub.value || '';
    const actingClub = selectedClubId();
    const playerSelectId = els.offerPlayer.value;
    const selected = state.playerCandidates.get(playerSelectId);
    const candidate = state.editingOffer ? { id: state.editingOffer.playerId, owningClub: state.editingOffer.fromClub } : explicitFreeAgent(selected) ? {...selected,owningClub:'SIMULATION:FREE_AGENT'} : selected;
    const fee = String(form.get('fee') || '').trim();
    const expiresAt = localTimeToIso(String(form.get('expiresAt') || ''));
    const type = els.offerForm.elements.type.value;
    const loanEndAt = localTimeToIso(String(form.get('loanEndAt') || ''));
    if (!candidate || !candidate.owningClub || !toClub || !actingClub || ![candidate.owningClub, toClub].includes(actingClub) || candidate.owningClub === toClub || !formNumber(fee) || !expiresAt) {
      showStatus(els.offerStatus, '请选择有可靠归属的球员和不同的目标球队，并填写金额与到期时间。', true); return;
    }
    if (type === 'LOAN' && !loanEndAt) { showStatus(els.offerStatus, '租借报价必须填写租借结束时间。', true); return; }
    const upfrontText = String(form.get('upfrontAmount') || '').trim();
    const installmentLines = String(form.get('installments') || '').split(/\r?\n/).map(line => line.trim()).filter(Boolean);
    const installments = [];
    for (const amount of installmentLines) {
      if (!formNumber(amount)) { showStatus(els.offerStatus, '分期每行填写一笔非负金额。', true); return; }
      installments.push({ amount });
    }
    const installmentLimit = tradeLimit('maxInstallments',state.editingOffer);
    if (installments.length > installmentLimit) { showStatus(els.offerStatus, `最多 ${installmentLimit} 期分期。`, true); return; }
    if (upfrontText && !formNumber(upfrontText)) { showStatus(els.offerStatus, '立即支付金额应为非负 GBP 数值。', true); return; }
    const upfrontAmount = upfrontText || (installments.length ? '' : fee);
    if (installments.length && !upfrontAmount) { showStatus(els.offerStatus, '设置分期时请填写立即支付金额。', true); return; }
    const sum = installments.reduce((total, item) => total + Number(item.amount), Number(upfrontAmount));
    if (Math.abs(sum - Number(fee)) > 0.001) { showStatus(els.offerStatus, '立即支付与后续分期之和必须等于模拟总费用。', true); return; }
    const extras = readTradeExtras(els.offerForm.tradeExtrasHost, els.offerStatus); if (!extras) return;
    if (extras.useReleaseClause && Number(fee)<Number(els.offerForm.tradeExtrasHost.releaseAmount)) {showStatus(els.offerStatus,'报价须达到已设定的模拟解约金。',true);return;}
    return { candidate, toClub, actingClub, type, fee, upfrontAmount, installments, extras, expiresAt, loanEndAt };
  }
  async function createOffer(event) {
    event.preventDefault();
    if (!state.scenario || state.savingOffer) return;
    const operation = tradeOperationContext(null); if (!operation) return;
    const draft = state.draftGeneration || 0, editingAtStart = state.editingOffer && state.editingOffer.id || null;
    const values = readOfferDraft();
    if (!values) return;
    const { candidate, toClub, actingClub, type, fee, upfrontAmount, installments, extras, expiresAt, loanEndAt } = values;
    const navigation=state.workspace?.version();
    const saveSerial = state.offerSaveSerial = (state.offerSaveSerial || 0) + 1;
    const current = () => saveSerial === state.offerSaveSerial && operation.isContextCurrent() && draft === (state.draftGeneration || 0)
      && editingAtStart === (state.editingOffer && state.editingOffer.id || null);
    state.savingOffer = true; els.offerForm.inert = true; els.offerForm.setAttribute('aria-busy', 'true'); refreshOfferButton();
    showStatus(els.offerStatus, '正在保存模拟报价草稿…');
    try {
      const editing = state.editingOffer;
      const response = await api(editing ? `/offers/${encodeURIComponent(editing.id)}` : `/scenarios/${encodeURIComponent(operation.scenarioId)}/offers`, {
        method: editing ? 'PUT' : 'POST',
        body: JSON.stringify({ playerId: candidate.id, fromClub: candidate.owningClub, toClub, actingClub, type, fee, upfrontAmount, installments, ...extras, currency: 'GBP', expiresAt, ...(editing ? { expectedVersion: editing.version, idempotencyKey: randomKey() } : {}), ...(type === 'LOAN' ? { loanEndAt } : {}) })
      });
      if (!current()) return;
      const offer = response.data || {};
      showStatus(els.offerStatus, `${editing ? '草稿已更新' : '草稿已保存'}：${playerName(offer.playerId)}。在我的谈判中继续。`);
      state.editingOffer = null; els.offerPlayer.disabled = false; els.targetClub.disabled = false;
      state.savingOffer = false;
      els.offerForm.querySelector('button[type="submit"]').textContent = '保存草稿 →';
      els.actingClub.value = actingClub; els.offerBox.value = candidate.owningClub === actingClub ? 'all' : 'outbox'; els.offerStatusFilter.value = '';
      renderTradeWorkbench(offer);
      if (state.desk) state.desk.onSaved(offer,!state.workspace||state.workspace.isCurrent(navigation));
      else if(!state.workspace||state.workspace.isCurrent(navigation))showSimTab('offers');
      await loadOffers();
    } catch (error) { if (current()) showStatus(els.offerStatus, app.failureMessage(error), true); }
    finally { if (saveSerial === state.offerSaveSerial) { state.savingOffer = false; els.offerForm.inert = false; els.offerForm.removeAttribute('aria-busy'); refreshOfferButton(); } }
  }

  function offersContext() { return query({ actingClub: selectedClubId(), box: els.offerBox.value, status: els.offerStatusFilter.value }); }
  function offerRowActions(offer) {
    return (Array.isArray(offer.allowedActions) ? offer.allowedActions : []).filter(action =>
      ['edit','delete','withdraw','reject','cancel'].includes(action) && (!['reject','cancel'].includes(action) || [offer.fromClub,offer.toClub].includes(selectedClubId())));
  }
  async function loadOffers(page = state.offersPage) {
    const serial = ++state.offersSerial, scenarioSerial = state.serial;
    if (!state.scenario || !selectedClubId()) { state.offersTotal = 0; state.offersPage = 1; offersPager.update(); els.offerRows.replaceChildren(); showStatus(els.offersStatus, '请先选择阵容方案。'); return; }
    const scenarioId = state.scenario.id, key = `${scenarioId}|${offersContext()}`;
    page = typeof page === 'number' ? page : 1;
    if (key !== state.offersKey) page = 1;
    if (!Number.isSafeInteger(page) || page < 1 || page > 1000000) { showStatus(els.offersStatus, '报价页码无效。', true); return; }
    state.offersKey = key; offersPager.update(true);
    showStatus(els.offersStatus, '正在读取报价…');
    try {
      const response = await api(`/scenarios/${encodeURIComponent(scenarioId)}/offers?${offersContext()}&${query({ page, pageSize: state.offersPageSize })}`);
      if (serial !== state.offersSerial || scenarioSerial !== state.serial || !state.scenario || state.scenario.id !== scenarioId || key !== `${scenarioId}|${offersContext()}`) return;
      const total = directoryTotal(response, array(response.data).length), pages = Math.max(1, Math.ceil(total / state.offersPageSize));
      if (page > pages) { await loadOffers(pages); return; }
      state.offersTotal = total; state.offersPage = page;
      state.offers = array(response.data); els.offerRows.replaceChildren();
      state.offers.forEach(offer => {
        const row = document.createElement('tr');
        row.append(cell(playerName(offer.playerId))); row.append(cell(`${clubName(offer.fromClub)} → ${clubName(offer.toClub)}`));
        row.append(cell(`${typeLabels[offer.type] || display(offer.type)} · ${display(offer.currency, 'GBP')} ${display(offer.fee)}`, 'fee-text'));
        const statusCell = document.createElement('td'); const tag = document.createElement('span'); tag.className = `state-tag ${offer.status}`; tag.textContent = statusLabels[offer.status] || display(offer.status); statusCell.append(tag); row.append(statusCell);
        const actionCell = document.createElement('td'); const actions = document.createElement('div'); actions.className = 'offer-actions';
        const open = document.createElement('button'); open.type = 'button'; open.className = 'small-action'; open.textContent = ['COMPLETED','CANCELLED','REJECTED','EXPIRED'].includes(offer.status)?'查看交易':'继续谈判';
        open.addEventListener('click', () => { renderTradeWorkbench(offer);showSimTab('detail'); }); actions.append(open);
        const more=document.createElement('details');more.className='market-more';const moreLabel=document.createElement('summary');moreLabel.textContent='更多';const secondary=document.createElement('div');secondary.className='market-more-actions';more.append(moreLabel,secondary);
        offerRowActions(offer).forEach(action => {
          const button = document.createElement('button'); button.type = 'button'; button.className = `small-action${['reject', 'cancel', 'delete'].includes(action) ? ' danger' : ''}`; button.textContent = ({ submit: '提交', accept: '接受', reject: '拒绝', withdraw: '撤回', cancel: '取消成交', complete: '确认成交', delete: '删除草稿', edit: '编辑草稿' })[action] || action;
          button.addEventListener('click', () => actOnOffer(offer, action)); secondary.append(button);
        });
        if(secondary.children.length)actions.append(more);
        if (!actions.children.length) actions.textContent = '无可用操作';
        actionCell.append(actions); row.append(actionCell); els.offerRows.append(row);
      });
      if (!state.offers.length) { const row = document.createElement('tr'); const td = document.createElement('td'); td.colSpan = 5; td.textContent = '此方向与状态下没有报价。'; row.append(td); els.offerRows.append(row); }
      showStatus(els.offersStatus, '');
      if (state.selectedOffer) {
        const latest = state.offers.find(offer => offer.id === state.selectedOffer.id);
        if (latest) renderTradeWorkbench(latest);
      }
    } catch (error) { if (serial !== state.offersSerial || scenarioSerial !== state.serial || !state.scenario || state.scenario.id !== scenarioId || key !== `${scenarioId}|${offersContext()}`) return; showStatus(els.offersStatus, app.failureMessage(error), true); }
    finally { if (serial === state.offersSerial && scenarioSerial === state.serial) offersPager.update(); }
  }
  async function actOnOffer(offer, action) {
    const operation = tradeOperationContext(offer); if (!operation) return;
    if (action === 'edit') { editOffer(offer); return; }
    const actionLabels = { submit: '提交', accept: '接受', reject: '拒绝', withdraw: '撤回', cancel: '取消', complete: '确认成交', delete: '删除草稿' };
    if (!Object.hasOwn(actionLabels,action)) return;
    let reason;
    if (['reject', 'cancel'].includes(action)) {
      reason = await app.prompt(`${actionLabels[action]}原因`);
      if (!operation.isCurrent() || reason === null) return;
      reason = reason.trim(); if (!reason) { showStatus(els.offersStatus, '请填写操作原因。', true); return; }
    }
    if (action === 'complete' && (!(await app.confirm('确认成交？只有此操作会在模拟场景中变更球员归属。')) || !operation.isCurrent())) return;
    if (!operation.isCurrent()) return;
    const body = { actingClub: operation.actingClub, expectedVersion: offer.version, ...(reason ? { reason } : {}) };
    const key = commandKey(action,offer.id,offer.version,body), payload = { ...body, idempotencyKey:key.idempotencyKey };
    showStatus(els.offersStatus, `正在${actionLabels[action] || action}…`);
    try {
      if (action === 'delete') await api(`/offers/${encodeURIComponent(offer.id)}`, { method: 'DELETE', body: JSON.stringify(payload) });
      else await api(`/offers/${encodeURIComponent(offer.id)}/${action}`, { method: 'POST', body: JSON.stringify(payload) });
      state.commandKeys.delete(key.signature);
      if (!operation.isCurrent()) return;
      showStatus(els.offersStatus, `操作完成：${actionLabels[action] || action}。`);
      if (action === 'complete') {
        await Promise.all([loadOffers(),loadMarket(1),loadTransfers(),loadTradeContext(),loadObligations()]);
        if (operation.isContextCurrent() && operation.selectedOfferId === (state.selectedOffer && state.selectedOffer.id || null)) renderHistoryFinance();
      } else await loadOffers();
    } catch (error) { if (operation.isCurrent()) showStatus(els.offersStatus, app.failureMessage(error), true); }
  }
  function transferFilters() { return query({ clubId:els.transferClub.value, type:els.transferType.value, player:els.transferPlayer.value.trim().toLocaleLowerCase() }); }
  async function loadTransfers() {
    const serial = state.transfersSerial = (state.transfersSerial || 0) + 1;
    state.membershipSerial += 1;
    els.membershipHistory.hidden = true;
    els.membershipHistory.replaceChildren();
    if (!state.scenario) return;
    const scenarioSerial = state.serial, scenarioId = state.scenario.id, actingClub = selectedClubId(), filters = transferFilters();
    const clubId = els.transferClub.value, type = els.transferType.value, nameFilter = els.transferPlayer.value.trim().toLocaleLowerCase();
    const current = () => serial === state.transfersSerial && scenarioSerial === state.serial && state.scenario && state.scenario.id === scenarioId && selectedClubId() === actingClub && filters === transferFilters();
    showStatus(els.transferStatus, '正在读取模拟成交历史…');
    try {
      const response = await api(`/scenarios/${encodeURIComponent(scenarioId)}/transfers?${query({ clubId,type })}`);
      if (!current()) return;
      const data = response.data || {}; const transfers = Array.isArray(data.transfers) ? data.transfers : [];
      els.transfers.replaceChildren();
      const matches = transfers.filter(item => !nameFilter || playerName(item.playerId).toLocaleLowerCase().includes(nameFilter));
      matches.forEach(item => {
        const row = document.createElement('tr'); row.append(cell(timestamp(item.completedAt))); const playerCell = document.createElement('td'); const playerButton = document.createElement('button'); playerButton.type = 'button'; playerButton.className = 'data-link'; playerButton.textContent = playerName(item.playerId); playerButton.addEventListener('click', () => loadMembershipHistory({ id: item.playerId, name: playerName(item.playerId) })); playerCell.append(playerButton); row.append(playerCell, cell(`${clubName(item.fromClub)} → ${clubName(item.toClub)}`), cell(typeLabels[item.type] || display(item.type)), cell(`${display(item.currency, 'GBP')} ${display(item.fee)}`, 'fee-text')); els.transfers.append(row);
      });
      if (!matches.length) { const row = document.createElement('tr'); const td = document.createElement('td'); td.colSpan = 5; td.textContent = transfers.length ? '没有符合条件的记录' : '暂无成交记录'; row.append(td); els.transfers.append(row); }
      showStatus(els.transferStatus, '');
    } catch (error) { if (current()) showStatus(els.transferStatus, app.failureMessage(error), true); }
  }
  async function advanceClock() { showStatus(els.clockStatus, '时间自动读取电脑系统时间，无需手动推进。'); }

  async function initializePlayer(player) {
    const clubId = els.initClub.value; const reason = els.initReason.value.trim();
    if (!clubId || !reason) { showStatus(els.marketStatus, '为未定归属球员指定已管理的初始代表队并填写模拟设定依据。', true); return; }
    if (!(await app.confirm('此操作只为当前模拟场景设定初始归属，不修改现实或 FC 原始数据。继续吗？'))) return;
    try {
      await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/players/${encodeURIComponent(player.id)}/initialize`, { method: 'POST', body: JSON.stringify({ clubId, expectedVersion: player.version, confirmSimulationOnly: true, reason }) });
      showStatus(els.marketStatus, `${display(player.name)} 的场景归属已初始化。`); await loadMarket();
    } catch (error) { showStatus(els.marketStatus, app.failureMessage(error), true); }
  }
  function timestamp(value) {
    if (value === null || value === undefined || value === '') return '未提供';
    const numeric = typeof value === 'number' || /^\d+$/.test(String(value)) ? Number(value) : Date.parse(value);
    return Number.isFinite(numeric) ? new Date(numeric).toLocaleString() : String(value);
  }
  async function loadMembershipHistory(player) {
    if (!state.scenario) return;
    const serial = ++state.membershipSerial, scenarioId = state.scenario.id;
    const dialog=state.workspace.membership, token=dialog.open(`${display(player.name)} · 归属历史`);
    try {
      const response=await api(`/scenarios/${encodeURIComponent(scenarioId)}/players/${encodeURIComponent(player.id)}/memberships`);
      if(serial!==state.membershipSerial || !state.scenario || state.scenario.id!==scenarioId)return;
      const history=Array.isArray(response.data?.history)?response.data.history:[];
      const reasons={INITIAL:'初始归属',INITIAL_SETTING:'初始归属',PERMANENT:'转会',LOAN:'租借',LOAN_RETURN:'租借结束',MANUAL_INITIALIZATION:'初始归属'};
      dialog.render(token,history.map(item=>[`${timestamp(item.validFrom)} — ${item.validTo?timestamp(item.validTo):'至今'}`,clubName(item.owningClub),clubName(item.playingClub),reasons[item.reason]||'归属变更']));
    } catch(error){if(serial===state.membershipSerial && state.scenario?.id===scenarioId)dialog.fail(token,app.failureMessage(error));}
  }
  async function loadShortlist() {
    if (!state.scenario || !selectedClubId()) { els.shortlistContent.textContent = '选择阵容方案后读取候选名单。'; return; }
    const serial = state.serial, saveId = state.selectedSave && state.selectedSave.id, scenarioId = state.scenario.id, actingClub = selectedClubId();
    const current = () => serial === state.serial && state.selectedSave && state.selectedSave.id === saveId && selectedClubId() === actingClub;
    els.shortlistContent.textContent = '正在读取…';
    try {
      const response = await api(`/scenarios/${encodeURIComponent(scenarioId)}/shortlist?${query({ actingClub })}`);
      if (!current()) return;
      const entries = array(response.data); els.shortlistContent.replaceChildren();
      entries.forEach(entry => {
        const row = document.createElement('div'); row.className = 'personal-entry';
        const info = document.createElement('div'); const strong = document.createElement('strong');
        const player = state.candidates.find(item => item.id === entry.playerId); strong.textContent = display(player && player.name, playerName(entry.playerId));
        strong.title = strong.textContent; const small = document.createElement('small'); small.textContent = display(entry.note, ''); small.hidden = !entry.note; info.append(strong, small); row.append(info);
        const remove = document.createElement('button'); remove.type = 'button'; remove.className = 'delete-personal'; remove.textContent = '移除'; remove.addEventListener('click', async () => {
          if (!current()) return;
          try { await api(`/scenarios/${encodeURIComponent(scenarioId)}/shortlist/${encodeURIComponent(entry.id)}`, { method: 'DELETE', body: JSON.stringify({ actingClub }) }); if (current()) await loadShortlist(); }
          catch (error) { if (current()) showStatus(els.shortlistStatus, app.failureMessage(error), true); }
        }); row.append(remove); els.shortlistContent.append(row);
      });
      if (!entries.length) els.shortlistContent.textContent = '此代表球队的场景名单为空。';
      showStatus(els.shortlistStatus, `${entries.length} 名候选`);
    } catch (error) { if (current()) els.shortlistContent.textContent = app.failureMessage(error); }
  }
  async function addShortlist(event) {
    event.preventDefault(); if (!state.scenario) return;
    const operation = tradeOperationContext(null); if (!operation) return;
    const data = new FormData(els.shortlistForm);
    try {
      await api(`/scenarios/${encodeURIComponent(operation.scenarioId)}/shortlist?${query({ actingClub: operation.actingClub })}`, { method: 'POST', body: JSON.stringify({ actingClub: operation.actingClub, playerId: data.get('playerId'), note: data.get('note') || '' }) });
      if (!operation.isContextCurrent()) return;
      showStatus(els.shortlistStatus, '已加入场景候选名单。'); await loadShortlist();
    } catch (error) { if (operation.isContextCurrent()) showStatus(els.shortlistStatus, app.failureMessage(error), true); }
  }
  async function onSession(detail) {
    const previousUserId = state.user && state.user.id;
    state.user = detail && detail.user;
    if (previousUserId !== (state.user && state.user.id)) {
      cancelTradeEntry();
      state.serial++; state.scenario = null; state.rules = null; state.selectedOffer = null; state.dismissedSigningCards.clear();
      state.saves = []; state.selectedSave = null; state.saveLoading = false; renderSavePicker();
      state.tradeContextKey = null; state.finance = state.context = state.roster = null;
      renderTradeFinance(); renderTradeRoster(); renderTradeWorkbench(null);
      state.savedSelection = readTradeSelection();
    }
    showLoginState();
  }
  tradeUI();
  setupTradeDesk();
  $('.trade-workbench').dataset.simSection='detail';
  state.workspace=window.fcMarketWorkspace.create({host:els.signedIn,content:$('.market-content'),tabs:$('.simulation-tabs'),context:$('.trade-context-panel'),budget:$('#trade-budget-readout'),open:openMarketView,leave:next=>state.desk?.leave(next)});
  syncTradeDesk();
  els.loginForm.addEventListener('submit', async event => {
    event.preventDefault(); const form = new FormData(els.loginForm);
    const submit = els.loginForm.querySelector('button[type="submit"]'); submit.disabled = true; els.loginForm.setAttribute('aria-busy', 'true');
    showStatus(els.loginStatus, '正在登录…');
    try {
      await api('/session', { method: 'POST', body: JSON.stringify({ username: String(form.get('username')).trim(), password: String(form.get('password')) }) });
      els.loginForm.reset(); await app.refreshSession();
      showStatus(els.loginStatus, '登录成功。');
    } catch (error) { showStatus(els.loginStatus, app.failureMessage(error, 'login'), true); }
    finally { submit.disabled = false; els.loginForm.setAttribute('aria-busy', 'false'); }
  });
  els.marketSearch.addEventListener('click', loadMarket);
  [els.marketLeague, els.marketClub, els.marketOrigin, $('#market-position'), $('#market-overall-min'), $('#market-overall-max'), $('#market-potential-min'), $('#market-potential-max')].forEach(el => el.addEventListener('change', () => loadMarket(1)));
  els.marketKeyword.addEventListener('keydown', event => { if (event.key === 'Enter') { event.preventDefault(); loadMarket(); } });
  function showSimTab(tabName) {
    if(state.workspace)return state.workspace.show(tabName);
    if (state.desk && tabName === 'market') tabName = 'desk';
    const content=$('.market-content');if(content)content.dataset.activeTab=tabName;
    document.querySelectorAll('[data-sim-tab]').forEach(item => { const active = item.dataset.simTab === tabName; item.classList.toggle('active', active); if (active) item.setAttribute('aria-current', 'page'); else item.removeAttribute('aria-current'); });
    document.querySelectorAll('[data-sim-section]').forEach(section => { section.hidden = section.dataset.simSection !== tabName; });
  }
  function openMarketView(view){
    if(view==='select')return state.desk.enter();
    showSimTab(view);
    if(view==='structure')renderSquadStructure();
    if(view==='offers')loadOffers();
    if(view==='pending')loadObligations();
    if(view==='history'){loadTransfers();renderHistoryFinance();}
  }
  function inputLocalTime(value) { const d = new Date(value); return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16); }
  function editOffer(offer) {
    state.draftGeneration = (state.draftGeneration || 0) + 1;
    state.offerSaveSerial = (state.offerSaveSerial || 0) + 1; state.savingOffer = false; els.offerForm.inert = false;
    state.editingOffer = offer;
    if (![...els.offerPlayer.options].some(item => item.value === offer.playerId)) els.offerPlayer.add(new Option(playerName(offer.playerId), offer.playerId));
    els.offerPlayer.value = offer.playerId; els.offerPlayer.disabled = true;
    els.targetClub.replaceChildren(new Option(clubName(offer.toClub), offer.toClub)); els.targetClub.disabled = true;
    els.offerForm.elements.type.value = offer.type; els.offerForm.elements.fee.value = offer.fee;
    const free = offer.fromClub === 'SIMULATION:FREE_AGENT';
    els.offerForm.elements.type.disabled=free;els.offerForm.elements.fee.readOnly=free;els.offerForm.elements.upfrontAmount.readOnly=free;els.offerForm.elements.installments.readOnly=free;
    els.offerForm.elements.upfrontAmount.value = display(offer.terms && offer.terms.upfrontAmount, display(offer.upfrontAmount, offer.fee));
    els.offerForm.elements.installments.value = (Array.isArray(offer.terms && offer.terms.installments) ? offer.terms.installments : Array.isArray(offer.installments) ? offer.installments : []).map(item => item.amount).join('\n');
    els.offerForm.elements.expiresAt.value = inputLocalTime(offer.expiresAt);
    els.offerForm.elements.loanEndAt.value = offer.loanEndAt ? inputLocalTime(offer.loanEndAt) : '';
    els.loanEnd.hidden = offer.type !== 'LOAN'; els.offerForm.elements.loanEndAt.required = offer.type === 'LOAN';
    els.offerForm.querySelector('button[type="submit"]').textContent = '保存草稿修改 →';
    resetDraftExtras(offer);
    showStatus(els.offerStatus, `编辑 ${playerName(offer.playerId)} 的草稿`);
    if (state.desk) { state.desk.edit(offer); showSimTab('desk'); }
    else showSimTab('offers');
    refreshOfferButton();
    if(!state.workspace)els.offerForm.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
  document.querySelectorAll('[data-sim-tab]').forEach(button => button.addEventListener('click', () => {
    showSimTab(button.dataset.simTab);
    if (button.dataset.simTab === 'structure') renderSquadStructure();
    if (button.dataset.simTab === 'offers') loadOffers();
    if (button.dataset.simTab === 'pending') loadObligations();
    if (button.dataset.simTab === 'history') { loadTransfers(); renderHistoryFinance(); }
  }));
  showSimTab('market');
  $('#load-offers').addEventListener('click', loadOffers);
  els.offerPlayer.addEventListener('change', () => { const player = state.playerCandidates.get(els.offerPlayer.value); if (player) selectOfferPlayer(player); });
  els.offerBox.addEventListener('change', loadOffers);
  els.offerStatusFilter.addEventListener('change', loadOffers);
  $('#load-transfers').addEventListener('click', loadTransfers);
  els.transferPlayer.addEventListener('input', loadTransfers);
  [els.transferClub, els.transferType].forEach(el => el.addEventListener('change', loadTransfers));
  els.advanceClock.addEventListener('click', advanceClock);
  els.shortlistForm.addEventListener('submit', addShortlist); $('#load-shortlist').addEventListener('click', loadShortlist); els.shortlistClub.addEventListener('change', loadShortlist);
  els.offerForm.addEventListener('submit', createOffer);
  els.offerForm.elements.type.addEventListener('change', () => { const isLoan = els.offerForm.elements.type.value === 'LOAN'; els.loanEnd.hidden = !isLoan; els.loanEnd.querySelector('input').required = isLoan; });
  window.addEventListener('fc:session', event => onSession(event.detail));
  window.addEventListener('fc:open-trade-lineup',event => openTradeLineup(event.detail));
  window.addEventListener('fc:agent-trade-updated',event => {
    if (state.selectedSave && event.detail && state.selectedSave.id === event.detail.lineupId) loadLineupSaves(state.selectedSave.id);
  });
  window.addEventListener('fc:navigate', event => {
    state.workspace?.show('hub');
    const detail=$('#trade-player-dialog');if(detail?.open)detail.close();
    if (event.detail?.view === 'simulation' && state.user) {
      if(state.context && state.selectedSave && !state.saveLoading)loadTradeContext();
      else if(!state.saveLoading)loadLineupSaves(state.selectedSave?.id);
    }
  });
  if (window.fcWorkspaceControls) {
    const basic = document.querySelector('.market-filters');
    if (basic) {
      const settings = document.createElement('div'); settings.className = 'market-settings-fields'; basic.before(settings); settings.append(basic);
      const advanced = document.querySelector('.trade-advanced'); if (advanced) {advanced.open = true; settings.append(advanced);}
      marketDrawer = window.fcWorkspaceControls.mountFilters(settings, {title:'市场候选筛选',readExtra:()=>state.attributeRanges,writeExtra:value=>{if(value){state.attributeRanges=value;renderRangeChips();}},apply:async()=>{marketFiltersApplying=true;try{await loadMarket(1);}finally{marketFiltersApplying=false;}}});
    }
  }
  onSession(app.getSession());
})();
