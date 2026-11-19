// 用途：显示公开数据新鲜度并检查同步进度。
(() => {
  'use strict';
  const app = window.fcApp;
  if (!app) return;
  const host = document.querySelector('#main-content');
  if (!host) return;
  const banner = document.createElement('aside'); banner.className = 'site-update-status'; banner.hidden = true; banner.setAttribute('role', 'status');
  const message = document.createElement('span'), retry = document.createElement('button'); retry.type = 'button'; retry.className = 'quiet-button'; retry.textContent = '重试更新'; retry.hidden = true; banner.append(message, retry); host.prepend(banner);
  let busy = false, timer = null, polls = 0, offline = false;
  const networkAvailable = () => !window.navigator || window.navigator.onLine !== false;
  function show(text, canRetry = false) { banner.hidden = !text; message.textContent = text; retry.hidden = !canRetry; }
  function cancelPoll() { if (timer) window.clearTimeout(timer); timer = null; }
  function planPoll(data) { cancelPoll(); if ((data.running || data.lastStatus === 'READY' && !data.publicationHeld && data.enabled && data.autoPublish) && polls++ < 80) timer = window.setTimeout(() => inspect(false), 15000); }
  async function render(data) {
    const release = app.getRelease();
    if (data.activeReleaseId && data.activeReleaseId !== release?.releaseId) await app.refreshRelease();
    if (data.running) show('正在后台获取官方足球数据，当前页面可继续使用。');
    else if (data.lastStatus === 'FAILED') show(data.lastMessage || '官方数据更新未成功，请检查网络后重试。已有数据仍可使用。', true);
    else if (data.lastStatus === 'READY') show(data.publicationHeld || !data.autoPublish || !data.enabled ? '新数据已获取，等待管理员核对发布。' : '新数据已获取，校验通过，等待自动发布。');
    else show('');
    planPoll(data);
  }
  async function inspect(trigger = true, retryRequested = false) {
    if (busy) return;
    if (!networkAvailable()) { offline = true; cancelPoll(); show('当前设备未连接网络，联网后可重试更新。已有数据仍可使用。', true); return; }
    busy = true; retry.disabled = true;
    try {
      const response = await app.request('/data-status'); let data = response.data;
      if (trigger) {
        const csrf = response.meta?.csrfToken;
        if (!csrf) throw new Error('更新检查尚未就绪，请刷新后重试。');
        const result = await app.request('/data-status/check', { method: 'POST', headers: { 'X-CSRF-Token': csrf }, body: JSON.stringify({ retry: retryRequested }) }); data = result.data;
        if (retryRequested && !data.started && !data.running && data.lastStatus === 'FAILED') { show('暂时无法更新，请检查网络后稍等一分钟再重试。已有数据仍可使用。', true); return; }
      }
      offline = false; await render(data);
    } catch (error) { show(networkAvailable() ? '无法检查官方数据更新，请确认本机服务和网络可用后重试。已有数据仍可使用。' : '当前设备未连接网络，联网后可重试更新。已有数据仍可使用。', true); }
    finally { busy = false; retry.disabled = false; }
  }
  retry.addEventListener('click', () => { polls = 0; inspect(true, true); });
  window.addEventListener('offline', () => { offline = true; cancelPoll(); show('当前设备未连接网络，联网后可重试更新。已有数据仍可使用。', true); });
  window.addEventListener('online', () => { if (offline) { polls = 0; inspect(true, true); } });
  window.addEventListener('pagehide', cancelPoll);
  inspect();
})();
