// Club records stay outside the personal lineups and transfer workspace.
(() => {
  'use strict';
  const app = window.fcApp;
  const base = '/me/clubs';
  const read = async path => (await app.request(base + path)).data;
  const post = async (path, body) => (await app.request(base + path, {
    method: 'POST', body: JSON.stringify(body)
  })).data;
  let selected = '', dialog;
  function node(tag, text, cls) {
    const el = document.createElement(tag);
    if (text != null) el.textContent = text;
    if (cls) el.className = cls;
    return el;
  }
  function literal(tag, text, cls) {
    const el = node(tag, text, cls);
    el.translate = false;
    return el;
  }
  function action(text, handler, cls = 'quiet-button') {
    const el = node('button', text, cls);
    el.type = 'button';
    el.addEventListener('click', handler);
    return el;
  }
  function picker(list) {
    const select = node('select');
    select.setAttribute('aria-label', '选择俱乐部');
    for (const club of list) {
      const opt = literal('option', club.name);
      opt.value = club.id;
      select.append(opt);
    }
    if (list.some(c => c.id === selected)) select.value = selected;
    return select;
  }
  const message = error => error.message || '操作失败，请重试';
  const role = owner => owner ? '俱乐部经理' : '球探';
  const states = {PENDING:'待审核', ACCEPTED:'已采纳', REJECTED:'已驳回'};

  function mount(host) {
    const area = node('div', null, 'club-body');
    const controls = node('div', null, 'club-line club-toolbar');
    const status = node('div', null, 'club-status');
    status.setAttribute('role', 'status');
    const content = node('div', null, 'club-grid');
    area.append(controls, status, content);
    host.append(area);
    let visible = false, serial = 0;
    const current = seq => visible && seq === serial;

    async function refresh() {
      const seq = ++serial;
      controls.replaceChildren(node('h2','我的俱乐部'));
      content.replaceChildren();
      status.textContent = '读取中…';
      try {
        const list = await read('');
        if (!current(seq)) return;
        status.textContent = '';
        if (list.length) {
          const select = picker(list);
          selected = select.value;
          select.addEventListener('change', () => { selected = select.value; refresh(); });
          controls.append(select);
        } else selected = '';
        controls.append(action('刷新', refresh), action('创建俱乐部', async () => {
          const name = await app.prompt('俱乐部名称');
          if (name === null || !current(seq)) return;
          if (!name.trim() || name.trim().length > 80) {
            status.textContent = '请输入不超过80个字符的俱乐部名称';
            return;
          }
          await change(seq, '', {name:name.trim()});
        }, 'primary-button'));
        if (!selected) {
          status.textContent = '创建俱乐部，或请经理用你的用户名添加你。';
          return;
        }
        const data = await read('/' + selected);
        if (!current(seq)) return;
        controls.querySelector('select').after(node('span',role(data.owner),'club-role'));
        content.append(recommendations(data,seq), members(data,seq));
      } catch (e) {
        if (!current(seq)) return;
        status.textContent = message(e);
        if (!controls.querySelector('button')) controls.append(action('刷新',refresh));
      }
    }

    async function change(seq,path,body) {
      if (!current(seq)) return;
      const writing = ++serial;
      area.inert = true;
      try {
        const result = await post(path,body);
        if (current(writing) && !path) selected = result.id;
        if (current(writing)) await refresh();
      } catch (e) {
        if (!current(writing)) return;
        await refresh();
        if (visible && serial === writing + 1) status.textContent = message(e);
      } finally { area.inert = false; }
    }

    function members(data,seq) {
      const box = node('section', null, 'club-block');
      box.append(node('h3','俱乐部成员'));
      const path = '/' + data.club.id + '/members';
      if (data.owner) {
        const form = node('form', null, 'club-line');
        const input = node('input');
        input.placeholder = '注册用户名';
        input.setAttribute('aria-label',input.placeholder);
        input.required = true;
        input.maxLength = 64;
        const add = node('button','添加球探','primary-button');
        add.type = 'submit';
        form.append(input, add);
        form.addEventListener('submit', e => {
          e.preventDefault();
          if (input.value.trim()) change(seq,path,{username:input.value.trim(),active:true});
        });
        box.append(form);
      }
      for (const m of data.members) {
        const row = node('div',null,'club-line club-row');
        row.append(literal('strong',m.username),node('span',role(m.role==='OWNER'),'muted'));
        if (data.owner && m.role==='MEMBER') {
          row.append(action('移除',async () => {
            if (await app.confirm('确定将这名球探移出俱乐部吗？'))
              change(seq,path,{username:m.username,active:false,expectedVersion:m.version});
          }));
        }
        box.append(row);
      }
      return box;
    }

    function recommendations(data,seq) {
      const box = node('section',null,'club-block');
      box.append(node('h3','引援推荐'));
      if (!data.recommendations.length) box.append(node('p','在球员档案中选择“推荐至俱乐部”即可提交推荐。','muted'));
      for (const r of data.recommendations) {
        const row = node('article',null,'club-row');
        const head = node('div',null,'club-line');
        const name = action(r.playerName, () => window.fcPlayerProfiles.open({
          id:r.playerId,sources:{releaseId:r.releaseId}
        }), 'quiet-button');
        name.translate = false;
        head.append(name,node('span',r.sourceType==='GAME'?'FC 26':'现实赛季','muted'),
          node('strong',states[r.status],'club-state '+r.status));
        const info = node('div',null,'club-line muted');
        info.append(node('span','推荐人'),literal('span',r.recommender),node('time',new Date(r.createdAt).toLocaleString()));
        row.append(head,literal('p',r.reason),info);
        if (data.owner && r.status==='PENDING') {
          const review = status => change(seq,'/'+data.club.id+'/review',{id:r.id,status});
          info.append(action('采纳',()=>review('ACCEPTED'),'primary-button'),action('驳回',()=>review('REJECTED')));
        }
        if (data.owner && r.status==='ACCEPTED') {
          info.append(action('前往引援',()=>recruit(r),'primary-button club-recruit'));
        }
        box.append(row);
      }
      return box;
    }

    function setVisible(value) {
      visible = value;
      serial++;
      controls.replaceChildren();
      content.replaceChildren();
      status.textContent = '';
      if (visible) refresh();
    }
    window.addEventListener('fc:session', () => {
      selected = '';
      dialog?.close();
      setVisible(visible && !host.hidden && !!app.getSession().user);
    });
    return {setVisible};
  }

  function playerDialog(heading,name) {
    const modal = dialog = node('dialog',null,'club-dialog');
    const title = node('h2',heading);
    title.id = 'club-dialog-title';
    modal.setAttribute('aria-labelledby',title.id);
    const form = node('form'), note = node('div','读取中…','club-status');
    note.setAttribute('role','status');
    const actions = node('div',null,'club-line');
    actions.append(action('取消',()=>modal.close()));
    form.append(title,literal('strong',name),note,actions);
    modal.append(form);
    modal.addEventListener('close',()=>modal.remove(),{once:true});
    document.body.append(modal);
    modal.showModal();
    return {modal,form,note,actions};
  }

  async function recruit(player) {
    if (dialog?.open) return;
    const {modal,form,note,actions} = playerDialog('前往引援',player.playerName);
    try {
      const response = await app.request('/me/lineup-saves');
      if (!modal.open) return;
      const saves = response.data.filter(s=>s.saveManaged && s.contextId && s.actingClub && !s.archived);
      if (!saves.length) {
        note.textContent = '请先在“我的空间”创建阵容，或为已有阵容启用独立存档。';
        actions.append(action('返回我的空间',()=>app.navigate('personal','workspace'),'primary-button'));
        return;
      }
      const label = node('label','选择个人存档'), select = node('select');
      saves.sort((x,y)=>Number(y.sourceType===player.sourceType)-Number(x.sourceType===player.sourceType));
      for (const save of saves) {
        const source = save.sourceType==='GAME' ? 'FC 26' : window.fcLanguage.translate('现实赛季');
        const caption = [save.name,save.teamName,source].filter(Boolean).join(' · ');
        const opt = literal('option',caption);
        opt.value = save.id;
        select.append(opt);
      }
      label.append(select);
      note.before(label);
      note.textContent = '';
      const enter = node('button','进入引援决策室','primary-button');
      enter.type = 'submit';
      actions.append(enter);
      form.addEventListener('submit',e=>{
        e.preventDefault();
        if (!modal.open || !select.value) return;
        modal.close();
        app.navigate('simulation','market');
        window.dispatchEvent(new CustomEvent('fc:open-trade-lineup',{detail:{
          lineupId:select.value, recommendation:{playerId:player.playerId,sourceType:player.sourceType}
        }}));
      });
      select.focus();
    } catch (e) { note.textContent = message(e); }
  }

  async function recommend(player,sources) {
    if (dialog?.open) return;
    const {modal,form,note,actions} = playerDialog('推荐至俱乐部',player.name);
    try {
      const list = await read('');
      if (!modal.open) return;
      if (!list.length) {
        note.textContent = '请先在“我的空间”中创建或加入俱乐部。';
        return;
      }
      const select = picker(list);
      const reason = node('textarea');
      reason.required = true;
      reason.maxLength = 500;
      reason.rows = 4;
      const target = node('label','目标俱乐部'), label = node('label','推荐理由');
      target.append(select);
      label.append(reason);
      note.before(target,label);
      note.textContent = '';
      const send = node('button','确认推荐','primary-button');
      send.type = 'submit';
      actions.append(send);
      form.addEventListener('submit',async e => {
        e.preventDefault();
        if (send.disabled) return;
        if (!reason.value.trim()) { note.textContent = '请填写推荐理由'; return; }
        send.disabled = true;
        const id = select.value;
        try {
          await post('/'+id+'/recommendations?releaseId='+encodeURIComponent(sources.releaseId),{
            playerId:player.realPlayerId || player.gamePlayerId,
            sourceType:player.realPlayerId?'REAL':'GAME',reason:reason.value.trim()
          });
          if (!modal.open) return;
          selected = id;
          modal.close();
          app.notify('已提交俱乐部推荐',false);
        } catch (error) {
          note.textContent = message(error);
          send.disabled = false;
        }
      });
    } catch (e) { note.textContent = message(e); }
  }
  window.addEventListener('fc:navigate',()=>dialog?.close());
  window.fcClubs = {mount,recommend};
})();
