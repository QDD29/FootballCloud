(() => {
  'use strict';
  const node = (tag, text, className) => {
    const el = document.createElement(tag);
    if (text !== undefined) el.textContent = text;
    if (className) el.className = className;
    return el;
  };
  const button = (text, action, className = 'quiet-button') => {
    const el = node('button', text, className); el.type = 'button';
    el.addEventListener('click', action); return el;
  };
  function group({ host, select, choices }) {
    const buttons = choices.map(([value, label]) => {
      const el = button(label, () => {
        if (select.disabled || select.value === value) return;
        select.value = value; sync(); select.dispatchEvent(new Event('change', { bubbles: true }));
      }, 'training-choice');
      host.append(el); return [value, el];
    });
    function sync() {
      buttons.forEach(([value, el]) => { el.disabled = select.disabled; el.setAttribute('aria-pressed', select.value === value); });
    }
    select.addEventListener('change', sync); sync(); return { sync };
  }
  function player({ host, select, pageSize = 12 }) {
    let page = 1;
    const dialog = node('dialog', undefined, 'training-player-dialog');
    dialog.setAttribute('aria-label', '选择训练球员');
    const header = node('div', undefined, 'training-picker-heading');
    const close = () => { if (dialog.open) dialog.close(); };
    header.append(node('h2', '选择训练球员'), button('关闭', close));
    const search = node('input'); search.type = 'search'; search.placeholder = '搜索本队球员（可选）'; search.setAttribute('aria-label', '搜索训练球员');
    const list = node('div', undefined, 'training-player-list');
    const status = node('p'); status.setAttribute('role', 'status');
    const pager = node('nav', undefined, 'selection-pager'); pager.setAttribute('aria-label', '训练球员分页');
    const prev = button('上一页', () => { page--; render(); });
    const next = button('下一页', () => { page++; render(); });
    pager.append(prev, status, next); dialog.append(header, search, list, pager);
    const trigger = button('选择球员', () => {
      if (select.disabled || !select.children.length) return;
      page = 1; search.value = ''; render(); dialog.showModal(); search.focus();
    }, 'quiet-button training-player-trigger');
    function render() {
      const keyword = search.value.trim().toLocaleLowerCase();
      const options = [...select.children].filter(o => o.value && (!keyword || o.textContent.toLocaleLowerCase().includes(keyword)));
      const pages = Math.max(1, Math.ceil(options.length / pageSize)); page = Math.max(1, Math.min(page, pages)); list.replaceChildren();
      options.slice((page - 1) * pageSize, page * pageSize).forEach(option => {
        const choice = button(option.textContent, () => {
          if (select.disabled || ![...select.children].some(o => o.value === option.value)) return;
          select.value = option.value; sync(); close(); select.dispatchEvent(new Event('change', { bubbles: true }));
        }, 'training-player-option');
        choice.setAttribute('aria-pressed', option.value === select.value); list.append(choice);
      });
      status.textContent = options.length ? `${page} / ${pages} 页 · ${options.length} 人` : '没有符合条件的本队球员';
      prev.disabled = page <= 1; next.disabled = page >= pages;
    }
    function sync() {
      const selected = [...select.children].find(o => o.value === select.value);
      trigger.textContent = selected ? `球员：${selected.textContent} · 更换` : '选择球员';
      trigger.disabled = select.disabled || !select.children.length;
      if (select.disabled) close();
    }
    search.addEventListener('input', () => { page = 1; render(); });
    dialog.addEventListener('close', () => trigger.focus());
    select.addEventListener('change', sync); host.append(trigger, dialog); sync();
    return { sync, close, trigger, dialog, search, list, next, prev };
  }
  window.fcSelectionControls = Object.freeze({ group, player });
})();
