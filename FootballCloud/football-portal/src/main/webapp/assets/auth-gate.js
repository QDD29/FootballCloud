// 用途：首次进入站点时的登录闸门；登录、注册与「稍后再说」都在这里完成。
(() => {
  'use strict';
  const app = window.fcApp;
  if (!app) return;
  const SKIP_KEY = 'fc-auth-gate-skip';
  let gate = null, lastUser = null, busy = false;

  const TEMPLATE = `
    <div class="auth-gate-card" role="document">
      <aside class="auth-gate-brand">
        <span class="auth-gate-logo"><img class="coach-brand-mark" src="assets/brand-mark.svg" width="42" height="42" alt=""><span class="auth-gate-logo-copy"><strong>绿茵云</strong><small>Football Cloud</small></span></span>
        <h2>登录后进入你的球队</h2>
        <p>查看赛季表现，安排训练，规划下一场比赛。</p>
        <ul class="auth-gate-points">
          <li><i>01</i><span><strong>阵容方案</strong>保存首发、替补与预算，随时接着调。</span></li>
          <li><i>02</i><span><strong>收藏名单</strong>收藏球员、球队与比赛。</span></li>
          <li><i>03</i><span><strong>引援评估</strong>报价、合同与伤情记录都归属于你的账号。</span></li>
        </ul>
        <p class="auth-gate-note">英超赛季数据 · FC 26 能力档案</p>
      </aside>
      <section class="auth-gate-panel">
        <button id="auth-gate-close" class="auth-gate-close" type="button" aria-label="关闭登录，先浏览公开数据">✕</button>
        <div class="auth-gate-head">
          <span class="section-kicker" id="auth-gate-kicker">账户</span>
          <h2 id="auth-gate-title">登录 Football Cloud</h2>
          <p id="auth-gate-description">使用账号登录后开始管理你的球队。</p>
        </div>
        <form id="auth-gate-login" class="auth-gate-form" novalidate>
          <label class="filter-field"><span>用户名</span><input name="username" autocomplete="username" maxlength="64" required></label>
          <label class="filter-field"><span>密码</span><input name="password" type="password" autocomplete="current-password" maxlength="128" required></label>
          <button class="primary-button" type="submit">登录 <span aria-hidden="true">→</span></button>
          <div id="auth-gate-login-status" class="form-status" role="status"></div>
        </form>
        <form id="auth-gate-register" class="auth-gate-form" hidden novalidate>
          <label class="filter-field"><span>用户名</span><input name="username" autocomplete="username" minlength="3" maxlength="64" pattern="[A-Za-z0-9_.\\-]{3,64}" aria-describedby="auth-gate-help" required></label>
          <label class="filter-field"><span>密码</span><input name="password" type="password" autocomplete="new-password" minlength="12" maxlength="128" aria-describedby="auth-gate-help" required></label>
          <label class="filter-field"><span>确认密码</span><input name="confirmPassword" type="password" autocomplete="new-password" minlength="12" maxlength="128" required></label>
          <p id="auth-gate-help" class="auth-gate-help">用户名为 3–64 位字母、数字或 _ . -；密码 12–128 个字符，首尾不留空格。</p>
          <button class="primary-button" type="submit">创建账号 <span aria-hidden="true">→</span></button>
          <div id="auth-gate-register-status" class="form-status" role="status"></div>
        </form>
        <div class="auth-gate-actions">
          <button id="auth-gate-switch" class="auth-gate-link" type="button">还没有账号？注册</button>
          <button id="auth-gate-skip" class="auth-gate-link auth-gate-skip" type="button">先浏览公开数据 →</button>
        </div>
      </section>
    </div>`;

  function build() {
    gate = document.createElement('dialog');
    gate.id = 'auth-gate';
    gate.className = 'auth-gate';
    gate.setAttribute('aria-labelledby', 'auth-gate-title');
    gate.innerHTML = TEMPLATE;
    document.body.append(gate);

    const login = gate.querySelector('#auth-gate-login');
    const register = gate.querySelector('#auth-gate-register');
    const title = gate.querySelector('#auth-gate-title');
    const description = gate.querySelector('#auth-gate-description');
    const loginStatus = gate.querySelector('#auth-gate-login-status');
    const registerStatus = gate.querySelector('#auth-gate-register-status');
    const switchButton = gate.querySelector('#auth-gate-switch');
    let registerOpen = false;

    const message = (node, text, error = false) => {
      node.textContent = text; node.classList.toggle('error', error);
      node.setAttribute('aria-live', error ? 'assertive' : 'polite');
    };
    const showRegister = open => {
      if (busy) return;
      registerOpen = open;
      login.hidden = open; register.hidden = !open;
      title.textContent = open ? '创建 Football Cloud 账号' : '登录 Football Cloud';
      description.textContent = open ? '注册后即可保存阵容、名单与伤情记录。' : '使用账号登录后开始管理你的球队。';
      switchButton.textContent = open ? '已有账号？登录' : '还没有账号？注册';
      message(loginStatus, ''); message(registerStatus, '');
      (open ? register : login).querySelector('input[name="username"]').focus({ preventScroll: true });
    };
    const close = skip => {
      if (skip) { try { sessionStorage.setItem(SKIP_KEY, '1'); } catch (error) { /* ignore */ } }
      busy = false;
      if (gate.open) gate.close();
    };

    switchButton.addEventListener('click', () => showRegister(!registerOpen));
    gate.querySelector('#auth-gate-skip').addEventListener('click', () => close(true));
    gate.querySelector('#auth-gate-close').addEventListener('click', () => close(true));
    gate.addEventListener('cancel', event => { event.preventDefault(); close(false); });

    login.addEventListener('submit', async event => {
      event.preventDefault();
      if (busy) return;
      const fields = new FormData(login);
      const username = String(fields.get('username') || '').trim();
      const password = String(fields.get('password') || '');
      if (!username || !password) { message(loginStatus, '请输入用户名和密码。', true); return; }
      const submit = login.querySelector('button[type="submit"]');
      busy = true; submit.disabled = true; login.setAttribute('aria-busy', 'true');
      message(loginStatus, '正在登录…');
      try {
        await app.request('/session', { method: 'POST', body: JSON.stringify({ username, password }) });
        await app.refreshSession();
        message(loginStatus, '登录成功。');
        try { sessionStorage.removeItem(SKIP_KEY); } catch (error) { /* ignore */ }
        busy = false; submit.disabled = false; login.removeAttribute('aria-busy');
        login.reset();
        close(false);
      } catch (error) {
        message(loginStatus, app.failureMessage(error, 'login'), true);
        busy = false; submit.disabled = false; login.setAttribute('aria-busy', 'false');
      }
    });

    register.addEventListener('submit', async event => {
      event.preventDefault();
      if (busy) return;
      const fields = new FormData(register);
      const username = String(fields.get('username') || '').trim();
      const password = String(fields.get('password') || '');
      const confirmPassword = String(fields.get('confirmPassword') || '');
      if (!/^[A-Za-z0-9_.-]{3,64}$/.test(username)) { message(registerStatus, '账号须为 3 至 64 位字母、数字或 _ . -', true); return; }
      if (password.length < 12 || password.length > 128) { message(registerStatus, '密码长度须为 12 至 128 个字符。', true); return; }
      if (password !== password.trim()) { message(registerStatus, '密码首尾不能包含空白字符。', true); return; }
      if (password !== confirmPassword) { message(registerStatus, '两次输入的密码不一致。', true); return; }
      const submit = register.querySelector('button[type="submit"]');
      busy = true; submit.disabled = true; register.setAttribute('aria-busy', 'true');
      message(registerStatus, '正在创建账号…');
      try {
        const info = await app.request('/registration');
        const csrf = info.meta && info.meta.csrfToken;
        if (!csrf) throw new Error('注册暂未就绪，请刷新后重试。');
        await app.request('/registration', { method: 'POST', headers: { 'X-CSRF-Token': csrf }, body: JSON.stringify({ username, password, confirmPassword }) });
        busy = false; submit.disabled = false; register.removeAttribute('aria-busy');
        showRegister(false);
        login.querySelector('input[name="username"]').value = username;
        login.querySelector('input[name="password"]').focus({ preventScroll: true });
        message(loginStatus, '注册成功，请使用新账号登录。');
      } catch (error) {
        message(registerStatus, error.message || '注册未完成，请稍后重试。', true);
        busy = false; submit.disabled = false; register.setAttribute('aria-busy', 'false');
        register.querySelector('input[name="password"]').value = '';
        register.querySelector('input[name="confirmPassword"]').value = '';
      }
    });
  }

  function open() {
    if (!gate) build();
    if (gate.open) return;
    if (!gate.showModal) return;
    gate.showModal();
    const input = gate.querySelector(registerVisible() ? '#auth-gate-register' : '#auth-gate-login').querySelector('input[name="username"]');
    window.setTimeout(() => input.focus({ preventScroll: true }), 30);
  }
  const registerVisible = () => gate && !gate.querySelector('#auth-gate-register').hidden;

  window.addEventListener('fc:session', event => {
    const user = event.detail && event.detail.user;
    const hadUser = Boolean(lastUser);
    lastUser = user || null;
    if (user) {
      try { sessionStorage.removeItem(SKIP_KEY); } catch (error) { /* ignore */ }
      if (gate && gate.open) gate.close();
      return;
    }
    let skipped = false;
    try { skipped = sessionStorage.getItem(SKIP_KEY) === '1'; } catch (error) { /* ignore */ }
    if (hadUser || !skipped) open();
  });

  window.fcAuthGate = { open };
})();
