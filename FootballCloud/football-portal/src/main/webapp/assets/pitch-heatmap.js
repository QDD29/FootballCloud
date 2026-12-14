/*
 * 球场热力图渲染器（真实事件坐标 → 核密度热图）
 *
 * 口径说明：热区由事件坐标（触球、传球、带球、射门、防守动作）做核密度估计得到，
 * 与主流数据站的球员热图同口径；它不是 GPS 跑位轨迹。
 *
 * 用法：
 *   const heat = FCPitchHeat.create(el, { theme:'auto', radius:9, showPoints:true });
 *   heat.setPoints([[60,40],[75,32],...]);
 */
(function (global) {
  'use strict';

  var PITCH = { w: 120, h: 80 };

  var RAMP = [
    [0.00, [42, 116, 214]],
    [0.18, [24, 168, 206]],
    [0.36, [52, 190, 132]],
    [0.55, [214, 208, 62]],
    [0.72, [246, 158, 44]],
    [0.88, [238, 88, 42]],
    [1.00, [206, 30, 44]]
  ];

  function rampColor(t) {
    t = t < 0 ? 0 : t > 1 ? 1 : t;
    for (var i = 1; i < RAMP.length; i++) {
      if (t <= RAMP[i][0]) {
        var a = RAMP[i - 1], b = RAMP[i];
        var k = (t - a[0]) / (b[0] - a[0] || 1);
        return [
          a[1][0] + (b[1][0] - a[1][0]) * k,
          a[1][1] + (b[1][1] - a[1][1]) * k,
          a[1][2] + (b[1][2] - a[1][2]) * k
        ];
      }
    }
    return RAMP[RAMP.length - 1][1];
  }

  function isDark(theme) {
    if (theme === 'dark') return true;
    if (theme === 'light') return false;
    if (document.documentElement.dataset.theme) return document.documentElement.dataset.theme === 'dark';
    if (global.matchMedia && global.matchMedia('(prefers-color-scheme: dark)').matches) return true;
    return false;
  }

  // 以 120 x 80 码为坐标基准画球场
  var clipSeq = 0;
  function pitchMarkup(dark) {
    var line = dark ? 'rgba(240,248,244,0.5)' : 'rgba(18,44,30,0.5)';
    var grass = dark ? 'rgba(255,255,255,0.016)' : 'rgba(24,80,48,0.045)';
    var clipId = 'fcp-clip-' + (++clipSeq);
    var s = [];
    s.push('<defs><clipPath id="' + clipId + '"><rect x="0" y="0" width="120" height="80" rx="1.6"/></clipPath></defs>');
    s.push('<g clip-path="url(#' + clipId + ')">');
    for (var i = 0; i < 8; i++) {
      if (i % 2) continue;
      s.push('<rect x="' + i * 15 + '" y="0" width="15" height="80" fill="' + grass + '"/>');
    }
    s.push('</g>');
    var g = 'fill="none" stroke="' + line + '" stroke-width="0.32"';
    s.push('<g ' + g + '>');
    s.push('<rect x="0.5" y="0.5" width="119" height="79" rx="1.2"/>');
    s.push('<line x1="60" y1="0.5" x2="60" y2="79.5"/>');
    s.push('<circle cx="60" cy="40" r="10"/>');
    s.push('<circle cx="60" cy="40" r="0.6" fill="' + line + '" stroke="none"/>');
    // 两侧禁区 18 x 44，小禁区 6 x 20，点球点 12 码
    [0, 1].forEach(function (side) {
      var left = side === 0;
      var x0 = left ? 0.5 : 119.5;
      var dir = left ? 1 : -1;
      var spotX = x0 + 12 * dir;
      var edge = x0 + 18 * dir;
      var arcSweep = left ? 1 : 0;
      s.push('<rect x="' + (left ? x0 : x0 - 18) + '" y="18" width="18" height="44"/>');
      s.push('<rect x="' + (left ? x0 : x0 - 6) + '" y="30" width="6" height="20"/>');
      s.push('<circle cx="' + spotX + '" cy="40" r="0.55" fill="' + line + '" stroke="none"/>');
      // 禁区弧：半径 9.15，只画禁区外的一段（y 由 33.1 到 46.9）
      s.push('<path d="M' + edge + ' 33.09 A9.15 9.15 0 0 ' + arcSweep + ' ' + edge + ' 46.91"/>');
      // 角球弧
      s.push('<path d="M' + x0 + ' 1.5 Q' + x0 + ' 0.5 ' + (x0 + dir * 1) + ' 0.5"/>');
      s.push('<path d="M' + x0 + ' 78.5 Q' + x0 + ' 79.5 ' + (x0 + dir * 1) + ' 79.5"/>');
    });
    s.push('</g>');
    return s.join('');
  }

  function create(el, options) {
    if (!el) throw new Error('FCPitchHeat.create 需要一个容器元素');
    var state = {
      points: [],
      radius: 9,
      showPoints: true,
      theme: 'auto',
      maxScale: null,
      dots: [],
      width: 0,
      height: 0
    };
    Object.keys(options || {}).forEach(function (k) { state[k] = options[k]; });

    el.classList.add('fc-pitch');
    el.innerHTML = '<div class="fc-pitch-layers">' +
      '<canvas class="fc-pitch-heat" aria-hidden="true"></canvas>' +
      '<svg class="fc-pitch-lines" viewBox="0 0 120 80" preserveAspectRatio="xMidYMid meet" aria-hidden="true">' + pitchMarkup(isDark(state.theme)) + '</svg>' +
      '</div>' +
      '<div class="fc-pitch-axis" aria-hidden="true"><span>进攻方向</span><i></i></div>';

    var wrap = el.querySelector('.fc-pitch-layers');
    var canvas = el.querySelector('canvas');
    var svg = el.querySelector('svg');
    var ctx = canvas.getContext('2d');

    function syncTheme() {
      var dark = isDark(state.theme);
      svg.innerHTML = pitchMarkup(dark);
      el.dataset.pitchTheme = dark ? 'dark' : 'light';
    }

    function resize() {
      var rect = wrap.getBoundingClientRect();
      if (!rect.width) return;
      var dpr = Math.min(global.devicePixelRatio || 1, 2);
      state.width = rect.width;
      state.height = rect.width * (PITCH.h / PITCH.w);
      canvas.width = Math.round(rect.width * dpr);
      canvas.height = Math.round(state.height * dpr);
      canvas.style.width = '100%';
      canvas.style.height = '100%';
      paint();
    }

    // 把事件点累加成密度场，再映射成热力色
    function paint() {
      if (!state.width) return;
      var w = canvas.width, h = canvas.height;
      ctx.clearRect(0, 0, w, h);
      var pts = state.points;
      if (!pts.length) return;

      var sx = w / PITCH.w, sy = h / PITCH.h;
      var r = Math.max(1, state.radius * sx);

      // 1) 灰度密度场
      ctx.globalCompositeOperation = 'lighter';
      for (var i = 0; i < pts.length; i++) {
        var px = pts[i][0] * sx, py = pts[i][1] * sy;
        if (px < -r || py < -r || px > w + r || py > h + r) continue;
        var grad = ctx.createRadialGradient(px, py, 0, px, py, r);
        grad.addColorStop(0, 'rgba(255,255,255,0.085)');
        grad.addColorStop(0.45, 'rgba(255,255,255,0.045)');
        grad.addColorStop(1, 'rgba(255,255,255,0)');
        ctx.fillStyle = grad;
        ctx.beginPath();
        ctx.arc(px, py, r, 0, Math.PI * 2);
        ctx.fill();
      }
      ctx.globalCompositeOperation = 'source-over';

      var img = ctx.getImageData(0, 0, w, h);
      var data = img.data;

      // 2) 用高分位作为上限，避免个别密集点把整图压暗
      var hist = new Uint32Array(256), total = 0;
      for (var p = 3; p < data.length; p += 4) {
        if (data[p] > 0) { hist[data[p]]++; total++; }
      }
      if (!total) return;
      var target = Math.round(total * 0.985), acc = 0, hi = 255;
      for (var v = 1; v < 256; v++) {
        acc += hist[v];
        if (acc >= target) { hi = v; break; }
      }
      if (state.maxScale) hi = Math.min(hi, state.maxScale * 255);

      // 3) 上色：低密度直接透明，避免整片灰雾
      var FLOOR = 0.075;
      for (var q = 0; q < data.length; q += 4) {
        var a = data[q + 3];
        if (!a) continue;
        var raw = a / hi;
        if (raw > 1) raw = 1;
        if (raw <= FLOOR) { data[q + 3] = 0; continue; }
        var t = (raw - FLOOR) / (1 - FLOOR);
        var c = rampColor(t);
        data[q] = c[0];
        data[q + 1] = c[1];
        data[q + 2] = c[2];
        data[q + 3] = Math.min(255, Math.pow(t, 0.62) * 246);
      }
      ctx.putImageData(img, 0, 0);

      // 4) 事件点
      if (state.showPoints && pts.length <= 400) {
        ctx.globalCompositeOperation = 'source-over';
        var dot = Math.max(1.1, 1.5 * (w / 640));
        ctx.fillStyle = 'rgba(255,255,255,0.72)';
        ctx.strokeStyle = 'rgba(0,0,0,0.32)';
        ctx.lineWidth = dot * 0.55;
        for (var k = 0; k < pts.length; k++) {
          ctx.beginPath();
          ctx.arc(pts[k][0] * sx, pts[k][1] * sy, dot, 0, Math.PI * 2);
          ctx.fill();
          ctx.stroke();
        }
      }
    }

    var ro = global.ResizeObserver ? new ResizeObserver(resize) : null;
    if (ro) ro.observe(wrap);
    global.addEventListener('resize', resize);

    var mq = global.matchMedia ? global.matchMedia('(prefers-color-scheme: dark)') : null;
    var onScheme = function () { syncTheme(); paint(); };
    if (mq && mq.addEventListener) mq.addEventListener('change', onScheme);

    syncTheme();
    resize();

    var watch = new MutationObserver(function (changes) {
      if (!wrap.isConnected) handle.destroy();
      else if (changes.some(function (c) { return c.type === 'attributes'; })) onScheme();
    });
    watch.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
    watch.observe(document.body, { childList: true, subtree: true });
    var handle = {
      setPoints: function (pts) { state.points = pts || []; paint(); },
      setOptions: function (next) {
        var themeChanged = next && next.theme && next.theme !== state.theme;
        Object.keys(next || {}).forEach(function (k) { state[k] = next[k]; });
        if (themeChanged) syncTheme();
        paint();
      },
      coverage: function () {
        // 粗估触达区域占比：把球场切成 24 x 16 格，统计含事件的格子
        var cells = {}, n = 0;
        state.points.forEach(function (pt) {
          var gx = Math.min(23, Math.floor(pt[0] / 5)), gy = Math.min(15, Math.floor(pt[1] / 5));
          var key = gx + ':' + gy;
          if (!cells[key]) { cells[key] = 1; n++; }
        });
        return n / (24 * 16);
      },
      resize: resize,
      destroy: function () {
        watch.disconnect();
        if (ro) ro.disconnect();
        global.removeEventListener('resize', resize);
        if (mq && mq.removeEventListener) mq.removeEventListener('change', onScheme);
        if (el.contains(wrap)) el.innerHTML = '';
      }
    };
    return handle;
  }

  global.FCPitchHeat = { create: create, rampColor: rampColor, PITCH: PITCH };
})(window);
