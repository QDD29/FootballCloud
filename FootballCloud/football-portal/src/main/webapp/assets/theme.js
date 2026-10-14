/* Runs before styles to keep the saved/system theme stable during first paint. */
(() => {
  'use strict';
  const root = document.documentElement;
  const system = window.matchMedia('(prefers-color-scheme: dark)');
  const labels = { system: '跟随系统', light: '浅色', dark: '深色' };
  let preference = 'system';
  try { const saved = localStorage.getItem('fc-theme'); if (Object.hasOwn(labels, saved)) preference = saved; } catch (_) { /* Private browsing may deny storage. */ }
  function apply() {
    root.dataset.theme = preference === 'system' ? (system.matches ? 'dark' : 'light') : preference;
    const control = document.getElementById('theme-toggle');
    if (control) {
      control.textContent = `外观：${labels[preference]}`;
      control.setAttribute('aria-label', `外观：${labels[preference]}，点击切换`);
    }
    const meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.content = root.dataset.theme === 'dark' ? '#17161c' : '#f5f5f8';
  }
  apply();
  system.addEventListener('change', apply);
  document.addEventListener('DOMContentLoaded', () => {
    apply();
    document.getElementById('theme-toggle')?.addEventListener('click', () => {
      const modes = ['system', 'light', 'dark'];
      preference = modes[(modes.indexOf(preference) + 1) % modes.length];
      try { localStorage.setItem('fc-theme', preference); } catch (_) { /* Theme still works without persistence. */ }
      apply();
    });
  });
})();
