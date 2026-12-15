(() => {
  'use strict';
  const body = document.body;
  const drawerSelector = '.fc-agent, .fc-buy-negotiation';
  const statusSelector = '[role="status"],.subtle,.directory-status,.form-status,.market-data-body > p,.simulation-state,.training-note,.personal-content,.agent-state,.analysis-status,.view-startup,#snapshot-meta';
  const waiting = /^(正在(?:读取|加载|连接|准备|查询|获取|核对)|加载中|读取[^。！？\n]{0,24}[…\.]{1,3}$)/;
  const backdrop = document.createElement('div');
  backdrop.className = 'coach-drawer-backdrop';
  backdrop.hidden = true;
  backdrop.setAttribute('aria-hidden','true');
  body.append(backdrop);

  function topDrawer() {
    return body.querySelector('.fc-buy-negotiation:not([hidden])') || body.querySelector('.fc-agent:not([hidden])');
  }

  function updateDrawers() {
    const active = topDrawer();
    const shell = body.querySelector('.app-shell');
    if (shell) shell.inert = Boolean(active);
    backdrop.hidden = !active;
    body.querySelectorAll(drawerSelector).forEach(drawer => {
      drawer.inert = Boolean(active && drawer !== active);
      drawer.setAttribute('role', 'dialog');
      drawer.setAttribute('aria-modal', String(drawer === active));
    });
  }

  function closeTop() {
    const drawer = topDrawer();
    const close = drawer && [...drawer.querySelectorAll('header button')].find(button => (window.fcLanguage?.sourceText(button) ?? button.textContent).trim() === '关闭');
    close?.click();
  }
  backdrop.addEventListener('click', closeTop);
  document.addEventListener('keydown', event => {
    const drawer = topDrawer();
    if (!drawer || document.querySelector('dialog:modal')) return;
    if (event.key === 'Escape') {
      event.preventDefault();
      closeTop();
    } else if (event.key === 'Tab') {
      const controls = [...drawer.querySelectorAll('button,input,select,textarea,a[href],summary,[tabindex="0"]')]
        .filter(el => !el.disabled && el.getClientRects().length && !el.closest('[inert]'));
      const first = controls[0], last = controls[controls.length - 1];
      if (first && (!drawer.contains(document.activeElement) || (event.shiftKey ? document.activeElement === first : document.activeElement === last))) {
        event.preventDefault();
        (event.shiftKey ? last : first).focus();
      }
    }
  });

  function syncStatus(element) {
    const loading = element.childElementCount === 0 && waiting.test(element.textContent.trim());
    element.classList.toggle('coach-loading', loading);
  }
  body.querySelectorAll(statusSelector).forEach(syncStatus);
  const observer = new MutationObserver(changes => {
    let drawersChanged = false;
    for (const change of changes) {
      const target = change.target.nodeType === Node.TEXT_NODE ? change.target.parentElement : change.target;
      if (!target) continue;
      if (change.type === 'attributes') {
        if (target.matches(drawerSelector)) drawersChanged = true;
        continue;
      }
      if (target.matches(statusSelector)) syncStatus(target);
      for (const node of change.addedNodes) {
        if (node.nodeType !== Node.ELEMENT_NODE) continue;
        if (node.matches(drawerSelector)) drawersChanged = true;
        if (node.matches(statusSelector)) syncStatus(node);
        node.querySelectorAll(statusSelector).forEach(syncStatus);
      }
    }
    if (drawersChanged) updateDrawers();
  });
  observer.observe(body,{subtree:true,childList:true,characterData:true,attributes:true,attributeFilter:['hidden']});
  updateDrawers();

  // A compact set of direct page destinations, including the beginning and end.
  function renderPages(host,current,count,go,disabled=false) {
    host.replaceChildren();
    const destinations = [...new Set([1,current-1,current,current+1,count])]
      .filter(value=>value>=1 && value<=count).sort((a,b)=>a-b);
    let last = 0;
    for (const page of destinations) {
      if (last && page > last+1) {
        const gap = document.createElement('span');
        gap.textContent = '…';
        gap.setAttribute('aria-hidden','true');
        host.append(gap);
      }
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'coach-page';
      button.textContent = String(page);
      button.setAttribute('aria-label','第 '+page+' 页');
      if (page===current) button.setAttribute('aria-current','page');
      button.disabled = disabled || page===current;
      button.addEventListener('click',()=>go(page));
      host.append(button);
      last = page;
    }
  }
  function openModal(dialog) {
    if (dialog.parentElement !== body) body.append(dialog);
    if (!dialog.open) dialog.showModal();
  }
  window.fcCoachShell = {renderPages,openModal};
})();
