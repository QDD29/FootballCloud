(() => {
  'use strict';
  const root = document.documentElement;
  if (!root.classList.contains('material-prototype') || !window.fcSpring) return;
  const preference = matchMedia('(prefers-reduced-motion: reduce)');
  const reduced = () => preference.matches;
  const active = new Set();
  const animations = new Set();
  const segments = new Map();
  const buttonSprings = new WeakMap();
  const tokens = { fast: 140, enter: 240, shared: 360, exit: 180, ease: 'cubic-bezier(.2,.75,.25,1)' };
  let pressed = null, ticket = null, returnContext = null, cleanupShared = null;

  // A running spring keeps its velocity when an interaction supplies a new target.
  function track(initial, preset, paint) {
    const values = initial.map(value => window.fcSpring.create(value, preset));
    let frame = 0, last = 0;
    const controller = {
      to(next, immediate = false) {
        values.forEach((spring, i) => immediate || reduced() ? spring.snap(next[i]) : spring.setTarget(next[i]));
        if (immediate || reduced()) { controller.stop(); paint(values.map(s => s.value)); return; }
        if (!frame) { last = performance.now(); active.add(controller); frame = requestAnimationFrame(tick); }
      },
      stop() { cancelAnimationFrame(frame); frame = 0; active.delete(controller); },
      finish() { values.forEach(s => s.snap(s.target)); controller.stop(); paint(values.map(s => s.value)); }
    };
    function tick(now) {
      const dt = (now - last) / 1000; last = now;
      values.forEach(s => s.step(dt)); paint(values.map(s => s.value));
      if (values.every(s => s.settled())) { frame = 0; active.delete(controller); }
      else frame = requestAnimationFrame(tick);
    }
    return controller;
  }
  function animate(element, frames, duration = tokens.enter) {
    if (reduced() || !element || !element.animate) return null;
    const animation = element.animate(frames, { duration, easing: tokens.ease });
    animations.add(animation);
    animation.finished.then(() => animations.delete(animation), () => animations.delete(animation));
    return animation;
  }
  function reveal(element) {
    animate(element, [{ opacity: .5, transform: 'translateY(5px)' }, { opacity: 1, transform: 'translateY(0)' }]);
  }
  function measureSegments(nav, instant = false) {
    const entry = segments.get(nav);
    const selected = [...nav.children].find(el => el.matches('a.active,button.active'));
    if (!entry || !selected || !nav.getClientRects().length) { if (entry) entry.indicator.hidden = true; return; }
    entry.indicator.hidden = false;
    const target = [selected.offsetLeft, selected.offsetTop, selected.offsetWidth, selected.offsetHeight];
    // A one-pixel plane changes only its transform; no per-frame geometry reads.
    entry.spring.to(target, instant || !entry.ready); entry.ready = true;
  }
  function collectSegments() {
    for (const [nav, entry] of segments) {
      if (!nav.isConnected) { entry.observer.disconnect(); entry.resize.disconnect(); entry.spring.stop(); segments.delete(nav); }
    }
    document.querySelectorAll('.main-nav,#real-view .real-tabs,#real-view .real-detail-tabs').forEach(nav => {
      if (segments.has(nav)) return;
      const indicator = document.createElement('span'); indicator.className = 'material-indicator'; indicator.setAttribute('aria-hidden', 'true');
      const spring = track([0, 0, 100, 36], 'navigation', ([x, y, w, h]) => { indicator.style.transform = `translate(${x}px,${y}px) scale(${Math.max(1,w)/100},${Math.max(1,h)/36})`; });
      const observer = new MutationObserver(() => measureSegments(nav));
      const resize = new ResizeObserver(() => measureSegments(nav, true));
      nav.classList.add('material-segments'); nav.append(indicator);
      segments.set(nav, { indicator, spring, observer, resize, ready: false });
      observer.observe(nav, { subtree: true, attributes: true, attributeFilter: ['class'] }); resize.observe(nav);
      measureSegments(nav, true);
    });
  }

  const buttonSelector = '#real-view .real-glass-button,#real-view .primary-button,.fc-dialog .primary-button,.fc-dialog .quiet-button';
  function press(element, down) {
    if (!element) return;
    if (down && element.disabled) return;
    element.toggleAttribute('data-pressed', down);
    if (down) element.dataset.pressed = 'true';
    let spring = buttonSprings.get(element);
    if (!spring) {
      spring = track([1], 'press', ([scale]) => { element.style.transform = `scale(${scale})`; });
      buttonSprings.set(element, spring);
    }
    spring.to([down && !reduced() ? .977 : 1]);
  }
  function release() { if (pressed) press(pressed, false); pressed = null; }

  function visibleRect(element) {
    if (!element || !element.isConnected || !element.getClientRects().length) return null;
    const r = element.getBoundingClientRect();
    return r.width > 0 && r.height > 0 ? { x: r.x, y: r.y, width: r.width, height: r.height } : null;
  }
  function snapshot(element) {
    const rect = visibleRect(element); if (!rect) return null;
    const style = getComputedStyle(element);
    const part = node => {
      const bounds = visibleRect(node); if (!bounds) return null;
      const css = getComputedStyle(node);
      return { node, bounds, color: css.color, font: css.font, text: node.textContent, image: node.tagName === 'IMG' ? node.currentSrc || node.src : null };
    };
    const logos = [...element.querySelectorAll('.real-score-crest,.real-fixture-crest')].map(part).filter(Boolean);
    const score = part(element.querySelector('.real-score-number,.real-fixture-result'));
    return { rect, logos, score, background: style.background, border: style.border, radius: style.borderRadius };
  }
  function shared(from, to) {
    if (cleanupShared) cleanupShared();
    if (!from || !to || reduced()) return;
    const layer = document.createElement('div'); layer.className = 'material-transition-layer';
    Object.assign(layer.style, { position: 'fixed', inset: '0', pointerEvents: 'none', zIndex: '500', overflow: 'hidden' });
    layer.setAttribute('aria-hidden', 'true'); document.body.append(layer);
    const hidden = [], animations = [];
    const place = (node, rect) => Object.assign(node.style, { position: 'absolute', margin: '0', left: `${rect.x}px`, top: `${rect.y}px`, width: `${rect.width}px`, height: `${rect.height}px`, transformOrigin: '0 0' });
    const transform = (a, b) => `translate(${b.x-a.x}px,${b.y-a.y}px) scale(${b.width/a.width},${b.height/a.height})`;
    const surface = document.createElement('div'); place(surface, from.rect);
    Object.assign(surface.style, { background: from.background, border: from.border, borderRadius: from.radius }); layer.append(surface);
    animations.push(animate(surface, [{ transform:'none', opacity:.65 }, { transform:transform(from.rect,to.rect), opacity:0 }], tokens.shared));
    const pair = (a, b) => {
      if (!a || !b) return;
      const clone = document.createElement(a.image ? 'img' : 'div');
      if (a.image) { clone.src = a.image; clone.alt = ''; clone.style.objectFit = 'contain'; }
      else { clone.textContent = a.text; Object.assign(clone.style, { font:a.font, color:a.color, whiteSpace:'nowrap', display:'grid', placeItems:'center' }); }
      place(clone, a.bounds); layer.append(clone);
      hidden.push([b.node, b.node.style.visibility]); b.node.style.visibility = 'hidden';
      animations.push(animate(clone, [{ transform:'none', opacity:1 }, { transform:transform(a.bounds,b.bounds), opacity:1 }], tokens.shared));
    };
    from.logos.forEach((logo, index) => pair(logo, to.logos[index])); pair(from.score, to.score);
    let finished = false;
    const finish = () => { if (finished) return; finished = true; hidden.forEach(([node, visibility]) => { node.style.visibility = visibility; }); layer.remove(); if (cleanupShared === cancel) cleanupShared = null; };
    const cancel = () => { animations.forEach(a => a && a.cancel()); finish(); };
    cleanupShared = cancel;
    Promise.all(animations.filter(Boolean).map(a => a.finished.catch(() => {}))).then(finish);
  }
  function endTicket(origin) {
    if (!origin) return;
    origin.control?.removeAttribute('aria-busy');
    if (ticket === origin) ticket = null;
  }
  function beginMatch(source) {
    endTicket(ticket);
    if (!source || !source.isConnected) return null;
    const control = source.matches('button') ? source : source.querySelector('.real-hero-cta');
    control?.setAttribute('aria-busy', 'true');
    ticket = { source, control };
    return ticket;
  }
  function openMatch(origin, hero, commit) {
    const from = origin && snapshot(origin.source);
    returnContext = origin ? { ...origin, scroll:window.scrollY } : null;
    endTicket(origin); commit();
    shared(from, snapshot(hero));
    const detail = hero.closest('#real-record-detail');
    const back = detail?.querySelector('.real-text-action'); back?.focus({ preventScroll:true });
    reveal(detail?.querySelector('.real-detail-panels'));
  }
  function closeMatch(detail, commit) {
    if (!returnContext || detail.dataset.detailKind !== 'match') return false;
    const context = returnContext; returnContext = null;
    if (cleanupShared) cleanupShared();
    const from = snapshot(detail.querySelector('.real-match-hero'));
    commit(); window.scrollTo({ top:context.scroll, behavior:'instant' });
    shared(from, snapshot(context.source));
    if (context.control?.isConnected) context.control.focus({ preventScroll:true });
    return true;
  }

  const dialogs = new WeakMap();
  function openDialog(dialog) {
    root.classList.add('material-modal-open');
    const state = { closing:false, animation:null }; dialogs.set(dialog, state);
    state.animation = animate(dialog, [{ opacity:0, transform:'translateY(18px) scale(.975)' }, { opacity:1, transform:'translateY(0) scale(1)' }]);
  }
  function closeDialog(dialog, value) {
    const state = dialogs.get(dialog);
    if (state?.closing) return;
    const current = getComputedStyle(dialog);
    const from = { opacity:current.opacity, transform:current.transform };
    if (state) { state.closing = true; state.animation?.cancel(); }
    root.classList.remove('material-modal-open');
    const animation = animate(dialog, [from, { opacity:0, transform:'translateY(18px) scale(.975)' }], tokens.exit);
    const close = () => { if (dialog.open) dialog.close(value); dialogs.delete(dialog); };
    if (animation) animation.finished.then(close, close); else close();
  }
  function cancelNavigation() {
    endTicket(ticket); returnContext = null;
    if (cleanupShared) cleanupShared();
    release();
  }
  window.fcMotion = { enabled:true, reduced, reveal, beginMatch, endTicket, openMatch, closeMatch, openDialog, closeDialog, cancelNavigation };

  document.addEventListener('DOMContentLoaded', () => {
    function applyPreference() {
      root.classList.toggle('material-motion-reduced', reduced());
      if (reduced()) { release(); active.forEach(c => c.finish()); animations.forEach(a => a.finish()); if (cleanupShared) cleanupShared(); }
    }
    preference.addEventListener('change', applyPreference); applyPreference();
    collectSegments();
    new MutationObserver(collectSegments).observe(document.querySelector('#real-view'), { childList:true, subtree:true });
    document.addEventListener('pointerdown', event => { if (event.button !== 0) return; const button = event.target.closest(buttonSelector); if (button && !button.disabled) { release(); pressed = button; press(button,true); } });
    document.addEventListener('pointerup', release); document.addEventListener('pointercancel', release); window.addEventListener('blur', release);
    document.addEventListener('keydown', event => { if (!event.repeat && ['Enter',' '].includes(event.key) && event.target.matches(buttonSelector)) { pressed = event.target; press(pressed,true); } });
    document.addEventListener('keyup', release);
    window.addEventListener('fc:navigate', () => { cancelNavigation(); collectSegments(); segments.forEach((_,nav) => measureSegments(nav)); });
    window.addEventListener('fc:release', cancelNavigation);
  });
})();
