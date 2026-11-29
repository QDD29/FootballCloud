// 用途：处理用户自助注册界面和响应。
(() => {
  'use strict';
  const app = window.fcApp;
  const form = document.getElementById('registration-form');
  if (!app || !form) return;
  const login = document.getElementById('login-form');
  const status = document.getElementById('registration-status');
  const loginStatus = document.getElementById('login-status');
  const open = document.getElementById('registration-open');
  const back = document.getElementById('registration-back');
  const submit = form.querySelector('button[type="submit"]');
  const title = document.getElementById('auth-title');
  const description = document.getElementById('auth-description');
  let busy = false, revision = 0;
  function message(node, text, error = false) {
    node.textContent = text; node.classList.toggle('error', error);
    node.setAttribute('aria-live', error ? 'assertive' : 'polite');
  }
  function show(register, focus = true) {
    if (busy) return;
    form.reset(); message(status, ''); message(loginStatus, '');
    login.hidden = register; form.hidden = !register;
    title.textContent = register ? '注册 Football Cloud' : '登录 Football Cloud';
    description.textContent = register ? '创建普通用户账号，开始管理自己的模拟球队。' : '登录后选择或创建阵容方案。';
    if (focus) (register ? form : login).querySelector('input[name="username"]').focus({ preventScroll: true });
  }
  open.addEventListener('click', () => show(true));
  back.addEventListener('click', () => show(false));
  form.addEventListener('submit', async event => {
    event.preventDefault(); if (busy) return;
    const fields = new FormData(form);
    const username = String(fields.get('username') || '').trim();
    const password = String(fields.get('password') || '');
    const confirmPassword = String(fields.get('confirmPassword') || '');
    if (!/^[A-Za-z0-9_.-]{3,64}$/.test(username)) { message(status, '账号须为3至64位字母、数字或_.-', true); return; }
    if (password.length < 12 || password.length > 128) { message(status, '密码长度须为12至128个字符。', true); return; }
    if (password !== password.trim()) { message(status, '密码首尾不能包含空白字符。', true); return; }
    if (password !== confirmPassword) { message(status, '两次输入的密码不一致。', true); return; }
    const current = ++revision;
    busy = true; submit.disabled = back.disabled = true; form.setAttribute('aria-busy', 'true');
    message(status, '正在创建账号…');
    try {
      // Read the current anonymous session token immediately before the write.
      const info = await app.request('/registration');
      if (current !== revision) return;
      const csrf = info.meta && info.meta.csrfToken;
      if (!csrf) throw new Error('注册暂未就绪，请刷新后重试。');
      await app.request('/registration', { method: 'POST', headers: { 'X-CSRF-Token': csrf }, body: JSON.stringify({ username, password, confirmPassword }) });
      if (current !== revision) return;
      busy = false; show(false);
      login.querySelector('input[name="username"]').value = username;
      login.querySelector('input[name="password"]').focus({ preventScroll: true });
      message(loginStatus, '注册成功，请使用新账号登录。');
    } catch (error) {
      if (current === revision) message(status, error.message || '注册未完成，请稍后重试。', true);
    } finally {
      if (current === revision) {
        form.querySelector('input[name="password"]').value = '';
        form.querySelector('input[name="confirmPassword"]').value = '';
        busy = false; submit.disabled = back.disabled = false; form.setAttribute('aria-busy', 'false');
      }
    }
  });
  window.addEventListener('fc:session', event => {
    if (!event.detail || !event.detail.user) return;
    revision++; busy = false; submit.disabled = back.disabled = false; form.setAttribute('aria-busy', 'false'); show(false, false);
  });
})();
