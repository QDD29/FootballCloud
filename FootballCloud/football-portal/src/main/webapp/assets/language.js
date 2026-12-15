// Keep the canonical UI strings in memory so language changes never reset the active workspace.
(() => {
  'use strict';
  const locale = window.fcLocales;
  const selector = document.getElementById('language-mode');
  const storageKey = 'fc-language';
  const originals = new WeakMap();
  const attrs = ['placeholder','title','aria-label','aria-description','alt'];
  const ignore = 'script,style,code,pre,textarea,[translate=no],[contenteditable],.agent-message,.training-coach-message,.chat-markdown,.user-name';
  const han = /[一-鿿]/;
  let language = 'zh-CN';
  try {
    const saved = localStorage.getItem(storageKey);
    if (saved === 'en' || saved === 'zh-TW') language = saved;
  } catch (_) { /* Browser storage is optional. */ }

  function english(text) {
    const exact = locale.en[text];
    if (exact) return exact;
    const source = text
      .replace(/^第(\d+)天$/, 'Day $1')
      .replace(/最近\s*(\d+)\s*场出场分钟（按轮次）/g,'Minutes played in the last $1 matches')
      .replace(/近 8 场场均 ＜ ([\d.]+) 分钟时，负荷突增不参与评分/g,'Workload spikes are excluded below an eight-match average of $1 minutes')
      .replace(/(\d+) 场 · (\d+) 胜 · (\d+) 平 · (\d+) 负 · (\d+) 失球/g,'Played $1 · W $2 · D $3 · L $4 · GA $5')
      .replace(/(\d+) 名 ·/g,'$1 players ·')
      .replace(/(\d+) 名球员/g,'$1 players')
      .replace(/近\s*(\d+)\s*场场均/g,'$1-match avg.').replace(/近\s*(\d+)\s*场分钟/g,'Minutes in last $1')
      .replace(/近\s*(\d+)\s*场(?!负荷)/g,'Last $1').replace(/轮截面/g,'轮')
      .replace(/第\s*(\d+)\s*\/\s*(\d+)\s*页/g,'Page $1 / $2')
      .replace(/足球云 Football Cloud/g, 'Football Cloud')
      .replace(/FC\s*26\s*能力(档案)?/g, 'FC 26 ratings')
      .replace(/(助教|交易)\s*Agent/g, (_,name) => name === '交易' ? 'Transfer Assistant' : 'Assistant Coach')
      .replace(/第\s*(\d+)\s*轮/g,'Gameweek $1').replace(/第\s*(\d+)\s*页/g,'Page $1')
      .replace(/第\s*(\d+)\s*名/g,'#$1').replace(/(\d+)\s*人/g,'$1 players')
      .replace(/(\d+)\s*场场均/g,'$1-match avg.').replace(/(\d+)\s*分钟/g,'$1 min')
      .replace(/(\d+)\s*天/g,(_,days)=>days + (days === '1' ? ' day' : ' days'))
      .replace(/(\d+)\s*球/g,'$1 goals')
      .replace(/(\d+)年(\d+)月/g,'$1/$2');
    return source.replace(/[一-鿿]+(?:[，。：、；？“”！][一-鿿]+)*/g, phrase => {
      if (locale.en[phrase]) return ' '+locale.en[phrase]+' ';
      return phrase.replace(/[一-鿿]+/g, word => locale.en[word] ? ' '+locale.en[word]+' ' : word);
    }).replace(/[，、]/g,', ').replace(/。/g,'. ').replace(/：/g,': ').replace(/；/g,'. ')
      .replace(/？/g,'? ').replace(/！/g,'! ').replace(/（/g,' (').replace(/）/g,')')
      .replace(/ +([.,:!?])/g,'$1').replace(/ {2,}/g,' ').trim();
  }
  function translate(value) {
    if (language === 'zh-CN' || !value || !han.test(value)) return value;
    const key = value.trim();
    const result = language === 'en' ? english(key) : locale[language][key] ||
      key.replace(/[一-鿿]+/g, word => locale[language][word] || word.replace(/[一-鿿]/g, ch => locale[language][ch] || ch));
    return value.replace(key, () => result);
  }

  function update(node, attr) {
    const value = attr ? node.getAttribute(attr) : node.data;
    if (!value) return;
    const entry = originals.get(node)?.[attr];
    const source = entry && entry.rendered === value ? entry.source : value;
    if (source === value && !han.test(source)) return;
    const rendered = translate(source);
    if (rendered === value) return;
    if (!originals.has(node)) originals.set(node, {});
    originals.get(node)[attr] = {source,rendered};
    if (attr) node.setAttribute(attr,rendered);
    else node.data = rendered;
  }
  function scan(node) {
    if (node.nodeType === 3) { update(node,''); return; }
    if (node.nodeType !== 1) return;
    // Translate the speaker label while keeping the conversation itself intact.
    if (node.matches('.agent-message,.training-coach-message')) {
      const label = node.querySelector(':scope > small, :scope > .training-coach-speaker > span');
      if (label) scan(label);
      return;
    }
    if (node.matches(ignore)) return;
    if (node.tagName === 'OPTION' && !node.hasAttribute('value')) node.value = node.textContent;
    for (const attr of attrs) if (node.hasAttribute(attr)) update(node,attr);
    for (const child of node.childNodes) scan(child);
  }
  const observer = new MutationObserver(records => {
    const changed = new Set();
    for (const r of records) {
      if (!r.target.isConnected || (r.target.parentElement?.closest(ignore))) continue;
      if (r.type === 'childList') {
        if (!r.target.matches?.(ignore)) for (const child of r.addedNodes) changed.add(child);
      } else if (r.type === 'attributes') update(r.target,r.attributeName);
      else changed.add(r.target);
    }
    for (const node of changed) if (node.isConnected && !changed.has(node.parentNode)) scan(node);
  });
  function apply() {
    observer.disconnect();
    document.documentElement.lang = language;
    selector.value = language;
    scan(document.querySelector('title'));
    scan(document.body);
    if (language !== 'zh-CN') observer.observe(document.body,{subtree:true,childList:true,characterData:true,attributeFilter:attrs});
    window.dispatchEvent(new CustomEvent('fc:language',{detail:{language}}));
  }
  selector.addEventListener('change', () => {
    language = selector.value;
    try { localStorage.setItem(storageKey,language); } catch (_) {}
    apply();
  });
  function sourceText(node) {
    const saved = originals.get(node.firstChild)?.[''];
    return saved?.rendered === node.textContent ? saved.source : node.textContent;
  }
  window.fcLanguage = {translate, sourceText, get current(){return language;}};
  apply();
})();
