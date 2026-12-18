// 专注小宠 · 可交互原型（三主题：quiet / cassette / moss）
// 纯原生 JS，无构建、无依赖、零网络请求；localStorage 键 focuspet.ui.v3。
(function () {
  'use strict';

  var STORAGE_KEY = 'focuspet.ui.v3';
  var params = new URLSearchParams(location.search);
  var PREVIEW = params.has('preview');
  var TEST_MODE = params.has('test');
  var THEMES = ['quiet', 'cassette', 'moss', 'glass'];
  var THEME_ALIAS = { '1': 'quiet', quiet: 'quiet', '6': 'cassette', cassette: 'cassette', '7': 'moss', moss: 'moss', glass: 'glass' };
  var THEME_META = { quiet: '#F7F6F2', cassette: '#C9C2B2', moss: '#F1F2EA', glass: '#e7ebe3' };
  var MODE_LABEL = { focus: '专注', short: '短休', long: '长休' };
  var WEEK_CN = ['日', '一', '二', '三', '四', '五', '六'];

  // ---------- 元素 ----------
  var device = document.getElementById('device');
  var els = {
    todayDate: document.getElementById('today-date'),
    levelChip: document.getElementById('level-chip'),
    levelText: document.getElementById('level-text'),
    hudTime: document.getElementById('hud-time'),
    hudMode: document.getElementById('hud-mode'),
    toast: document.getElementById('toast'),
    pages: {
      onboarding: document.getElementById('page-onboarding'),
      focus: document.getElementById('page-focus'),
      stats: document.getElementById('page-stats'),
      settings: document.getElementById('page-settings')
    },
    btnOnboardStart: document.getElementById('btn-onboard-start'),
    focusDateLabel: document.getElementById('focus-date-label'),
    focusStateLabel: document.getElementById('focus-state-label'),
    petBubble: document.getElementById('pet-bubble'),
    petPixel: document.getElementById('pet-pixel'),
    petMoss: document.getElementById('pet-moss'),
    petQuiet: document.getElementById('pet-quiet'),
    quietFaces: Array.prototype.slice.call(document.querySelectorAll('[data-face]')),
    timer: document.getElementById('timer'),
    modeLabel: document.getElementById('mode-label'),
    progressBar: document.getElementById('progress-bar'),
    vineGrow: document.getElementById('vine-grow'),
    modeTabs: Array.prototype.slice.call(document.querySelectorAll('.mode-tab')),
    mainBtn: document.getElementById('btn-main'),
    abandonBtn: document.getElementById('btn-abandon'),
    focusActions: document.querySelector('.focus-actions'),
    roundHint: document.getElementById('round-hint'),
    statsLevel: document.getElementById('stats-level'),
    statTodayCount: document.getElementById('stat-today-count'),
    statTodayMin: document.getElementById('stat-today-min'),
    statStreak: document.getElementById('stat-streak'),
    petSummaryState: document.getElementById('pet-summary-state'),
    statMood: document.getElementById('stat-mood'),
    statExp: document.getElementById('stat-exp'),
    moodFill: document.getElementById('mood-fill'),
    expFill: document.getElementById('exp-fill'),
    moodBar: document.querySelector('.mood-bar'),
    expBar: document.querySelector('.exp-bar'),
    weekChart: document.getElementById('week-chart'),
    weekTotal: document.getElementById('week-total'),
    recordList: document.getElementById('record-list'),
    recordsEmpty: document.getElementById('records-empty'),
    recordsCount: document.getElementById('records-count'),
    btnEmptyFocus: document.getElementById('btn-empty-focus'),
    inputFocusMin: document.getElementById('input-focus-min'),
    inputShortMin: document.getElementById('input-short-min'),
    inputLongMin: document.getElementById('input-long-min'),
    errFocusMin: document.getElementById('err-focus-min'),
    errShortMin: document.getElementById('err-short-min'),
    errLongMin: document.getElementById('err-long-min'),
    toggleSound: document.getElementById('toggle-sound'),
    toggleVibrate: document.getElementById('toggle-vibrate'),
    toggleNotify: document.getElementById('toggle-notify'),
    btnExport: document.getElementById('btn-export'),
    btnImport: document.getElementById('btn-import'),
    importFile: document.getElementById('import-file'),
    importFeedback: document.getElementById('import-feedback'),
    btnClear: document.getElementById('btn-clear'),
    navBtns: Array.prototype.slice.call(document.querySelectorAll('.nav-btn')),
    doneOverlay: document.getElementById('done-overlay'),
    abandonOverlay: document.getElementById('abandon-overlay'),
    clearOverlay: document.getElementById('clear-overlay'),
    doneSub: document.getElementById('done-sub'),
    doneRoundHint: document.getElementById('done-round-hint'),
    btnShortBreak: document.getElementById('btn-short-break'),
    btnLongBreak: document.getElementById('btn-long-break'),
    btnNoBreak: document.getElementById('btn-no-break'),
    btnAbandonYes: document.getElementById('btn-abandon-yes'),
    btnAbandonNo: document.getElementById('btn-abandon-no'),
    btnClearYes: document.getElementById('btn-clear-yes'),
    btnClearNo: document.getElementById('btn-clear-no'),
    themeBtns: Array.prototype.slice.call(document.querySelectorAll('[data-set-theme]')),
    sideSeed: document.getElementById('side-seed'),
    sideReset: document.getElementById('side-reset')
  };

  // ---------- 工具 ----------
  function pad2(n) { return String(n).padStart(2, '0'); }
  function clamp(n, lo, hi) { return Math.min(hi, Math.max(lo, n)); }
  function isInt(n) { return typeof n === 'number' && isFinite(n) && Math.floor(n) === n; }
  function now() { return Date.now() + testOffset; }
  var testOffset = 0;

  function dateKey(ts) {
    var d = new Date(ts);
    return d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate());
  }
  function parseDateKey(key) {
    var p = String(key).split('-').map(Number);
    return new Date(p[0], p[1] - 1, p[2]);
  }
  function daysBetween(fromKey, toKey) {
    var a = parseDateKey(fromKey), b = parseDateKey(toKey);
    return Math.round((b.getTime() - a.getTime()) / 86400000);
  }
  function fmtClock(ms) {
    var total = Math.max(0, Math.ceil(ms / 1000));
    var m = Math.floor(total / 60);
    var s = total % 60;
    return String(m).padStart(2, '0') + ':' + pad2(s);
  }
  function fmtDate(ts) {
    var d = new Date(ts);
    return (d.getMonth() + 1) + '月' + d.getDate() + '日 · 周' + WEEK_CN[d.getDay()];
  }
  function fmtDateTime(ts) {
    var d = new Date(ts);
    return (d.getMonth() + 1) + '/' + d.getDate() + ' ' + pad2(d.getHours()) + ':' + pad2(d.getMinutes());
  }
  function fmtFullTime(ts) {
    var d = new Date(ts);
    return d.getFullYear() + '-' + pad2(d.getMonth() + 1) + '-' + pad2(d.getDate()) + ' ' + pad2(d.getHours()) + ':' + pad2(d.getMinutes()) + ':' + pad2(d.getSeconds());
  }
  function levelOf(exp) { return Math.floor(exp / 100) + 1; }

  // ---------- 状态 ----------
  function defaultState() {
    return {
      version: 3,
      onboardingDone: false,
      pet: { exp: 0, mood: 70, streak: 0, lastCheckinDate: null },
      settings: { focusMin: 25, shortBreakMin: 5, longBreakMin: 15, soundOn: true, vibrateOn: true, notifyOn: true, theme: 'moss' },
      records: [],
      active: null,
      roundCount: 0,
      wilting: false
    };
  }

  function normalizeRecord(r) {
    if (!r || typeof r !== 'object') return null;
    if (r.type !== 'focus') return null;
    if (!isInt(r.plannedMin) || r.plannedMin < 1 || r.plannedMin > 120) return null;
    if (typeof r.startAt !== 'number' || !isFinite(r.startAt) || typeof r.endAt !== 'number' || !isFinite(r.endAt)) return null;
    if (r.result !== 'completed' && r.result !== 'abandoned') return null;
    if (typeof r.expGain !== 'number' || !isFinite(r.expGain)) return null;
    return {
      id: typeof r.id === 'string' ? r.id : 'r' + r.endAt,
      type: 'focus',
      plannedMin: r.plannedMin,
      startAt: r.startAt,
      endAt: r.endAt,
      result: r.result,
      expGain: r.expGain,
      createdAt: typeof r.createdAt === 'number' ? r.createdAt : r.endAt
    };
  }
  function normalizeActive(a) {
    if (!a || typeof a !== 'object') return null;
    if (a.mode !== 'focus' && a.mode !== 'short' && a.mode !== 'long') return null;
    if (!isInt(a.plannedMin) || a.plannedMin < 1 || a.plannedMin > 120) return null;
    if (typeof a.startAt !== 'number' || !isFinite(a.startAt)) return null;
    if (a.paused) {
      if (typeof a.remainingMs !== 'number' || !isFinite(a.remainingMs) || a.remainingMs < 0) return null;
      return { mode: a.mode, plannedMin: a.plannedMin, startAt: a.startAt, endAt: null, paused: true, remainingMs: a.remainingMs };
    }
    if (typeof a.endAt !== 'number' || !isFinite(a.endAt)) return null;
    return { mode: a.mode, plannedMin: a.plannedMin, startAt: a.startAt, endAt: a.endAt, paused: false, remainingMs: Math.max(0, a.endAt - a.startAt) };
  }
  function normalizeState(obj) {
    var base = defaultState();
    if (!obj || typeof obj !== 'object') return base;
    base.onboardingDone = !!obj.onboardingDone;
    if (obj.pet && typeof obj.pet === 'object') {
      base.pet.exp = (typeof obj.pet.exp === 'number' && isFinite(obj.pet.exp) && obj.pet.exp >= 0) ? obj.pet.exp : 0;
      base.pet.mood = (typeof obj.pet.mood === 'number' && isFinite(obj.pet.mood)) ? clamp(obj.pet.mood, 0, 100) : 70;
      base.pet.streak = (isInt(obj.pet.streak) && obj.pet.streak >= 0) ? obj.pet.streak : 0;
      base.pet.lastCheckinDate = (typeof obj.pet.lastCheckinDate === 'string' && /^\d{4}-\d{2}-\d{2}$/.test(obj.pet.lastCheckinDate)) ? obj.pet.lastCheckinDate : null;
    }
    if (obj.settings && typeof obj.settings === 'object') {
      var s = obj.settings;
      if (isInt(s.focusMin) && s.focusMin >= 1 && s.focusMin <= 120) base.settings.focusMin = s.focusMin;
      if (isInt(s.shortBreakMin) && s.shortBreakMin >= 1 && s.shortBreakMin <= 120) base.settings.shortBreakMin = s.shortBreakMin;
      if (isInt(s.longBreakMin) && s.longBreakMin >= 1 && s.longBreakMin <= 120) base.settings.longBreakMin = s.longBreakMin;
      base.settings.soundOn = s.soundOn !== false;
      base.settings.vibrateOn = s.vibrateOn !== false;
      base.settings.notifyOn = s.notifyOn !== false;
      base.settings.theme = THEMES.indexOf(s.theme) >= 0 ? s.theme : 'moss';
    }
    if (Array.isArray(obj.records)) {
      base.records = obj.records.map(normalizeRecord).filter(Boolean);
    }
    base.active = normalizeActive(obj.active);
    base.roundCount = (isInt(obj.roundCount) && obj.roundCount >= 0) ? obj.roundCount : 0;
    base.wilting = !!obj.wilting;
    base.version = 3;
    return base;
  }

  function loadState() {
    if (PREVIEW) {
      var p = defaultState();
      p.onboardingDone = true;
      if (params.has('seed')) fillSeed(p);
      return p;
    }
    try {
      var raw = localStorage.getItem(STORAGE_KEY);
      if (!raw) return defaultState();
      return normalizeState(JSON.parse(raw));
    } catch (e) {
      return defaultState();
    }
  }
  function save() {
    if (PREVIEW) return;
    try { localStorage.setItem(STORAGE_KEY, JSON.stringify(state)); } catch (e) {}
  }

  function fillSeed(target) {
    var today = new Date(now());
    var y = today.getFullYear(), m = today.getMonth(), d = today.getDate();
    var records = [];
    var plan = [ [0, [10, 26, 35, 52]], [1, [14, 42]], [2, [9, 30, 55]], [3, [20]], [4, [11, 47]] ];
    plan.forEach(function (pair) {
      var dayStart = new Date(y, m, d - pair[0], 0, 0, 0, 0).getTime();
      pair[1].forEach(function (min, idx) {
        var startAt = dayStart + (8 + idx) * 3600000 + (idx * 7) * 60000;
        var endAt = startAt + 25 * 60000;
        records.push({
          id: 'seed-' + pair[0] + '-' + idx,
          type: 'focus',
          plannedMin: 25,
          startAt: startAt,
          endAt: endAt,
          result: 'completed',
          expGain: 10,
          createdAt: endAt
        });
      });
    });
    records.sort(function (a, b) { return b.endAt - a.endAt; });
    target.records = records;
    target.pet = { exp: 120, mood: 80, streak: 3, lastCheckinDate: dateKey(now()) };
    target.roundCount = 0;
    target.wilting = false;
    target.active = null;
    target.onboardingDone = true;
  }

  var state = loadState();

  // 主题 / 预览参数覆盖
  var urlTheme = params.get('theme');
  if (urlTheme && THEME_ALIAS[urlTheme]) state.settings.theme = THEME_ALIAS[urlTheme];
  var initialScreen = PREVIEW || state.onboardingDone ? 'focus' : 'onboarding';
  var urlPage = params.get('page');
  if (urlPage === 'focus' || urlPage === 'stats' || urlPage === 'settings') initialScreen = urlPage;
  if (PREVIEW && params.get('page') === 'stats') initialScreen = 'stats';
  if (PREVIEW && params.get('page') === 'settings') initialScreen = 'settings';

  var ui = {
    screen: initialScreen,
    mode: 'focus',
    resumeAfterCancel: false,
    celebrateUntil: 0,
    lastFocusBeforeOverlay: null
  };

  // ---------- Toast ----------
  var toastTimer = null;
  function toast(msg) {
    els.toast.textContent = msg;
    els.toast.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(function () { els.toast.classList.remove('show'); }, 2300);
  }

  // ---------- 计时 ----------
  var tickId = null;
  function startTick() {
    if (tickId !== null) return;
    tickId = setInterval(tick, 200);
  }
  function stopTick() {
    if (tickId !== null) { clearInterval(tickId); tickId = null; }
  }
  function minutesFor(mode) {
    if (mode === 'short') return state.settings.shortBreakMin;
    if (mode === 'long') return state.settings.longBreakMin;
    return state.settings.focusMin;
  }
  function durationMs(mode) { return minutesFor(mode) * 60000; }
  function remainingMs() {
    if (!state.active) return durationMs(ui.mode);
    if (state.active.paused) return Math.max(0, state.active.remainingMs);
    return Math.max(0, state.active.endAt - now());
  }
  function totalMsOfActive() {
    if (!state.active) return durationMs(ui.mode);
    return state.active.plannedMin * 60000;
  }

  function tick() {
    if (!state.active || state.active.paused) return;
    var rem = state.active.endAt - now();
    if (rem <= 0) {
      handleActiveComplete();
      return;
    }
    updateTimerVisuals();
  }

  function clearWiltingForStart() {
    if (state.wilting) state.wilting = false;
  }

  function startSelectedMode() {
    if (state.active) return;
    var mode = ui.mode;
    var plannedMin = minutesFor(mode);
    var ms = plannedMin * 60000;
    var t = now();
    state.active = { mode: mode, plannedMin: plannedMin, startAt: t, endAt: t + ms, paused: false, remainingMs: ms };
    clearWiltingForStart();
    state.wilting = false;
    save();
    startTick();
    renderAll();
    updateTimerVisuals();
  }

  function pauseTimer() {
    if (!state.active || state.active.paused) return;
    state.active.remainingMs = Math.max(0, state.active.endAt - now());
    state.active.paused = true;
    state.active.endAt = null;
    save();
    renderAll();
  }
  function resumeTimer() {
    if (!state.active || !state.active.paused) return;
    state.active.paused = false;
    state.active.endAt = now() + state.active.remainingMs;
    save();
    startTick();
    renderAll();
  }

  function handleActiveComplete() {
    if (!state.active) return;
    var a = state.active;
    if (a.mode === 'focus') {
      completeFocusFrom(a, { endAt: a.endAt || now() });
    } else {
      state.active = null;
      stopTick();
      save();
      ui.mode = 'focus';
      renderAll();
      toast('休息结束');
    }
  }

  function completeFocusFrom(active, opts) {
    var endAt = (opts && typeof opts.endAt === 'number' && isFinite(opts.endAt)) ? opts.endAt : now();
    var startAt = active.startAt;
    var oldLevel = levelOf(state.pet.exp);
    state.pet.exp += 10;
    state.pet.mood = Math.min(100, state.pet.mood + 2);
    var today = dateKey(endAt);
    var last = state.pet.lastCheckinDate;
    if (last !== today) {
      var diff = last ? daysBetween(last, today) : 999;
      state.pet.streak = diff === 1 ? state.pet.streak + 1 : 1;
      state.pet.lastCheckinDate = today;
    }
    state.roundCount = (state.roundCount || 0) + 1;
    state.wilting = false;
    state.records.push({
      id: 'r' + endAt + '-' + Math.random().toString(36).slice(2, 7),
      type: 'focus',
      plannedMin: active.plannedMin,
      startAt: startAt,
      endAt: endAt,
      result: 'completed',
      expGain: 10,
      createdAt: endAt
    });
    state.active = null;
    state.onboardingDone = true;
    var newLevel = levelOf(state.pet.exp);
    stopTick();
    save();
    ui.celebrateUntil = now() + 2200;
    renderAll();
    showDoneOverlay({ levelUp: newLevel > oldLevel, resumed: !!(opts && opts.resumed) });
  }

  function showDoneOverlay(info) {
    var shortMin = state.settings.shortBreakMin;
    var longMin = state.settings.longBreakMin;
    els.btnShortBreak.textContent = '短休 ' + shortMin + ' 分钟';
    els.btnLongBreak.textContent = '长休 ' + longMin + ' 分钟';
    els.doneSub.textContent = info && info.levelUp ? '升级啦！栗子长大了一点' : (info && info.resumed ? '上一次专注已完成' : '栗子跳起来了');
    var shouldHint = state.roundCount > 0 && state.roundCount % 4 === 0;
    els.doneRoundHint.hidden = !shouldHint;
    openOverlay('done-overlay');
    els.btnShortBreak.focus();
  }

  function startBreak(kind) {
    closeAllOverlays();
    ui.mode = 'focus';
    if (kind === 'long') state.roundCount = 0;
    var plannedMin = minutesFor(kind);
    var ms = plannedMin * 60000;
    var t = now();
    state.active = { mode: kind, plannedMin: plannedMin, startAt: t, endAt: t + ms, paused: false, remainingMs: ms };
    ui.screen = 'focus';
    save();
    startTick();
    renderAll();
  }
  function endBreakEarly() {
    if (!state.active || state.active.mode === 'focus') return;
    state.active = null;
    stopTick();
    save();
    ui.mode = 'focus';
    renderAll();
    toast('已结束休息');
  }
  function noBreakReturn() {
    closeAllOverlays();
    state.active = null;
    stopTick();
    ui.mode = 'focus';
    save();
    ui.screen = 'focus';
    renderAll();
  }

  function openAbandonConfirm() {
    if (!state.active || state.active.mode !== 'focus') return;
    var wasRunning = !state.active.paused;
    ui.resumeAfterCancel = wasRunning;
    if (wasRunning) {
      state.active.remainingMs = Math.max(0, state.active.endAt - now());
      state.active.paused = true;
      state.active.endAt = null;
      save();
    }
    renderAll();
    openOverlay('abandon-overlay');
    els.btnAbandonNo.focus();
  }
  function cancelAbandon() {
    closeOverlay('abandon-overlay');
    if (state.active && state.active.mode === 'focus' && ui.resumeAfterCancel) {
      state.active.paused = false;
      state.active.endAt = now() + state.active.remainingMs;
      save();
      startTick();
    }
    ui.resumeAfterCancel = false;
    renderAll();
  }
  function confirmAbandon() {
    if (!state.active || state.active.mode !== 'focus') {
      closeOverlay('abandon-overlay');
      return;
    }
    var a = state.active;
    var endAt = now();
    state.records.push({
      id: 'r' + endAt + '-' + Math.random().toString(36).slice(2, 7),
      type: 'focus',
      plannedMin: a.plannedMin,
      startAt: a.startAt,
      endAt: endAt,
      result: 'abandoned',
      expGain: 0,
      createdAt: endAt
    });
    state.pet.mood = Math.max(0, state.pet.mood - 5);
    state.wilting = true;
    state.active = null;
    stopTick();
    closeOverlay('abandon-overlay');
    save();
    ui.mode = 'focus';
    ui.resumeAfterCancel = false;
    renderAll();
    toast('已放弃本轮，心情 −5');
  }

  // ---------- 浮层与焦点 ----------
  var OVERLAYS = ['done-overlay', 'abandon-overlay', 'clear-overlay'];
  function overlayEl(id) { return document.getElementById(id); }
  function openOverlay(id) {
    OVERLAYS.forEach(function (o) { if (o !== id) overlayEl(o).hidden = true; });
    overlayEl(id).hidden = false;
    var card = overlayEl(id).querySelector('.overlay-card');
    var f = getFocusable(card);
    if (f.length) f[0].focus();
  }
  function closeOverlay(id) { overlayEl(id).hidden = true; }
  function closeAllOverlays() { OVERLAYS.forEach(closeOverlay); }
  function openOverlayId() {
    for (var i = 0; i < OVERLAYS.length; i++) {
      if (!overlayEl(OVERLAYS[i]).hidden) return OVERLAYS[i];
    }
    return null;
  }
  function getFocusable(root) {
    return Array.prototype.slice.call(root.querySelectorAll('button:not([disabled]), input:not([type="hidden"]):not([disabled]), a[href], [tabindex]:not([tabindex="-1"])'))
      .filter(function (el) { return el.offsetParent !== null || el.getClientRects().length > 0; });
  }
  function openClearConfirm() {
    openOverlay('clear-overlay');
    els.btnClearNo.focus();
  }
  function confirmClear() {
    state.records = [];
    state.pet = { exp: 0, mood: 70, streak: 0, lastCheckinDate: null };
    state.active = null;
    state.roundCount = 0;
    state.wilting = false;
    stopTick();
    closeOverlay('clear-overlay');
    save();
    ui.mode = 'focus';
    ui.screen = 'focus';
    renderAll();
    toast('已清除记录与宠物状态');
  }

  document.addEventListener('keydown', function (ev) {
    var open = openOverlayId();
    if (ev.key === 'Escape' && open) {
      ev.preventDefault();
      if (open === 'done-overlay') noBreakReturn();
      else if (open === 'abandon-overlay') cancelAbandon();
      else if (open === 'clear-overlay') closeOverlay('clear-overlay');
      return;
    }
    if (ev.key === 'Tab' && open) {
      var card = overlayEl(open).querySelector('.overlay-card');
      var f = getFocusable(card);
      if (!f.length) return;
      var first = f[0], last = f[f.length - 1];
      var active = document.activeElement;
      if (ev.shiftKey && (active === first || !card.contains(active))) {
        ev.preventDefault();
        last.focus();
      } else if (!ev.shiftKey && (active === last || !card.contains(active))) {
        ev.preventDefault();
        first.focus();
      }
    }
  });

  // ---------- 渲染 ----------
  function syncStreak() {
    if (state.pet.lastCheckinDate && state.pet.streak > 0) {
      var diff = daysBetween(state.pet.lastCheckinDate, dateKey(now()));
      if (diff > 1) state.pet.streak = 0;
    }
  }

  function isWilted() {
    if (state.wilting) return true;
    if (state.pet.mood < 40) return true;
    if (state.pet.exp > 0 && state.pet.lastCheckinDate) {
      if (daysBetween(state.pet.lastCheckinDate, dateKey(now())) > 2) return true;
    }
    return false;
  }

  function deriveVisualState() {
    if (state.active) {
      if (state.active.mode !== 'focus') return 'resting';
      return state.active.paused ? 'focusing' : 'focusing';
    }
    if (!els.doneOverlay.hidden || now() < ui.celebrateUntil) return 'happy';
    if (isWilted()) return 'wilted';
    return 'idle';
  }
  function deriveLogicalState() {
    if (state.active) {
      if (state.active.mode !== 'focus') return 'break';
      return state.active.paused ? 'paused' : 'focusing';
    }
    if (!els.doneOverlay.hidden) return 'done';
    return 'idle';
  }
  function stateLabelCN() {
    if (state.active) {
      if (state.active.mode !== 'focus') return '休息中';
      return state.active.paused ? '已暂停' : '专注中';
    }
    if (!els.doneOverlay.hidden || now() < ui.celebrateUntil) return '开心';
    if (isWilted()) return '蔫';
    return '待机';
  }

  function updatePetArt(petState) {
    device.dataset.pet = petState;
    var face = petState === 'focusing' ? 'focusing' : petState;
    els.quietFaces.forEach(function (g) { g.hidden = g.getAttribute('data-face') !== face; });
    var pixelSrc = petState === 'resting' ? 'assets/lizi-pixel-outdoor.png' : (petState === 'wilted' ? 'assets/lizi-pixel-evening.png' : 'assets/lizi-pixel-uniform.png');
    if (els.petPixel.getAttribute('src') !== pixelSrc) els.petPixel.setAttribute('src', pixelSrc);
    var mossSrc = petState === 'resting' ? 'assets/lizi-outdoor.webp' : 'assets/lizi-uniform.webp';
    if (els.petMoss.getAttribute('src') !== mossSrc) els.petMoss.setAttribute('src', mossSrc);
    var quietSrc = petState === 'resting' ? 'assets/lizi-outdoor.webp' : (petState === 'wilted' ? 'assets/lizi-evening.webp' : 'assets/lizi-uniform.webp');
    if (els.petQuiet.getAttribute('src') !== quietSrc) els.petQuiet.setAttribute('src', quietSrc);

    var bubble = '一起开始吧';
    if (state.active) {
      if (state.active.mode !== 'focus') bubble = '休息一下';
      else if (state.active.paused) bubble = '暂停一下也没关系';
      else bubble = state.active.mode === 'focus' ? '别摸鱼，我陪着你' : '休息一下';
    } else if (!els.doneOverlay.hidden || now() < ui.celebrateUntil) bubble = '完成啦！';
    else if (isWilted()) bubble = '今天也一起加油吧';
    els.petBubble.textContent = bubble;
  }

  function updateTimerVisuals() {
    var rem = remainingMs();
    var total = totalMsOfActive();
    var activeMode = state.active ? state.active.mode : ui.mode;
    els.timer.textContent = fmtClock(rem);
    var pct = state.active ? clamp((1 - rem / total) * 100, 0, 100) : 0;
    if (!els.doneOverlay.hidden) pct = 100;
    els.progressBar.style.width = pct + '%';
    els.vineGrow.style.strokeDashoffset = String(100 - pct * 100);
    els.modeLabel.textContent = MODE_LABEL[activeMode];
    if (els.hudTime) {
      els.hudTime.textContent = fmtClock(rem) + ' / ' + (activeMode === 'long' ? 'LP' : 'SP');
      els.hudMode.textContent = state.active ? (activeMode === 'focus' ? (state.active.paused ? 'PAUSED' : 'FOCUS') : (activeMode === 'long' ? 'LONG BREAK' : 'SHORT BREAK')) : 'FOCUS';
    }
  }

  function renderFocus() {
    var logical = deriveLogicalState();
    var visual = deriveVisualState();
    els.focusDateLabel.textContent = fmtDate(now());
    els.focusStateLabel.textContent = stateLabelCN();
    updatePetArt(visual);

    var activeMode = state.active ? state.active.mode : ui.mode;
    els.modeTabs.forEach(function (btn) {
      var on = btn.getAttribute('data-mode') === activeMode;
      btn.classList.toggle('active', on);
      btn.setAttribute('aria-checked', on ? 'true' : 'false');
      btn.disabled = !!state.active;
    });

    var label = '开始专注';
    if (state.active) {
      if (state.active.mode === 'focus') label = state.active.paused ? '继续专注' : '暂停';
      else label = '结束休息';
    } else if (ui.mode === 'short') label = '开始短休';
    else if (ui.mode === 'long') label = '开始长休';
    els.mainBtn.textContent = label;
    var showAbandon = !!(state.active && state.active.mode === 'focus');
    els.abandonBtn.hidden = !showAbandon;
    els.focusActions.setAttribute('data-has-abandon', showAbandon ? 'true' : 'false');
    els.roundHint.hidden = !(!state.active && state.roundCount > 0 && state.roundCount % 4 === 0);
    els.mainBtn.setAttribute('data-state', logical);
    updateTimerVisuals();
  }

  function renderStats() {
    var t = now();
    var today = dateKey(t);
    var completed = state.records.filter(function (r) { return r.result === 'completed' && dateKey(r.endAt) === today; });
    var todayMin = completed.reduce(function (sum, r) { return sum + r.plannedMin; }, 0);
    syncStreak();
    var lv = levelOf(state.pet.exp);
    els.statsLevel.textContent = 'Lv.' + lv + ' · ' + state.pet.exp + ' 经验';
    els.statTodayCount.textContent = String(completed.length);
    els.statTodayMin.textContent = String(todayMin);
    els.statStreak.textContent = String(state.pet.streak);
    els.petSummaryState.textContent = stateLabelCN();
    els.statMood.textContent = String(state.pet.mood);
    els.moodFill.style.width = state.pet.mood + '%';
    els.moodBar.setAttribute('aria-valuenow', String(state.pet.mood));
    var inLevel = state.pet.exp % 100;
    els.statExp.textContent = inLevel + ' / 100';
    els.expFill.style.width = inLevel + '%';
    els.expBar.setAttribute('aria-valuenow', String(inLevel));

    // 近 7 天
    var days = [];
    var base = new Date(t);
    var todayMid = new Date(base.getFullYear(), base.getMonth(), base.getDate()).getTime();
    for (var i = 6; i >= 0; i--) {
      var ts = todayMid - i * 86400000;
      var key = dateKey(ts);
      var sum = state.records.reduce(function (acc, r) {
        return acc + (r.result === 'completed' && dateKey(r.endAt) === key ? r.plannedMin : 0);
      }, 0);
      days.push({ ts: ts, key: key, min: sum, isToday: key === today, week: WEEK_CN[new Date(ts).getDay()] });
    }
    var max = Math.max.apply(null, days.map(function (d) { return d.min; }).concat([1]));
    var weekTotal = days.reduce(function (a, d) { return a + d.min; }, 0);
    els.weekTotal.textContent = '共 ' + weekTotal + ' 分钟';
    els.weekChart.innerHTML = days.map(function (d) {
      var h = d.min > 0 ? Math.max(6, Math.round(d.min / max * 100)) : 0;
      return '<div class="week-day' + (d.isToday ? ' today' : '') + '" role="listitem" aria-label="周' + d.week + ' ' + d.min + ' 分钟">' +
        '<span class="week-val">' + (d.min > 0 ? d.min : '') + '</span>' +
        '<div class="week-bar-wrap"><span class="week-bar" style="height:' + h + '%"></span></div>' +
        '<span class="week-label">' + (d.isToday ? '今天' : '周' + d.week) + '</span></div>';
    }).join('');

    // 最近 20 条记录
    var sorted = state.records.slice().sort(function (a, b) { return b.endAt - a.endAt; }).slice(0, 20);
    els.recordsCount.textContent = '共 ' + state.records.length + ' 条';
    if (sorted.length === 0) {
      els.recordList.innerHTML = '';
      els.recordList.hidden = true;
      els.recordsEmpty.hidden = false;
    } else {
      els.recordList.hidden = false;
      els.recordsEmpty.hidden = true;
      els.recordList.innerHTML = sorted.map(function (r) {
        var done = r.result === 'completed';
        var title = (done ? '专注完成' : '已放弃') + ' · ' + r.plannedMin + ' 分钟';
        var detail =
          '<dt>开始</dt><dd>' + fmtFullTime(r.startAt) + '</dd>' +
          '<dt>结束</dt><dd>' + fmtFullTime(r.endAt) + '</dd>' +
          '<dt>时长</dt><dd>' + r.plannedMin + ' 分钟</dd>' +
          '<dt>结果</dt><dd>' + (done ? '完成' : '放弃') + '</dd>' +
          '<dt>经验</dt><dd>' + (r.expGain > 0 ? '+' : '') + r.expGain + '</dd>';
        return '<div class="record-item">' +
          '<button type="button" class="record-row" data-record-id="' + r.id + '" aria-expanded="false">' +
          '<span class="record-main"><span class="record-title">' + title + '</span><span class="record-time">' + fmtDateTime(r.endAt) + '</span></span>' +
          '<span class="record-right"><span class="record-badge' + (done ? ' ok' : '') + '">' + (done ? '完成' : '放弃') + '</span><span class="record-exp">' + (done ? '+10' : '+0') + '</span></span>' +
          '</button>' +
          '<dl class="record-detail" data-detail-for="' + r.id + '" hidden>' + detail + '</dl>' +
          '</div>';
      }).join('');
    }
  }

  function setInputValue(input, val) {
    if (document.activeElement === input) return;
    input.value = String(val);
  }

  function renderSettings() {
    setInputValue(els.inputFocusMin, state.settings.focusMin);
    setInputValue(els.inputShortMin, state.settings.shortBreakMin);
    setInputValue(els.inputLongMin, state.settings.longBreakMin);
    els.toggleSound.checked = !!state.settings.soundOn;
    els.toggleVibrate.checked = !!state.settings.vibrateOn;
    els.toggleNotify.checked = !!state.settings.notifyOn;
  }

  function renderThemeControls() {
    els.themeBtns.forEach(function (btn) {
      btn.setAttribute('aria-checked', btn.getAttribute('data-set-theme') === state.settings.theme ? 'true' : 'false');
    });
    var meta = document.querySelector('meta[name="theme-color"]');
    if (meta) meta.setAttribute('content', THEME_META[state.settings.theme] || '#F1F2EA');
  }

  function renderAll() {
    if (!els.doneOverlay.hidden) ui.celebrateUntil = Math.max(ui.celebrateUntil, now() + 500);
    syncStreak();
    var logical = deriveLogicalState();
    var visual = deriveVisualState();
    device.dataset.theme = state.settings.theme;
    device.dataset.screen = ui.screen;
    device.dataset.state = logical;
    device.dataset.pet = visual;
    renderThemeControls();

    var nowDate = now();
    els.todayDate.textContent = fmtDate(nowDate);
    var lv = levelOf(state.pet.exp);
    els.levelText.textContent = 'Lv.' + lv;

    Object.keys(els.pages).forEach(function (key) {
      els.pages[key].hidden = key !== ui.screen;
    });
    els.navBtns.forEach(function (btn) {
      var on = btn.getAttribute('data-nav') === ui.screen;
      if (on) btn.setAttribute('aria-current', 'page');
      else btn.removeAttribute('aria-current');
    });

    renderFocus();
    renderStats();
    renderSettings();
    updateTimerVisuals();
    if (state.active && !state.active.paused) startTick();
    else stopTick();
  }

  function navigate(screen) {
    if (screen !== 'focus' && screen !== 'stats' && screen !== 'settings') return;
    if (!state.onboardingDone) return;
    ui.screen = screen;
    renderAll();
    var page = els.pages[screen];
    if (page) page.scrollTop = 0;
  }

  // ---------- 主题切换 ----------
  function setTheme(theme, opts) {
    var t = THEME_ALIAS[theme] || theme;
    if (THEMES.indexOf(t) < 0) return;
    state.settings.theme = t;
    if (!opts || opts.persist !== false) save();
    renderAll();
  }

  // ---------- 导入导出 ----------
  function buildExportObject() {
    return {
      app: 'focuspet',
      version: 3,
      exportedAt: new Date(now()).toISOString(),
      pet: state.pet,
      settings: state.settings,
      records: state.records,
      roundCount: state.roundCount,
      onboardingDone: state.onboardingDone
    };
  }
  function exportText() {
    return JSON.stringify(buildExportObject(), null, 2);
  }
  function doExport() {
    try {
      var blob = new Blob([exportText()], { type: 'application/json' });
      var url = URL.createObjectURL(blob);
      var a = document.createElement('a');
      a.href = url;
      a.download = 'focuspet-backup-' + dateKey(now()) + '.json';
      document.body.appendChild(a);
      a.click();
      a.remove();
      setTimeout(function () { try { URL.revokeObjectURL(url); } catch (e) {} }, 1200);
      toast('已导出 JSON 文件');
    } catch (e) {
      toast('导出失败，请重试');
    }
  }

  function showImportError(msg) {
    els.importFeedback.textContent = msg;
    els.importFeedback.hidden = false;
  }
  function importDataText(text) {
    var obj;
    try {
      if (typeof text !== 'string' || text.length > 1024 * 1024) throw new Error('size');
      obj = JSON.parse(text);
    } catch (e) {
      showImportError('导入失败：文件格式不正确，原数据未改动');
      return { ok: false };
    }
    try {
      if (!obj || typeof obj !== 'object' || Array.isArray(obj)) throw new Error('shape');
      if (!obj.pet || typeof obj.pet !== 'object') throw new Error('pet');
      var pet = obj.pet;
      if (typeof pet.exp !== 'number' || !isFinite(pet.exp) || pet.exp < 0) throw new Error('exp');
      if (typeof pet.mood !== 'number' || !isFinite(pet.mood) || pet.mood < 0 || pet.mood > 100) throw new Error('mood');
      if (!isInt(pet.streak) || pet.streak < 0) throw new Error('streak');
      if (pet.lastCheckinDate !== null && pet.lastCheckinDate !== undefined && !/^\d{4}-\d{2}-\d{2}$/.test(String(pet.lastCheckinDate))) throw new Error('date');
      if (!obj.settings || typeof obj.settings !== 'object') throw new Error('settings');
      ['focusMin', 'shortBreakMin', 'longBreakMin'].forEach(function (k) {
        if (!isInt(obj.settings[k]) || obj.settings[k] < 1 || obj.settings[k] > 120) throw new Error(k);
      });
      if (!Array.isArray(obj.records)) throw new Error('records');
      var recs = obj.records.map(function (r) {
        var n = normalizeRecord(r);
        if (!n) throw new Error('record');
        return n;
      });
      var next = defaultState();
      next.onboardingDone = true;
      next.pet = {
        exp: pet.exp,
        mood: pet.mood,
        streak: pet.streak,
        lastCheckinDate: pet.lastCheckinDate || null
      };
      next.settings = {
        focusMin: obj.settings.focusMin,
        shortBreakMin: obj.settings.shortBreakMin,
        longBreakMin: obj.settings.longBreakMin,
        soundOn: obj.settings.soundOn !== false,
        vibrateOn: obj.settings.vibrateOn !== false,
        notifyOn: obj.settings.notifyOn !== false,
        theme: THEMES.indexOf(obj.settings.theme) >= 0 ? obj.settings.theme : state.settings.theme
      };
      next.records = recs;
      next.roundCount = (isInt(obj.roundCount) && obj.roundCount >= 0) ? obj.roundCount : 0;
      next.wilting = false;
      next.active = null;
      state = next;
      ui.mode = 'focus';
      stopTick();
      els.importFeedback.hidden = true;
      els.importFeedback.textContent = '';
      save();
      renderAll();
      toast('已导入备份');
      return { ok: true };
    } catch (e) {
      showImportError('导入失败：文件格式不正确，原数据未改动');
      return { ok: false };
    }
  }
  function handleImportFile(file) {
    if (!file) return;
    if (file.size > 1024 * 1024) {
      showImportError('导入失败：文件超过 1 MB，原数据未改动');
      els.importFile.value = '';
      return;
    }
    var reader = new FileReader();
    reader.onload = function () {
      importDataText(String(reader.result || ''));
      els.importFile.value = '';
    };
    reader.onerror = function () {
      showImportError('导入失败：无法读取文件，原数据未改动');
      els.importFile.value = '';
    };
    reader.readAsText(file);
  }

  // ---------- 设置项校验 ----------
  var durationFields = [
    { input: els.inputFocusMin, err: els.errFocusMin, key: 'focusMin' },
    { input: els.inputShortMin, err: els.errShortMin, key: 'shortBreakMin' },
    { input: els.inputLongMin, err: els.errLongMin, key: 'longBreakMin' }
  ];
  function validateDurationField(field) {
    var raw = String(field.input.value).trim();
    var n = Number(raw);
    var valid = /^\d+$/.test(raw) && n >= 1 && n <= 120;
    if (!valid) {
      field.err.textContent = '请输入 1–120 的整数';
      field.err.hidden = false;
      field.input.setAttribute('aria-invalid', 'true');
      return false;
    }
    field.err.hidden = true;
    field.err.textContent = '';
    field.input.removeAttribute('aria-invalid');
    if (state.settings[field.key] !== n) {
      state.settings[field.key] = n;
      save();
      renderFocus();
      var shortMin = state.settings.shortBreakMin, longMin = state.settings.longBreakMin;
      els.btnShortBreak.textContent = '短休 ' + shortMin + ' 分钟';
      els.btnLongBreak.textContent = '长休 ' + longMin + ' 分钟';
    }
    return true;
  }

  // ---------- 事件绑定 ----------
  els.btnOnboardStart.addEventListener('click', function () {
    state.onboardingDone = true;
    save();
    ui.screen = 'focus';
    renderAll();
  });

  els.mainBtn.addEventListener('click', function () {
    if (!state.active) {
      startSelectedMode();
    } else if (state.active.mode === 'focus') {
      if (state.active.paused) resumeTimer();
      else pauseTimer();
    } else {
      endBreakEarly();
    }
  });
  els.abandonBtn.addEventListener('click', openAbandonConfirm);

  els.modeTabs.forEach(function (btn) {
    btn.addEventListener('click', function () {
      if (state.active) return;
      ui.mode = btn.getAttribute('data-mode');
      renderFocus();
      updateTimerVisuals();
    });
  });

  els.navBtns.forEach(function (btn) {
    btn.addEventListener('click', function () { navigate(btn.getAttribute('data-nav')); });
  });
  els.levelChip.addEventListener('click', function () { navigate('stats'); });
  els.btnEmptyFocus.addEventListener('click', function () { navigate('focus'); });

  els.recordList.addEventListener('click', function (ev) {
    var btn = ev.target.closest('.record-row');
    if (!btn) return;
    var id = btn.getAttribute('data-record-id');
    var detail = els.recordList.querySelector('[data-detail-for="' + id + '"]');
    if (!detail) return;
    var expanded = btn.getAttribute('aria-expanded') === 'true';
    btn.setAttribute('aria-expanded', expanded ? 'false' : 'true');
    detail.hidden = expanded;
  });

  els.btnShortBreak.addEventListener('click', function () { startBreak('short'); });
  els.btnLongBreak.addEventListener('click', function () { startBreak('long'); });
  els.btnNoBreak.addEventListener('click', noBreakReturn);
  els.btnAbandonYes.addEventListener('click', confirmAbandon);
  els.btnAbandonNo.addEventListener('click', cancelAbandon);
  els.btnClearYes.addEventListener('click', confirmClear);
  els.btnClearNo.addEventListener('click', function () { closeOverlay('clear-overlay'); });

  els.themeBtns.forEach(function (btn) {
    btn.addEventListener('click', function () { setTheme(btn.getAttribute('data-set-theme')); });
  });

  durationFields.forEach(function (field) {
    field.input.addEventListener('input', function () { validateDurationField(field); });
  });
  els.toggleSound.addEventListener('change', function () { state.settings.soundOn = els.toggleSound.checked; save(); });
  els.toggleVibrate.addEventListener('change', function () { state.settings.vibrateOn = els.toggleVibrate.checked; save(); });
  els.toggleNotify.addEventListener('change', function () { state.settings.notifyOn = els.toggleNotify.checked; save(); });

  els.btnExport.addEventListener('click', doExport);
  els.btnImport.addEventListener('click', function () { els.importFile.click(); });
  els.importFile.addEventListener('change', function () {
    var f = els.importFile.files && els.importFile.files[0];
    if (f) handleImportFile(f);
  });
  els.btnClear.addEventListener('click', openClearConfirm);

  els.sideSeed.addEventListener('click', function () {
    var theme = state.settings.theme;
    var seeded = defaultState();
    seeded.settings.theme = theme;
    fillSeed(seeded);
    state = seeded;
    ui.mode = 'focus';
    stopTick();
    closeAllOverlays();
    save();
    ui.screen = 'stats';
    renderAll();
    toast('已载入一周示例数据');
  });
  els.sideReset.addEventListener('click', function () {
    var theme = state.settings.theme;
    state = defaultState();
    state.settings.theme = theme;
    ui.mode = 'focus';
    stopTick();
    closeAllOverlays();
    save();
    ui.screen = 'onboarding';
    renderAll();
  });

  // ---------- 启动恢复 ----------
  function restoreActiveOnLoad() {
    if (!state.active) return;
    if (state.active.paused) return;
    if (state.active.endAt <= now()) {
      if (state.active.mode === 'focus') {
        var a = state.active;
        completeFocusFrom(a, { endAt: a.endAt, resumed: true });
        toast('上一次专注已完成，已记入');
      } else {
        state.active = null;
        save();
        toast('上一次休息已结束');
      }
    }
  }

  // ---------- 启动 ----------
  function boot() {
    restoreActiveOnLoad();
    renderAll();
    if (PREVIEW && params.get('state') === 'done') {
      state.roundCount = 4;
      renderAll();
      showDoneOverlay({ levelUp: false, resumed: false });
      renderAll();
    }
    if (TEST_MODE) {
      window.__focuspetTest = {
        getState: function () { return JSON.parse(JSON.stringify(state)); },
        getUi: function () {
          return { screen: ui.screen, theme: device.dataset.theme, pet: device.dataset.pet, state: device.dataset.state, mode: ui.mode };
        },
        advance: function (ms) { testOffset += Math.max(0, Number(ms) || 0); tick(); },
        skipToComplete: function () {
          if (!state.active) return false;
          if (state.active.paused) { state.active.paused = false; state.active.endAt = now(); }
          state.active.endAt = now();
          tick();
          return true;
        },
        exportText: exportText,
        importText: function (text) { return importDataText(text); },
        resetTestOffset: function () { testOffset = 0; }
      };
    }
    document.documentElement.dataset.ready = 'true';
  }
  boot();
})();
