/* Small DOM-only helper for image assets indexed from the FC26 package. */
(function (global) {
  'use strict';

  const index = global.fcMediaIndex || {};
  const displayMap = global.fcMediaDisplayMap || {};
  const portraitCrops = global.fcPortraitCrops || {};
  const cropTargets = new WeakMap();
  const cropObserver = typeof global.ResizeObserver === 'function' ? new global.ResizeObserver(entries => {
    entries.forEach(entry => fitPortrait(entry.target, entry.contentRect.width, entry.contentRect.height));
  }) : null;
  // Directory pages replace their cards often. Release observation of removed
  // windows so a long browsing session does not retain detached image nodes.
  if (cropObserver && typeof global.MutationObserver === 'function') {
    new global.MutationObserver(records => {
      const changed = new Set();
      records.forEach(record => [...record.addedNodes, ...record.removedNodes].forEach(root => {
        if (root.nodeType !== 1) return;
        if (cropTargets.has(root)) changed.add(root);
        root.querySelectorAll('.fc-portrait-window').forEach(node => changed.add(node));
      }));
      changed.forEach(node => {
        if (!cropTargets.has(node)) return;
        if (node.isConnected) cropObserver.observe(node);
        else cropObserver.unobserve(node);
      });
    }).observe(document.documentElement, { childList: true, subtree: true });
  }
  const labels = { player: '球员', team: '球队', league: '联赛', kit: '球衣' };
  const namespaceByKind = {
    player: 'GAME:FC26:PLAYER:',
    team: 'GAME:FC26:TEAM:',
    league: 'GAME:FC26:LEAGUE:',
    kit: 'GAME:FC26:TEAM:'
  };

  function canonicalKind(kind) {
    const key = String(kind || '').toLowerCase();
    if (key === 'player' || key === 'player_portrait' || key === 'game_player') return 'player';
    if (key === 'team' || key === 'team_crest' || key === 'club') return 'team';
    if (key === 'league' || key === 'league_logo' || key === 'competition') return 'league';
    if (key === 'kit' || key === 'kit_preview') return 'kit';
    return null;
  }

  function normalizeId(kind, input) {
    if (input === undefined || input === null) return null;
    const value = String(input).trim();
    if (!value || value.startsWith('REAL:')) return null;
    const expected = namespaceByKind[kind];
    if (value.startsWith('GAME:')) {
      return expected && value.startsWith(expected) ? value.slice(expected.length) : null;
    }
    if (kind === 'kit' && /^j\d+_\d+_\d+$/.test(value)) return value;
    return /^\d+$/.test(value) ? value : null;
  }

  function resolveUrl(kind, input, options) {
    const category = canonicalKind(kind);
    if (!category) return null;
    const requested = String(input === undefined || input === null ? '' : input).trim();
    // Official PL portraits are keyed by their own source IDs, independently of
    // FC assets. Only bundled, audited relative PNG paths are accepted here.
    const portrait = category === 'player' && displayMap.playerPortraits && displayMap.playerPortraits[requested];
    if (portrait && /^assets\/media\/(real|game)-heads\/p\d+\.png$/.test(portrait)) return portrait;
    // REAL IDs resolve only through the separately reviewed, static display map.
    // This selects an image for presentation only; it does not establish a
    // business identity link or expose FC attributes for a REAL record.
    const mapped = requested.startsWith('REAL:')
      ? (displayMap[category] && displayMap[category][requested])
      : requested;
    if (!mapped) return null;
    const key = normalizeId(category, mapped);
    if (key === null) return null;
    const entry = index[category] && index[category][key];
    if (!entry) return null;
    if (typeof entry === 'string') return entry;
    const theme = options && options.theme === 'dark' ? 'dark' : 'light';
    return entry[theme] || entry.default || entry.dark || entry.light || null;
  }

  function safeClassNames(value) {
    return String(value || '').split(/\s+/).filter(Boolean);
  }

  function initials(name, kind) {
    const value = String(name || '').trim();
    if (!value) return (labels[kind] || '球员').slice(0, 2);
    const words = value.split(/\s+/).filter(Boolean);
    if (words.length > 1) return Array.from(words[0])[0] + Array.from(words[words.length - 1])[0];
    return Array.from(value).slice(0, 2).join('');
  }

  function addClasses(node, supplied, base) {
    node.classList.add('fc-media', base);
    safeClassNames(supplied).forEach(name => node.classList.add(name));
  }

  function fallback(kind, name, className) {
    const label = String(name || labels[kind] || '球员');
    const node = document.createElement('span');
    addClasses(node, className, 'fc-media-fallback');
    node.textContent = initials(label, kind);
    node.setAttribute('role', 'img');
    node.setAttribute('aria-label', label);
    node.dataset.fcMediaFallback = kind;
    return node;
  }

  function fitPortrait(windowNode, width, height) {
    const target = cropTargets.get(windowNode);
    if (!target || width <= 0 || height <= 0) return;
    const [x, y, cropWidth, cropHeight] = target.crop.rect;
    const [imageWidth, imageHeight] = target.crop.size;
    const scale = Math.min(width / cropWidth, height / cropHeight);
    // Clip to the reviewed rectangle itself, including when the page supplies
    // a wider card. Otherwise the spare width could reveal unreviewed torso.
    target.frame.style.width = `${cropWidth * scale}px`;
    target.frame.style.height = `${cropHeight * scale}px`;
    target.frame.style.left = `${(width - cropWidth * scale) / 2}px`;
    target.frame.style.top = `${height - cropHeight * scale}px`;
    target.image.style.width = `${imageWidth * scale}px`;
    target.image.style.height = `${imageHeight * scale}px`;
    target.image.style.left = `${-x * scale}px`;
    target.image.style.top = `${-y * scale}px`;
  }

  function image(kind, id, name, className, options) {
    const category = canonicalKind(kind);
    const src = category && resolveUrl(category, id, options);
    if (!src) return fallback(category || 'player', name, className);

    const alt = String(name || labels[category] || '球员');
    const node = document.createElement('img');
    // Only analyzed official half-body sources receive a display crop. Existing
    // FC head-and-neck images and unknown sources retain their original sizing.
    const crop = category === 'player' && cropObserver && portraitCrops[src];
    let rendered = node;
    if (crop) {
      rendered = document.createElement('span');
      addClasses(rendered, className, 'fc-portrait-window');
      rendered.dataset.fcPortraitSource = src;
      const frame = document.createElement('span');
      frame.classList.add('fc-portrait-frame');
      node.classList.add('fc-portrait-image');
      frame.append(node);
      rendered.append(frame);
      cropTargets.set(rendered, { image: node, frame, crop });
      cropObserver.observe(rendered);
    } else {
      addClasses(node, className, 'fc-media-image');
    }
    node.src = src;
    node.alt = alt;
    if (crop && crop.mediaKind === 'AI_DERIVED') {
      node.alt = alt + '（基于本人参考照的AI辅助头像）';
      rendered.title = '基于本人真实参考照的AI辅助头像；来源与生成说明见图片署名页';
      rendered.dataset.fcMediaProvenance = 'AI_DERIVED';
    }
    node.loading = 'lazy';
    node.decoding = 'async';
    node.addEventListener('error', function onMediaError() {
      if (crop) cropObserver.unobserve(rendered);
      rendered.replaceWith(fallback(category, alt, className));
    }, { once: true });
    return rendered;
  }

  global.fcMedia = Object.freeze({ image, url: resolveUrl });
}(window));
