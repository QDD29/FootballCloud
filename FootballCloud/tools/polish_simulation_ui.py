"""One-time integration patch for browser-verified simulation interactions."""
from pathlib import Path

p = Path(__file__).resolve().parents[1] / 'football-portal/src/main/webapp/assets/simulation.js'
s = p.read_text(encoding='utf-8')
def change(old, new):
    global s
    assert old in s, old[:100]
    s = s.replace(old, new)

change('serial: 0 };', 'serial: 0, editingOffer: null };')
change("function labelWorkspace(workspace) { return display(workspace.name, display(workspace.workspaceId, display(workspace.id, '工作空间'))); }", "function labelWorkspace(workspace) { return workspace.name || '我的工作空间'; }")
change('${display(player.playingClub)}`', '${player.clubName || clubName(player.playingClub)}`')
change('    els.offerPlayer.value = id;', "    state.editingOffer = null; els.offerPlayer.disabled = false; els.targetClub.disabled = false;\n    els.offerForm.querySelector('button[type=\"submit\"]').textContent = '保存草稿 →';\n    els.offerPlayer.value = id;")
change("    $('#offer-form').scrollIntoView", "    showSimTab('offers');\n    $('#offer-form').scrollIntoView")
change('const candidate = state.candidates.find(item => item.id === playerSelectId);', 'const candidate = state.editingOffer ? { id: state.editingOffer.playerId, owningClub: state.editingOffer.fromClub } : state.candidates.find(item => item.id === playerSelectId);')
change("      const response = await api(`/scenarios/${encodeURIComponent(state.scenario.id)}/offers`, {\n        method: 'POST',", "      const editing = state.editingOffer;\n      const response = await api(editing ? `/offers/${encodeURIComponent(editing.id)}` : `/scenarios/${encodeURIComponent(state.scenario.id)}/offers`, {\n        method: editing ? 'PUT' : 'POST',")
change("type, fee, currency: 'GBP', expiresAt, ...(type", "type, fee, currency: 'GBP', expiresAt, ...(editing ? { expectedVersion: editing.version, idempotencyKey: randomKey() } : {}), ...(type")
change('      showStatus(els.offerStatus, `草稿已保存：${offer.id}。提交后，来源球队可分别接受或拒绝。`);', "      showStatus(els.offerStatus, `${editing ? '草稿已更新' : '草稿已保存'}：${playerName(offer.playerId)}。提交后请切换来源球队及收件箱处理。`);\n      state.editingOffer = null; els.offerPlayer.disabled = false; els.targetClub.disabled = false;\n      els.offerForm.querySelector('button[type=\"submit\"]').textContent = '保存草稿 →';\n      els.actingClub.value = toClub; els.offerBox.value = 'outbox'; els.offerStatusFilter.value = '';")
change("offer.allowedActions.filter(item => item !== 'edit')", "offer.allowedActions.filter(action => ['accept', 'reject'].includes(action) ? selectedClubId() === offer.fromClub : action === 'cancel' ? true : selectedClubId() === offer.toClub)")
change("    const actionLabels = { submit:", "    if (action === 'edit') { editOffer(offer); return; }\n    const actionLabels = { submit:")
change("      if (action === 'complete') { await loadMarket(); await loadTransfers(); await loadScenarios(state.scenario.id); }", "      if (action === 'complete') { await loadMarket(); await loadTransfers(); await loadScenarios(state.scenario.id); showSimTab('history'); }")
change("    const panel = els.membershipHistory;", "    showSimTab('history');\n    const panel = els.membershipHistory;")
change("${display(item.reason)}${item.initializationEvidence", "${({ INITIAL: '初始归属', PERMANENT: '永久转会', LOAN: '租借生效', LOAN_RETURN: '租借回归', MANUAL_INITIALIZATION: '模拟初始化' })[item.reason] || display(item.reason)}${item.initializationEvidence")
old = """  document.querySelectorAll('[data-sim-tab]').forEach(button => button.addEventListener('click', () => {
    const tab = button.dataset.simTab;
    document.querySelectorAll('[data-sim-tab]').forEach(item => { const active = item === button; item.classList.toggle('active', active); if (active) item.setAttribute('aria-current', 'page'); else item.removeAttribute('aria-current'); });
    document.querySelectorAll('[data-sim-section]').forEach(section => { section.hidden = section.dataset.simSection !== tab; });
    if (tab === 'offers') loadOffers(); if (tab === 'history') loadTransfers();
  }));"""
new = """  function showSimTab(tabName) {
    document.querySelectorAll('[data-sim-tab]').forEach(item => { const active = item.dataset.simTab === tabName; item.classList.toggle('active', active); if (active) item.setAttribute('aria-current', 'page'); else item.removeAttribute('aria-current'); });
    document.querySelectorAll('[data-sim-section]').forEach(section => { section.hidden = section.dataset.simSection !== tabName; });
  }
  function inputLocalTime(value) { const d = new Date(value); return new Date(d.getTime() - d.getTimezoneOffset() * 60000).toISOString().slice(0, 16); }
  function editOffer(offer) {
    state.editingOffer = offer;
    if (![...els.offerPlayer.options].some(item => item.value === offer.playerId)) els.offerPlayer.add(new Option(playerName(offer.playerId), offer.playerId));
    els.offerPlayer.value = offer.playerId; els.offerPlayer.disabled = true;
    els.targetClub.replaceChildren(new Option(clubName(offer.toClub), offer.toClub)); els.targetClub.disabled = true;
    els.offerForm.elements.type.value = offer.type; els.offerForm.elements.fee.value = offer.fee;
    els.offerForm.elements.expiresAt.value = inputLocalTime(offer.expiresAt);
    els.offerForm.elements.loanEndAt.value = offer.loanEndAt ? inputLocalTime(offer.loanEndAt) : '';
    els.loanEnd.hidden = offer.type !== 'LOAN'; els.offerForm.elements.loanEndAt.required = offer.type === 'LOAN';
    els.offerForm.querySelector('button[type="submit"]').textContent = '保存草稿修改 →';
    showStatus(els.offerStatus, `编辑 ${playerName(offer.playerId)} 的草稿；版本 ${offer.version}。`);
    showSimTab('offers'); els.offerForm.scrollIntoView({ behavior: 'smooth', block: 'center' });
  }
  document.querySelectorAll('[data-sim-tab]').forEach(button => button.addEventListener('click', () => {
    showSimTab(button.dataset.simTab);
    if (button.dataset.simTab === 'offers') loadOffers(); if (button.dataset.simTab === 'history') loadTransfers();
  }));
  showSimTab('market');"""
change(old,new)
p.write_text(s, encoding='utf-8')
html = p.parents[1] / 'index.html'
s = html.read_text(encoding='utf-8')
s = s.replace(r'pattern="[0-9]+(\\.[0-9]{1,2})?"', r'pattern="[0-9]+(\.[0-9]{1,2})?"')
html.write_text(s, encoding='utf-8')
print('Simulation tab, draft editing, acting-club actions and decimal form integrated.')
