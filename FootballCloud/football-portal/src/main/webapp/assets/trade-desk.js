// 用途：管理交易工作台状态与相关视图。
(() => {
  'use strict';
  const FREE = 'SIMULATION:FREE_AGENT';
  const node = (tag, cls, text) => {
    const el = document.createElement(tag);
    if (cls) el.className = cls;
    if (text !== undefined) el.textContent = text;
    return el;
  };
  const button = (text, cls, action, label) => {
    const el = node('button', cls, text); el.type = 'button';
    if (label) el.setAttribute('aria-label', label);
    el.addEventListener('click', action); return el;
  };
  const keyOf = context => JSON.stringify([context.userId || '', context.scenarioId || '', context.actingClub || '', context.lineupId || '']);
  const money = value => value === null || value === undefined || value === '' || !Number.isFinite(Number(value))
    ? '—' : `£${Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 2 })}`;

  function create(adapter) {
    const { host, tabs, marketPanel, shortlistPanel, composePanel, form } = adapter;
    if (!host || !tabs || !marketPanel || !composePanel || !form) return null;
    let contextKey = '', generation = 0, pickerGeneration = 0, busy = false, formError = false;
    let primary = null, exchange = [], opponent = '', pickerRole = 'auto', pickerScope = '', directoryLoading = false;
    let lastType = form.elements.type.value, approvedTypeChange = false, editing = false;
    const desk = node('section', 'panel trade-desk'); desk.dataset.simSection = 'desk';
    const heading = node('div', 'trade-desk-heading');
    const headingText = node('div'); headingText.append(node('h2', '', '发起交易'));
    const headingArt = node('img', 'workspace-heading-art'); headingArt.src = 'assets/artwork/football-workspace-tactics.png'; headingArt.alt = ''; headingArt.width = headingArt.height = 72;
    headingText.append(headingArt); headingText.className = 'workspace-illustrated-heading';
    const headingActions = node('div', 'trade-desk-heading-actions');
    const browse = button('找球员', 'primary-button trade-desk-browse', () => openPicker('auto', ''));
    const newTrade = button('新交易', 'quiet-button', async () => {
      const key = contextKey, token = ++generation;
      if (primary && !await adapter.confirm('离开当前草稿，开始一笔新交易？')) return;
      if (!current(key, token)) return;
      primary = null; exchange = []; opponent = ''; editing = false; render(); await openPicker('auto','');
    });
    headingActions.append(newTrade, browse); heading.append(headingText, headingActions);
    const body = node('div', 'trade-desk-body');
    const selection = node('div', 'trade-desk-selection');
    const status = node('p', 'trade-desk-status'); status.setAttribute('role', 'status'); status.setAttribute('aria-live', 'polite');
    const shelves = node('div', 'trade-desk-shelves');
    const ownShelf = node('section', 'trade-desk-club trade-desk-own'); ownShelf.setAttribute('aria-label', '我方提供');
    const otherShelf = node('section', 'trade-desk-club trade-desk-other'); otherShelf.setAttribute('aria-label', '对方提供');
    const separator = node('div', 'trade-desk-direction', '⇄'); separator.setAttribute('aria-hidden', 'true'); separator.title = '左：我方提供 · 右：对方提供';
    const directionNote = node('p', 'trade-desk-direction-note', '左为「我方提供」，右为「对方提供」');
    shelves.append(ownShelf, separator, otherShelf);
    const cash = node('div', 'trade-desk-cash'); cash.setAttribute('aria-live', 'polite');
    selection.append(shelves, directionNote, cash, status); body.append(selection);
    const steps = node('ol', 'trade-desk-steps'); steps.setAttribute('aria-label', '发起交易步骤');
    [['选球员', '从目录挑选主球员与可交换球员'], ['定对象', '确认对手俱乐部或自由球员'], ['填条件', '设置类型、费用、到期与附加条款'], ['保存草稿', '保存后在我的谈判继续']].forEach(([title, text]) => {
      const item = node('li', 'trade-desk-step'); item.append(node('strong', '', title), node('span', '', text)); steps.append(item);
    });
    desk.append(heading, steps, body);
    tabs.after(desk);
    const marketTab = tabs.querySelector('[data-sim-tab="market"]');
    if (marketTab) { marketTab.dataset.simTab = 'desk'; marketTab.textContent = '发起交易'; }

    // Move the one existing directory into a modal: filters, pagination and actions keep their listeners.
    const picker = node('dialog', 'trade-desk-picker'); picker.id = 'trade-desk-picker';
    picker.setAttribute('aria-labelledby', 'trade-desk-picker-title');
    const pickerHead = node('div', 'trade-desk-picker-head');
    const pickerTitle = node('h2', '', '选择球员'); pickerTitle.id = 'trade-desk-picker-title';
    const pickerClose = button('关闭', 'quiet-button', () => {const inline=picker.classList.contains('is-inline');closePicker();if(inline)adapter.showTab(primary?'desk':'hub');}, '关闭球员选择');
    pickerHead.append(pickerTitle, pickerClose);
    const quick = node('div', 'trade-desk-quick-choice'), quickLabel = node('label', 'filter-field');
    const quickSelect = node('select', 'trade-desk-player-select'); quickSelect.setAttribute('aria-label', '直接选择交易球员');
    quickLabel.append(node('span', '', '选择球员 · 无需输入姓名'), quickSelect);
    const quickPage = node('span', 'trade-desk-choice-page'); quickPage.setAttribute('role', 'status');
    const pageButton = (text, step) => button(text, 'quiet-button', async () => {
      if (!ready() || busy || directoryLoading || !adapter.loadPage) return;
      const directory = adapter.getDirectory(), request = ++pickerGeneration, key = contextKey, token = generation;
      quickSelect.disabled = quickPrev.disabled = quickNext.disabled = true;
      await adapter.loadPage(directory.page + step);
      if (request === pickerGeneration && current(key, token)) refreshPicker();
    });
    const quickPrev = pageButton('上一页', -1), quickNext = pageButton('下一页', 1);
    quick.append(quickLabel, quickPrev, quickPage, quickNext);
    quickSelect.addEventListener('change', async () => {
      const player = adapter.getPlayer(quickSelect.value); quickSelect.value = '';
      if (!quickSelect.disabled && canPick(player)) await choose(player);
    });
    marketPanel.removeAttribute('data-sim-section'); marketPanel.hidden = false;
    picker.append(pickerHead, quick, marketPanel); host.append(picker);
    picker.addEventListener('cancel', closePicker);
    picker.addEventListener('click', event => { if (event.target === picker) closePicker(); });
    composePanel.removeAttribute('data-sim-section'); composePanel.hidden = true; body.append(composePanel);
    const title = composePanel.querySelector('h2'); if (title) title.textContent = '交易条件';
    composePanel.querySelectorAll('.section-kicker, .panel-heading .subtle').forEach(el => { el.hidden = true; });
    ['#offer-player', '#offer-target-club'].forEach(selector => {
      const input = form.querySelector(selector), label = input && input.closest('.filter-field');
      if (label) label.hidden = true;
    });
    const fieldHelp = {
      type: '永久转会：一次性买断；租借：临时使用、可含买断条款。',
      fee: '你愿意为这笔交易支付或收取的总价，单位 GBP。',
      expiresAt: '报价有效期，过期后对方不再接受此报价。'
    };
    Object.entries(fieldHelp).forEach(([name, text]) => {
      const field = form.querySelector(`[name="${name}"]`), label = field && field.closest('.filter-field');
      if (!label) return;
      const existing = label.querySelector('.trade-desk-field-help');
      if (existing) return;
      const help = node('small', 'trade-desk-field-help', text); label.append(help);
    });
    let shortlistDialog=null;
    if (shortlistPanel) {
      shortlistPanel.removeAttribute('data-sim-section'); shortlistPanel.hidden = false;
      shortlistDialog=node('dialog','trade-shortlist-dialog');shortlistDialog.setAttribute('aria-label','候选名单');
      const close=()=>{if(shortlistDialog.open)shortlistDialog.close();};
      const heading=node('div','training-info-heading');heading.append(node('h2','','候选名单'));
      const refresh=shortlistPanel.querySelector('#load-shortlist');if(refresh)heading.append(refresh);heading.append(button('关闭','quiet-button',close));
      shortlistDialog.append(heading,shortlistPanel);
      quick.append(button('候选名单','quiet-button market-shortlist-trigger',()=>shortlistDialog.showModal()));host.append(shortlistDialog);
      window.addEventListener?.('fc:navigate',event=>{if(event.detail?.view!=='simulation')close();});
    }
    const content=node('div','market-content');tabs.after(content);
    picker.dataset.simSection='select';picker.hidden=true;
    [...host.children].filter(item=>item.dataset.simSection).forEach(item=>content.append(item));
    const payment=node('details','market-payment-options');payment.append(node('summary','','分期付款（可选）'));
    ['upfrontAmount','installments'].forEach(name=>{const field=form.querySelector(`[name="${name}"]`);if(field?.closest('.filter-field'))payment.append(field.closest('.filter-field'));});
    if(payment.children.length>1){window.fcMarketWorkspace.revealInvalidFields(payment);form.insertBefore(payment,form.querySelector('button[type="submit"]'));}
    const knownContext = () => adapter.getContext() || {};
    const ready = () => { const c = knownContext(); return Boolean(c.userId && c.scenarioId && c.actingClub); };
    const current = (key, token) => key === keyOf(knownContext()) && key === contextKey && token === generation;
    const free = player => Boolean(adapter.isFree(player));
    const primaryClub = () => primary && (free(primary) ? FREE : primary.owningClub);
    const selling = () => Boolean(primary && primaryClub() === knownContext().actingClub);
    const exchangeClub = () => selling() ? opponent : knownContext().actingClub;
    const canExchange = () => Boolean(primary && !free(primary) && form.elements.type.value !== 'LOAN');
    const limit = () => {
      const supplied = Number((knownContext().rules || {}).maxExchangePlayers);
      return Number.isSafeInteger(supplied) && supplied >= 0 ? Math.min(2, supplied) : 0;
    };
    function inform(message, error = false) {
      status.textContent = message; status.classList.toggle('error', error);
      if (error && adapter.status) adapter.status(message, true);
    }
    function club(id) { return (knownContext().clubs || []).find(item => item.id === id) || { id, name: id === FREE ? '模拟自由球员' : adapter.clubName(id) }; }
    function media(kind, item, name) {
      const image = adapter.media && adapter.media(kind, item, name);
      if (image) return image;
      const fallback = node('span', 'entity-thumb fc-media-fallback', kind === 'team' ? '◈' : 'FC');
      fallback.setAttribute('aria-label', `${name}暂无图片`); return fallback;
    }
    function nameOf(player) { return player.name || adapter.playerName(player.id); }
    function assetCard(player, kind, readOnly) {
      const card = node('article', 'trade-desk-asset'); card.dataset.playerId = player.id;
      const portrait = node('div', 'trade-desk-portrait'); portrait.append(media('player', player, nameOf(player)));
      const body = node('div', 'trade-desk-asset-body');
      const name = node('strong', 'trade-desk-player-name', nameOf(player)); name.title = nameOf(player);
      const overall = player.gameAttributes && player.gameAttributes.overallrating;
      const facts = node('div', 'trade-desk-player-facts');
      const position = !player.position || player.position === 'UNKNOWN' ? '' : adapter.positionLabel ? adapter.positionLabel(player.position) : player.position;
      facts.append(node('span', 'trade-desk-position', position), node('span', 'trade-desk-ovr', overall === null || overall === undefined ? 'OVR —' : `OVR ${overall}`));
      body.append(name, facts, node('span', 'trade-desk-value', player.simulatedValuation === null || player.simulatedValuation === undefined ? '' : `模拟参考价 ${money(player.simulatedValuation)}`));
      const role = node('span', 'trade-desk-asset-role', kind === 'primary' ? (free(player) ? '自由签约' : '主球员') : '交换球员');
      body.append(role); card.append(portrait, body);
      if (!readOnly) {
        const actions = node('div', 'trade-desk-asset-actions');
        actions.append(button('资料', 'quiet-button', () => adapter.showDetail(player), `查看${nameOf(player)}资料`));
        if (kind === 'primary' && !editing) actions.append(button('更换', 'quiet-button', () => openPicker('primary', primaryClub()), '更换主球员'));
        if (kind !== 'primary' || !editing) actions.append(button('移除', 'quiet-button', () => removeAsset(player.id, kind), `移除${nameOf(player)}`));
        card.append(actions);
      }
      return card;
    }
    function shelfHeader(shelf, clubId, own, readOnly) {
      const head = node('div', 'trade-desk-club-head');
      const label = own ? '我方提供' : '对方提供';
      if (clubId) head.append(media('team', club(clubId), adapter.clubName(clubId)));
      const text = node('div', 'trade-desk-club-text'); text.append(node('span', 'trade-desk-side', label));
      if (own || readOnly) text.append(node('h3', '', clubId ? adapter.clubName(clubId) : '选择阵容存档'));
      else {
        const select = node('select', 'trade-desk-opponent'); select.setAttribute('aria-label', '交易对象俱乐部');
        const placeholder = node('option', '', '选择对象俱乐部'); placeholder.value = ''; select.append(placeholder);
        (knownContext().clubs || []).filter(item => item.id !== knownContext().actingClub).forEach(item => {
          const option = node('option', '', item.name || adapter.clubName(item.id)); option.value = item.id; select.append(option);
        });
        const freeOption = node('option', '', '模拟自由球员'); freeOption.value = FREE; select.append(freeOption);
        select.value = opponent; select.disabled = !ready() || busy || editing;
        select.addEventListener('change', () => changeOpponent(select.value)); text.append(select);
      }
      head.append(text); shelf.append(head);
    }
    function renderShelf(shelf, clubId, own) {
      shelf.replaceChildren(); shelfHeader(shelf, clubId, own, false);
      const assets = node('div', 'trade-desk-assets');
      const primaryOnSide = primary && primaryClub() === clubId;
      if (primaryOnSide) assets.append(assetCard(primary, 'primary', false));
      if (primary && exchangeClub() === clubId) exchange.forEach(player => assets.append(assetCard(player, 'exchange', false)));
      let role = primary ? (primaryOnSide ? 'primary' : 'exchange') : 'primary';
      const add = !primary || (!primaryOnSide && canExchange() && exchange.length < limit());
      if (!primary && own) {
        const guide = node('p', 'trade-desk-guide');
        guide.append(node('span', 'trade-desk-empty-step', '第 1 步'), node('span', '', '先从「找球员」或「+ 添加球员」挑选你想要的球员'));
        assets.append(guide);
      }
      if (add) {
        const plus = button(primary ? '添加交换球员' : '添加球员', 'trade-desk-plus', () => openPicker(role, clubId), `添加${own ? '我方' : '对方'}球员`);
        plus.disabled = !ready() || busy || !opponent || !clubId || (opponent === FREE && own);
        assets.append(plus);
      }
      if (!assets.children.length) {
        const hint = node('p', 'trade-desk-empty');
        if (!primary) hint.textContent = own ? '从「找球员」开始选择一名球员' : '对方尚未提供球员';
        else if (free(primary)) hint.textContent = '自由签约 · 转会费 £0，仍需谈妥个人合同';
        else if (form.elements.type.value === 'LOAN') hint.textContent = '租借不含交换球员';
        else hint.textContent = '仅现金交易，可点「添加交换球员」补充';
        assets.append(hint);
      }
      if(primary && !primaryOnSide && canExchange()){const options=node('details','market-exchange-options');options.open=exchange.length>0;options.append(node('summary','','交换球员（可选）'),assets);shelf.append(options);}else shelf.append(assets);
    }
    function renderCash() {
      cash.replaceChildren(); if (!primary) { cash.hidden = true; return; }
      const fee = form.elements.fee.value.trim(), payer = form.querySelector('[data-extra="payer"]');
      if (fee === '' || !Number.isFinite(Number(fee))) { cash.hidden = true; return; }
      cash.hidden = false;
      cash.append(node('span', '', free(primary) ? '自由签约 · 转会费 £0' : `${adapter.clubName(payer && payer.value || (selling() ? opponent : knownContext().actingClub))} 支付 ${money(fee)}`));
      if (!free(primary)) cash.append(node('span', 'trade-desk-cash-origin', '模拟现金 · GBP'));
    }
    function decorateCanonical() {
      const extras = form.querySelector('.trade-extras'); if (!extras) return;
      const detail = extras.querySelector('summary'); if (detail) detail.textContent = '合同与附加条款';
      const rows = extras.querySelector('[data-extra="assets"]');
      if (rows) [...rows.children].forEach(row => {
        const selection = row.querySelector('[data-extra="player"]');
        if (selection && selection.closest('.filter-field')) selection.closest('.filter-field').hidden = true;
        row.querySelectorAll('button').forEach(el => { if (el.textContent === '移除') el.hidden = true; });
        const player = exchange.find(item => item.id === (selection && selection.value));
        if (player) {
          let heading = row.querySelector('.trade-desk-contract-name');
          if (!heading) { heading = node('strong', 'trade-desk-contract-name'); row.prepend(heading); }
          heading.textContent = `${nameOf(player)} · 新合同`;
        }
      });
      extras.querySelectorAll('button').forEach(el => { if (el.textContent.startsWith('添加交换球员')) el.hidden = true; });
    }
    function render() {
      const c = knownContext(); browse.disabled = !ready() || busy; newTrade.hidden = !primary;
      desk.classList.toggle('has-player', Boolean(primary));
      desk.classList.toggle('trade-desk-busy', busy); desk.setAttribute('aria-busy', String(busy));
      renderShelf(ownShelf, c.actingClub, true); renderShelf(otherShelf, opponent, false);
      composePanel.hidden = !primary;
      renderCash(); decorateCanonical();
      const activeStep = !primary ? 0 : !opponent ? 1 : 2;
      [...steps.children].forEach((item, index) => item.classList.toggle('is-active', index === activeStep));
      const submit = form.querySelector('button[type="submit"]');
      if (submit && primary) submit.textContent = editing ? '保存草稿修改 →' : '保存草稿，继续谈判 →';
      if (!ready()) inform('先选择一份阵容存档。');
      else inform(primary && free(primary) ? '自由签约仍需谈妥个人合同。' : '');
    }
    function closePicker() {
      ++pickerGeneration;
      if (picker.open) picker.close();picker.hidden=true;
    }
    async function openPicker(role, scope) {
      if (!ready() || busy) return;
      if (role !== 'auto' && !opponent) { inform('请先选择对象俱乐部。', true); return; }
      const inline=role==='auto';if(inline)adapter.showTab('select');
      picker.classList.toggle('is-inline',inline);picker.hidden=false;
      pickerRole = role; pickerScope = scope || '';
      const request = ++pickerGeneration, key = contextKey, token = generation;
      pickerTitle.textContent = role === 'exchange' ? `添加交换球员 · ${adapter.clubName(scope)}` : scope ? `选择球员 · ${adapter.clubName(scope)}` : '找球员';
      picker.dataset.pickRole = role;
      if (!picker.open) {if(inline)picker.show();else picker.showModal();}
      refreshPicker();
      quickSelect.disabled = quickPrev.disabled = quickNext.disabled = true;
      try {
        await adapter.search(pickerScope);
        if (request !== pickerGeneration || !current(key, token)) return;
        refreshPicker();
        quickSelect.focus();
      } catch (error) { if (request === pickerGeneration && current(key, token)) inform(error.message || '球员列表读取失败。', true); }
    }
    function refreshPicker() {
      if (!picker.open) return;
      if (directoryLoading) { quickSelect.disabled = quickPrev.disabled = quickNext.disabled = true; return; }
      const scope = pickerRole === 'exchange' ? exchangeClub() : pickerScope;
      const clubSelect = marketPanel.querySelector('#market-club');
      if (clubSelect) { clubSelect.disabled = Boolean(scope); clubSelect.title = scope ? '当前货架限定本俱乐部；找球员可浏览全部' : ''; }
      marketPanel.dataset.deskScope = scope || '';
      const directory = adapter.getDirectory ? adapter.getDirectory() : { players: [], page: 1, pageSize: 25, total: 0 };
      quickSelect.replaceChildren();
      const placeholder = node('option', '', '展开选择球员'); placeholder.value = ''; quickSelect.append(placeholder);
      (directory.players || []).filter(canPick).forEach(player => {
        const option = node('option', '', `${nameOf(player)} · ${player.clubName || adapter.clubName(player.owningClub)} · ${player.position || ''}`);
        option.value = player.id; quickSelect.append(option);
      });
      quickSelect.value = ''; quickSelect.disabled = !ready() || busy || quickSelect.children.length <= 1;
      const pages = Math.max(1, Math.ceil(directory.total / directory.pageSize));
      quickPage.textContent = `${directory.page} / ${pages} 页 · 共 ${directory.total} 人`;
      quickPrev.disabled = !adapter.loadPage || busy || directory.page <= 1;
      quickNext.disabled = !adapter.loadPage || busy || directory.page >= pages;
      marketPanel.querySelectorAll('.desk-pick-player').forEach(action => {
        const player = adapter.getPlayer(action.dataset.playerId);
        const added = Boolean(player && (primary && primary.id === player.id || exchange.some(item => item.id === player.id)));
        const allowed = canPick(player);
        action.textContent = added ? '已添加' : '添加'; action.disabled = !allowed;
        action.title = allowed ? '' : added ? '球员已在当前交易中' : '当前货架不可添加此球员';
      });
    }
    function canPick(player) {
      const scope = pickerRole === 'exchange' ? exchangeClub() : pickerScope;
      if (directoryLoading || !player || !ready() || busy || !adapter.canQuote(player) || primary && primary.id === player.id || exchange.some(item => item.id === player.id)) return false;
      const owner = free(player) ? FREE : player.owningClub;
      if (scope && owner !== scope) return false;
      if (pickerRole === 'exchange') return canExchange() && owner === exchangeClub() && player.playingClub === owner && exchange.length < limit();
      return owner !== knownContext().actingClub || Boolean(opponent && opponent !== FREE);
    }
    async function changeOpponent(next) {
      if (next === opponent) return;
      const previous = opponent, key = contextKey, token = ++generation;
      if (primary && !await adapter.confirm('更换对象俱乐部将清空当前球员与交易条件，继续？')) {
        if (current(key, token)) render(); return;
      }
      if (!current(key, token)) return;
      opponent = next; primary = null; exchange = []; editing = false; closePicker(); busy = true; render();
      try { await adapter.syncExchange([]); }
      catch (error) { if (current(key, token)) inform(error.message || '清理交换球员失败。', true); }
      finally { if (current(key, token)) { busy = false; render(); } }
      if (!next && previous) inform('请选择新的对象俱乐部。');
    }
    async function syncAssets(key, token) {
      busy = true; render(); let failure = null;
      try { await adapter.syncExchange(exchange.slice()); if (current(key, token)) formError = false; }
      catch (error) { failure = error; if (current(key, token)) formError = true; }
      finally { if (current(key, token)) { busy = false; render(); } }
      if (failure && current(key, token)) inform(failure.message || '交换球员读取失败，请重试。', true);
      return !failure && current(key, token);
    }
    async function choose(player) {
      update(); if (!ready() || !player || !adapter.canQuote(player)) { inform('该球员暂不可交易。', true); return false; }
      if (busy) { inform('请等待当前球员读取完成。', true); return false; }
      const navigation=adapter.navigationToken?.();
      const c = knownContext(), key = contextKey, token = ++generation;
      const selectedFree = free(player), owner = selectedFree ? FREE : player.owningClub;
      const role = picker.open ? pickerRole : 'auto';
      if (role === 'exchange') {
        if (!canExchange() || owner !== exchangeClub() || player.playingClub !== owner || player.id === primary.id || exchange.some(item => item.id === player.id) || exchange.length >= limit()) {
          inform('请选择转入方的可交换球员，最多两名且不能重复。', true); return false;
        }
        const previous = exchange.slice(); exchange = [...exchange, player];
        if (!await syncAssets(key, token)) {
          if (current(key, token)) {
            exchange = previous;
            let recoveryFailure = null;
            try { await adapter.syncExchange(previous.slice()); if (current(key, token)) formError = false; }
            catch (error) { recoveryFailure = error; }
            if (current(key, token)) { render(); inform(recoveryFailure ? '交易条件未完整载入，请重新选择主球员。' : '交换球员未添加，请重试。', true); }
          }
          return false;
        }
        closePicker();if(navigation===undefined||navigation===adapter.navigationToken())adapter.showTab('desk');return true;
      }
      if (role === 'primary' && pickerScope && owner !== pickerScope) { inform('请选择当前俱乐部的球员。', true); return false; }
      const nextOpponent = owner === c.actingClub ? opponent : owner;
      if (!nextOpponent || nextOpponent === c.actingClub || owner === c.actingClub && nextOpponent === FREE) { inform('出售我方球员前，请先选择对象俱乐部。', true); return false; }
      if (primary && primary.id === player.id && opponent === nextOpponent) { closePicker(); adapter.showTab('desk'); return true; }
      if (primary && !await adapter.confirm('替换主球员将清空当前交换球员与交易条件，继续？')) return false;
      if (!current(key, token)) return false;
      if (!adapter.prepare(player)) return false;
      primary = player; exchange = []; opponent = nextOpponent; editing = false;
      adapter.configureTarget(owner === c.actingClub ? opponent : c.actingClub);
      adapter.setCashPayer(owner === c.actingClub ? opponent : c.actingClub);
      lastType = form.elements.type.value;
      if (!await syncAssets(key, token)) return false;
      closePicker(); render();if(navigation!==undefined&&navigation!==adapter.navigationToken())return true;adapter.showTab('desk');
      const fee = form.elements.fee; if (fee && !fee.readOnly) fee.focus();
      return true;
    }
    async function removeAsset(id, kind) {
      const key = contextKey, token = ++generation;
      if (kind === 'primary') {
        if (!await adapter.confirm('移除主球员将清空当前交易，继续？') || !current(key, token)) return;
        primary = null; exchange = []; editing = false;
      } else exchange = exchange.filter(item => item.id !== id);
      await syncAssets(key, token);
    }
    form.elements.type.addEventListener('change', async event => {
      const next = form.elements.type.value;
      if (approvedTypeChange) { approvedTypeChange = false; lastType = next; exchange = []; render(); return; }
      if (next === 'LOAN' && exchange.length) {
        event.stopImmediatePropagation(); form.elements.type.value = lastType;
        const key = contextKey, token = ++generation;
        if (!await adapter.confirm('租借不支持交换球员。清空交换球员并改为租借？') || !current(key, token)) return;
        exchange = []; form.elements.type.value = next; approvedTypeChange = true;
        form.elements.type.dispatchEvent(new Event('change', { bubbles: true }));
        await syncAssets(key, token);
      } else {
        lastType = next;
        // Existing form listeners rebuild the canonical extras synchronously first.
        Promise.resolve().then(() => { decorateCanonical(); renderCash(); });
      }
    }, true);
    form.addEventListener('input', renderCash);
    form.addEventListener('change', renderCash);
    form.addEventListener('submit', event => {
      if (!primary || busy || formError || !ready()) { event.preventDefault(); event.stopImmediatePropagation(); inform(busy ? '请等待球员读取完成。' : formError ? '交易条件未完整载入，请重新选择主球员。' : '请先添加主球员。', true); }
    }, true);
    function update() {
      const next = keyOf(knownContext());
      if (next !== contextKey) {
        if(shortlistDialog?.open)shortlistDialog.close();contextKey = next; ++generation; busy = false; formError = false; primary = null; exchange = []; opponent = ''; editing = false; closePicker();
        const summary = host.querySelector('.trade-desk-offer-summary'); if (summary) summary.remove();
      }
      render();
    }
    function onSaved(offer, navigate=true) {
      const c = knownContext();
      if (!offer || !primary || offer.playerId !== primary.id || offer.scenarioId && offer.scenarioId !== c.scenarioId || ![offer.fromClub, offer.toClub].includes(c.actingClub)) return;
      ++generation; busy = false; primary = null; exchange = []; editing = false; closePicker(); render();if(navigate)adapter.showTab('offers');
    }
    function showOffer(offer) {
      const previous = host.querySelector('.trade-desk-offer-summary'); if (previous) previous.remove();
      if (!offer || offer.scenarioId && offer.scenarioId !== knownContext().scenarioId || ![offer.fromClub, offer.toClub].includes(knownContext().actingClub)) return;
      const summary = host.querySelector('#trade-workbench-summary'); if (!summary) return;
      const wrap = node('div', 'trade-desk-offer-summary'); wrap.dataset.offerId = offer.id;
      const actor = knownContext().actingClub, own = node('section', 'trade-desk-club'), other = node('section', 'trade-desk-club');
      const sell = offer.fromClub === actor, otherClub = sell ? offer.toClub : offer.fromClub;
      shelfHeader(own, actor, true, true); shelfHeader(other, otherClub, false, true);
      const main = adapter.getPlayer(offer.playerId) || { id: offer.playerId };
      const mainCard = assetCard(main, 'primary', true); (sell ? own : other).append(mainCard);
      const assets = offer.terms && offer.terms.exchangeAssets || [];
      assets.forEach(asset => (sell ? other : own).append(assetCard(adapter.getPlayer(asset.playerId) || { id: asset.playerId }, 'exchange', true)));
      const payer = offer.terms && offer.terms.cashPayerClub || offer.toClub;
      const cashLine = node('p', 'trade-desk-offer-cash', `${adapter.clubName(payer)} 支付 ${money(offer.fee)} · 模拟 GBP`);
      wrap.append(own, other, cashLine); summary.after(wrap);
    }
    function edit(offer) {
      update();
      const c = knownContext();
      if (!offer || offer.status !== 'DRAFT' || offer.scenarioId && offer.scenarioId !== c.scenarioId || ![offer.fromClub, offer.toClub].includes(c.actingClub)) return false;
      ++generation; busy = false; formError = false; closePicker();
      primary = { ...(adapter.getPlayer(offer.playerId) || {}), id: offer.playerId, owningClub: offer.fromClub === FREE ? null : offer.fromClub };
      if (offer.fromClub === FREE) Object.assign(primary, { contractStatus: 'FREE_AGENT', availability: 'FREE_AGENT' });
      opponent = offer.fromClub === c.actingClub ? offer.toClub : offer.fromClub;
      exchange = (offer.terms && offer.terms.exchangeAssets || []).map(asset => ({ ...(adapter.getPlayer(asset.playerId) || {}), id: asset.playerId, owningClub: offer.toClub }));
      editing = true; lastType = form.elements.type.value; render(); adapter.showTab('desk'); return true;
    }
    update();
    return { enter:()=>primary?adapter.showTab('desk'):openPicker('auto',''),leave:next=>{if(next!=='select')closePicker();if(shortlistDialog?.open)shortlistDialog.close();}, update, choose, onSaved, showOffer, refreshPicker, edit, setDirectoryLoading(value) { directoryLoading=Boolean(value); refreshPicker(); } };
  }
  window.fcTradeDesk = Object.freeze({ create });
})();
