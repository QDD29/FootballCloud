/* Coaching vocabulary is applied only to display values. Identifiers in requests stay intact. */
(() => {
  'use strict';
  const clubs = [
    ['阿森纳','Arsenal'], ['阿斯顿维拉','Aston Villa','Villa'], ['伯恩茅斯','Bournemouth','AFC Bournemouth'],
    ['布伦特福德','Brentford'], ['布莱顿','Brighton','Brighton & Hove Albion','Brighton and Hove Albion'],
    ['伯恩利','Burnley'], ['切尔西','Chelsea'], ['水晶宫','Crystal Palace','Palace'], ['埃弗顿','Everton'],
    ['富勒姆','Fulham'], ['利兹联','Leeds','Leeds United'], ['利物浦','Liverpool'],
    ['曼城','Manchester City','Man City'], ['曼联','Manchester United','Manchester Utd','Man Utd','Man United'],
    ['纽卡斯尔联','Newcastle','Newcastle United'], ['诺丁汉森林','Nottingham Forest',"Nott'm Forest",'Nottm Forest','Forest'],
    ['桑德兰','Sunderland'], ['热刺','Tottenham Hotspur','Tottenham','Spurs'],
    ['西汉姆联','West Ham','West Ham United'], ['狼队','Wolves','Wolverhampton','Wolverhampton Wanderers'],
    ['莱斯特城','Leicester','Leicester City'], ['南安普敦','Southampton'], ['伊普斯维奇','Ipswich','Ipswich Town'],
    ['皇家马德里','Real Madrid'], ['巴塞罗那','FC Barcelona','Barcelona'], ['马德里竞技','Atlético Madrid','Atletico Madrid','Atlético de Madrid'],
    ['皇家社会','Real Sociedad'], ['塞维利亚','Sevilla'], ['毕尔巴鄂竞技','Athletic Club','Athletic Bilbao'],
    ['拜仁慕尼黑','Bayern München','Bayern Munich','FC Bayern München'], ['多特蒙德','Borussia Dortmund','Dortmund'],
    ['勒沃库森','Bayer Leverkusen','Bayer 04 Leverkusen'], ['莱比锡','RB Leipzig'], ['法兰克福','Eintracht Frankfurt'],
    ['尤文图斯','Juventus'], ['国际米兰','Inter','Inter Milan','Internazionale'], ['AC米兰','AC Milan','Milan'],
    ['那不勒斯','Napoli'], ['罗马','AS Roma','Roma'], ['亚特兰大','Atalanta'],
    ['巴黎圣日耳曼','Paris Saint-Germain','Paris SG','PSG'], ['马赛','Marseille','Olympique de Marseille'],
    ['里昂','Lyon','Olympique Lyonnais'], ['摩纳哥','AS Monaco','Monaco'], ['本菲卡','Benfica','SL Benfica'],
    ['波尔图','FC Porto','Porto'], ['葡萄牙体育','Sporting CP'], ['阿贾克斯','Ajax'], ['埃因霍温','PSV','PSV Eindhoven']
  ];
  const normalize = value => String(value).normalize('NFKD').replace(/[\u0300-\u036f]/g,'').toLowerCase().replace(/[._'’\-]/g,' ').replace(/\s+/g,' ').trim();
  const clubByName = new Map();
  clubs.forEach(([name,...aliases]) => aliases.forEach(alias => clubByName.set(normalize(alias),name)));
  function team(value) {
    if (value == null || value === '') return '—';
    const key = normalize(value);
    return clubByName.get(key) || clubByName.get(key.replace(/ fc$/,'')) || String(value);
  }
  const positions = {GK:'门将',GKP:'门将',GOALKEEPER:'门将',DEF:'后卫',DEFENDER:'后卫',MID:'中场',MIDFIELDER:'中场',FWD:'前锋',FORWARD:'前锋',
    CB:'中后卫',LB:'左后卫',RB:'右后卫',LWB:'左翼卫',RWB:'右翼卫',CM:'中前卫',CDM:'后腰',CAM:'前腰',LM:'左边前卫',RM:'右边前卫',LW:'左边锋',RW:'右边锋',ST:'中锋',CF:'影锋',UNKNOWN:'位置待确认'};
  function position(value) {
    if (value == null || value === '') return '—';
    return String(value).split(/\s*[,/|;]\s*/).map(part => positions[part.trim().toUpperCase()] || part).join(' / ');
  }
  function source(value) {
    const key = String(value || '').toLowerCase();
    if (key === 'fpl_r2' || key === 'fpl') return '逐场统计';
    if (/^pl(?:_r[34])?$/.test(key)) return '英超归档';
    if (/^(game|fc26|fc_.*)$/.test(key)) return '能力快照';
    return value || '来源待核对';
  }
  function text(value) {
    if (value == null) return '';
    return String(value).replace(/现实\s*\/\s*fc\b/gi,'赛季与能力档案')
      .replace(/fc\s*26\s*(?:球员|资料|属性|能力|快照)?/gi,'能力档案').replace(/fc\s+(\d{1,3})\b/gi,'综合战力 $1')
      .replace(/fc\s*(能力|属性)/gi,'技战术$1').replace(/fc\s*快照/gi,'能力快照')
      .replace(/fpl(?:_r2)?\s*预期进球(?:\s*\(xG\))?/gi,'预期进球 (xG)')
      .replace(/fpl(?:_r2)?\s*预期助攻(?:\s*\(xA\))?/gi,'预期助攻 (xA)')
      .replace(/fpl(?:_r2)?/gi,'逐场统计').replace(/pl_r[34]/gi,'英超归档')
      .replace(/继续存档/g,'备战方案').replace(/存档/g,'备战方案').replace(/模拟市场/g,'引援评估')
      .replace(/交易\s*agent|交易助手/gi,'AI 战术助教').replace(/未纳入图表/g,'筛选外球员');
  }
  function metric(code,label) {
    const known = {expectedGoals:'预期进球 (xG)',expectedAssists:'预期助攻 (xA)',overallrating:'综合战力',gkreflexes:'门将反应'};
    return known[code] || text(label || code);
  }

  function pager(container,current,count,go) {
    container.replaceChildren();
    const pages = [...new Set([1,current-1,current,current+1,count])].filter(n => n>=1 && n<=count).sort((a,b)=>a-b);
    let previous = 0;
    for (const page of pages) {
      if (previous && page-previous>1) {
        const gap=document.createElement('span');
        gap.textContent='…'; gap.setAttribute('aria-hidden','true'); container.append(gap);
      }
      const button=document.createElement('button');
      button.type='button'; button.className='coach-page-pill'; button.textContent=String(page);
      button.setAttribute('aria-label','第 '+page+' 页');
      if (page===current) { button.setAttribute('aria-current','page'); button.disabled=true; }
      button.addEventListener('click',()=>go(page)); container.append(button); previous=page;
    }
  }
  window.fcCoachFormatter = Object.freeze({team,position,text,source,metric,pager});
})();
