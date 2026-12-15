/* Club training reports retain the exact edition the coach chose to print or archive. */
(() => {
  'use strict';
  const loads = {低: 'low', 中: 'moderate', 高: 'high'};
  let active;

  function node(tag, className, text) {
    const element = document.createElement(tag);
    if (className) element.className = className;
    if (text != null) element.textContent = text;
    return element;
  }

  const validNumber = value => value === null || Number.isFinite(value);
  const nonempty = text => typeof text === 'string' && text.trim().length > 0;
  function isReport(report, days) {
    return report && nonempty(report.summary) && nonempty(report.tactical_advice)
      && Array.isArray(report.metrics_projection) && report.metrics_projection.every(metric =>
        metric && nonempty(metric.dimension) && validNumber(metric.currentValue) && validNumber(metric.expectedValue))
      && Number.isInteger(days) && days > 0 && Array.isArray(report.weekly_schedule) && report.weekly_schedule.length === days
      && report.weekly_schedule.every((lesson, i) => lesson && lesson.day === '第' + (i + 1) + '天'
        && nonempty(lesson.theme) && nonempty(lesson.content) && Object.hasOwn(loads, lesson.load));
  }

  function render(dialog, report) {
    const content = dialog.querySelector('.coach-report-content');
    content.replaceChildren();
    content.append(node('h3', '', '本期诊断与目标'), node('p', 'coach-report-summary', report.summary));
    const table = node('table', 'coach-report-metrics');
    const head = table.createTHead().insertRow();
    ['技战术维度', '当前基线', '本期目标'].forEach(label => {
      const th = node('th', '', label);
      th.scope = 'col';
      head.append(th);
    });
    const body = table.createTBody();
    const metrics = report.metrics_projection.filter(metric =>
      Number.isFinite(metric.currentValue) && Number.isFinite(metric.expectedValue));
    metrics.forEach(metric => {
      const row = body.insertRow();
      const th = node('th', '', metric.dimension);
      th.scope = 'row';
      row.append(th, node('td', '', metric.currentValue), node('td', '', metric.expectedValue));
    });
    if (metrics.length) content.append(node('h3', '', '专项指标'), table);
    content.append(node('h3', '', '训练安排'));
    const week = node('ol', 'coach-report-week');
    report.weekly_schedule.forEach(lesson => {
      const item = node('li');
      const desc = node('div');
      const load = node('span', 'coach-report-load', lesson.load + '负荷');
      load.dataset.load = loads[lesson.load];
      desc.append(node('strong', '', lesson.theme), node('p', '', lesson.content));
      item.append(node('span', 'coach-report-day', lesson.day), desc, load);
      week.append(item);
    });
    content.append(week, node('h3', '', '战术应用与负荷提示'), node('p', 'coach-report-advice', report.tactical_advice));
  }

  function close() {
    if (active) {
      const {dialog} = active;
      active = null;
      if (dialog.open) dialog.close();
      dialog.remove();
    }
  }

  function open({session, name, direction, request, stillCurrent, onArchived}) {
    close();
    const dialog = node('dialog', 'coach-report');
    dialog.setAttribute('aria-labelledby', 'coach-report-title');
    dialog.innerHTML = '<header class="coach-report-head"><button class="coach-report-dismiss" type="button" aria-label="关闭训练报告">×</button><p class="coach-report-player"></p><h2 id="coach-report-title" tabindex="-1">球员专项训练计划评估报告</h2><p class="coach-report-context"></p></header><article class="coach-report-content"></article><p class="coach-report-status" role="status" aria-live="polite"></p><footer class="coach-report-actions"><button class="quiet-button coach-report-print" type="button">打印 / 导出 PDF 报告</button><button class="primary-button coach-report-archive" type="button">归档至备战方案</button></footer>';
    const status = dialog.querySelector('.coach-report-status');
    const printButton = dialog.querySelector('.coach-report-print');
    const archive = dialog.querySelector('.coach-report-archive');
    const view = {dialog, report: isReport(session.report, session.trainingDays) ? session.report : null, archived: !!session.reportArchived, frozen: false, saving: false};
    const visible = () => active === view && dialog.open && stillCurrent();
    const sync = () => {
      printButton.disabled = !view.report;
      archive.disabled = !view.report || view.archived || view.saving;
      archive.textContent = view.archived ? '已归档至备战方案' : view.saving ? '正在归档…' : '归档至备战方案';
    };
    const announce = (message, loading = false) => {
      status.textContent = message;
      status.classList.toggle('coach-report-pending', loading);
      status.setAttribute('aria-label', loading ? '正在评估专项计划' : message);
    };
    dialog.querySelector('.coach-report-player').textContent = name;
    const date = new Date(session.startedAt);
    const duration = session.trainingDays > 0 ? session.trainingDays + ' 天' : '';
    dialog.querySelector('.coach-report-context').textContent = [direction, duration, Number.isFinite(date.getTime())
      ? new Intl.DateTimeFormat('zh-CN', {dateStyle: 'long'}).format(date) : ''].filter(Boolean).join(' · ');
    dialog.querySelector('.coach-report-dismiss').addEventListener('click', () => dialog.close());
    dialog.addEventListener('close', () => {
      if (active === view) active = null;
      dialog.remove();
    });
    dialog.addEventListener('click', event => {
      if (event.target !== dialog) return;
      const rect = dialog.getBoundingClientRect();
      if (event.clientX < rect.left || event.clientX > rect.right || event.clientY < rect.top || event.clientY > rect.bottom) dialog.close();
    });
    printButton.addEventListener('click', () => {
      if (!visible() || !view.report) return;
      view.frozen = true;
      announce('');
      window.print();
    });
    archive.addEventListener('click', async () => {
      if (!visible() || !view.report || view.saving || view.archived) return;
      view.frozen = true;
      view.saving = true;
      sync();
      announce('');
      try {
        const result = await request('/' + encodeURIComponent(session.id) + '/archive-report', {
          method: 'POST', body: JSON.stringify({report: view.report})
        });
        const saved = result.data;
        if (!saved?.reportArchived || !isReport(saved.report, session.trainingDays)) throw Error('未取得归档记录，请在训练历史中核对。');
        if (stillCurrent()) onArchived(saved);
        if (visible()) {
          view.archived = true;
          view.report = saved.report;
          render(dialog, saved.report);
          announce('已归档，可从该球员的训练记录重新查看。');
        }
      } catch (error) {
        if (visible()) announce('归档未确认。' + (error.message || '请重试。'));
      } finally {
        view.saving = false;
        if (visible()) sync();
      }
    });
    active = view;
    document.body.append(dialog);
    if (view.report) render(dialog, view.report);
    sync();
    dialog.showModal();
    dialog.querySelector('h2').focus();
    if (view.archived && view.report) return;
    announce('', true);
    request('/assistant', {method: 'POST', body: JSON.stringify({playerId: session.playerId, reportSessionId: session.id})})
      .then(({data}) => {
        if (!visible() || view.frozen) return;
        if (data?.sessionId !== session.id || !isReport(data.report, session.trainingDays)) throw Error('报告内容暂不可用');
        view.report = data.report;
        view.archived = !!data.reportArchived;
        render(dialog, data.report);
        sync();
        announce('');
      })
      .catch(() => {
        if (visible() && !view.frozen) announce(view.report
          ? '当前展示依据本次训练记录编制的计划。'
          : '此记录的专项报告暂不可用，可关闭报告查看原训练明细。');
      });
  }

  window.fcCoachReport = {open, close};
})();
