/* 共享脚本：导航渲染 + API 助手 + UI 工具（所有运营页复用） */

const OPS_NAV = {
  // 原有配置页面（不改动，原样保留）
  config: [
    { href: '/index.html',            label: '🏠 首页' },
    { href: '/scene-config.html',     label: '📋 场景配置' },
    { href: '/custom-strategy.html',  label: '🧩 自定义策略' },
    { href: '/scene-compare.html',    label: '🔍 场景对比' },
    { href: '/aisle-dock-config.html',label: '🎯 接驳位配置' },
    { href: '/plc-config.html',       label: '🔌 PLC配置' },
    { href: '/io-monitor.html',       label: '📡 IO监控' },
  ],
  // 新增运营页面
  ops: [
    { href: '/monitor.html',    label: '📡 任务监控' },
    { href: '/locations.html',  label: '🗺️ 库位管理' },
    { href: '/dispatch.html',   label: '📥 任务下发' },
    { href: '/history.html',    label: '🕓 任务历史' },
    { href: '/orderpool.html',  label: '📦 蓄单池' },
    { href: '/control.html',    label: '⚙️ 控制面板' },
    { href: '/apilog.html',     label: '🔗 接口日志' },
    { href: '/callback.html',   label: '↩️ 回调记录' },
  ]
};

function renderHeader(active, mode) {
  const el = document.getElementById('app-header');
  if (!el) return;
  const isOps = mode !== 'config';           // 业务页：home 指向 ops.html
  const home = isOps ? '/ops.html' : '/index.html';
  let html = '<div class="header-left">'
    + '<a href="' + home + '" class="logo" title="业务控制台首页">S</a>'
    + '<h1>调度控制台</h1></div><div class="header-right">';

  function link(item) {
    const cls = item.href === active ? 'nav-link active' : 'nav-link';
    return '<a class="' + cls + '" href="' + item.href + '">' + item.label + '</a>';
  }
  if (isOps) {
    // 业务页：仅展示运营/运行监控导航，不展示配置页导航
    OPS_NAV.ops.forEach(i => html += link(i));
    html += '<span class="nav-sep"></span>';
    html += '<a class="nav-link" href="/index.html" title="返回配置首页">⚙️ 配置首页</a>';
  } else {
    // 配置页：仅展示配置页导航 + 单一业务入口
    OPS_NAV.config.forEach(i => html += link(i));
    html += '<span class="nav-sep"></span>';
    html += '<a class="nav-link" href="/ops.html" title="进入业务控制台">📊 运行监控</a>';
  }
  html += '</div>';
  el.outerHTML = '<header class="header">' + html + '</header>';
}

/* ===== 差异刷新 + 淡入（消除轮询闪烁） ===== */
function smoothRender(el, html, opts) {
  opts = opts || {};
  // 首次且配置了骨架：先显示骨架占位，避免白屏
  if (opts.skeleton && el.dataset.loaded !== '1') {
    el.innerHTML = opts.skeleton;
  }
  if (el.dataset.lastHtml === html) return;   // 数据未变 → 完全不动，不闪
  el.dataset.lastHtml = html;
  el.innerHTML = html;
  el.dataset.loaded = '1';
  if (opts.enter) {                            // 查询 / 首屏：行 stagger 入场
    if (el.tagName === 'TBODY') { el.classList.remove('enter'); void el.offsetWidth; el.classList.add('enter'); }
  }
  el.classList.remove('flash'); void el.offsetWidth; el.classList.add('flash');
}

function skeletonRows(cols, rows) {
  rows = rows || 8;
  let h = '';
  for (let i = 0; i < rows; i++) {
    h += '<tr>' + Array(cols).fill('<td><span class="skeleton sk-row" style="display:block"></span></td>').join('') + '</tr>';
  }
  return h;
}

/* 顶部细进度条（视觉提示刷新中） */
function topbarPulse() {
  let b = document.querySelector('.topbar');
  if (!b) { b = document.createElement('div'); b.className = 'topbar'; document.body.appendChild(b); }
  b.classList.remove('on'); void b.offsetWidth; b.classList.add('on');
}

/* ===== API 助手 ===== */
async function apiGet(path) {
  const r = await fetch(path, { headers: { 'Accept': 'application/json' } });
  if (!r.ok) throw new Error('HTTP ' + r.status);
  return await r.json();
}
async function apiPost(path, body) {
  const r = await fetch(path, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(body || {})
  });
  const text = await r.text();
  return text ? JSON.parse(text) : {};
}

/* ===== UI 工具 ===== */
function toast(msg, kind) {
  let t = document.querySelector('.toast');
  if (!t) { t = document.createElement('div'); t.className = 'toast'; document.body.appendChild(t); }
  t.className = 'toast ' + (kind || '');
  t.textContent = msg;
  requestAnimationFrame(() => t.classList.add('show'));
  setTimeout(() => t.classList.remove('show'), 2600);
}

function pad(n) { return n < 10 ? '0' + n : '' + n; }
function fmtTime(v) {
  if (!v) return '-';
  // 兼容后端 LocalDateTime(JSON 数组) 与字符串
  if (Array.isArray(v)) {
    const [y, m, d, hh, mm, ss] = v;
    return y + '-' + pad(m) + '-' + pad(d) + ' ' + pad(hh || 0) + ':' + pad(mm || 0) + ':' + pad(ss || 0);
  }
  const s = String(v).replace('T', ' ');
  return s.length > 19 ? s.substring(0, 19) : s;
}

const STATUS_BADGE = {
  // 步骤 / 任务状态
  PENDING:   ['b-gray',   '待执行'],
  EXECUTING: ['b-blue',   '执行中'],
  DONE:      ['b-green',  '已完成'],
  FAILED:    ['b-red',    '失败'],
  CANCELLED: ['b-amber',  '已取消'],
  CREATED:   ['b-gray',   '已创建'],
  // 蓄单池订单状态
  POOLING:       ['b-gray',  '蓄单中'],
  ORCHESTRATING: ['b-blue',  '编排中'],
  ORCHESTRATED:  ['b-green', '已编排'],
  // WMS 回调状态
  SENDING:  ['b-gray',  '发送中'],
  PENDING:  ['b-amber', '待重试'],
  SUCCESS:  ['b-green', '成功'],
  ABANDONED:['b-red',   '已放弃'],
};
function badge(status) {
  const b = STATUS_BADGE[status];
  if (!b) return '<span class="badge b-gray">' + (status || '-') + '</span>';
  return '<span class="badge ' + b[0] + '">' + b[1] + '</span>';
}
function stepTypeBadge(t) {
  if (t === 'LATENT') return '<span class="badge b-purple">潜伏</span>';
  if (t === 'CARRY')   return '<span class="badge b-blue">搬运</span>';
  return '<span class="badge b-gray">' + (t || '-') + '</span>';
}
function esc(s) {
  return String(s == null ? '' : s).replace(/[&<>"]/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;'}[c]));
}
