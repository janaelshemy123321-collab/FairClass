/* FairClass web dashboard.
 * Plain JavaScript, no framework: every page asks the Java REST API (/api/...) for data
 * and draws it with HTML strings. All the rules live in the Java model.
 */
'use strict';

// ===================================================================
// State and helpers
// ===================================================================
const state = {
  token: localStorage.getItem('fc_token'),
  user: JSON.parse(localStorage.getItem('fc_user') || 'null'),
  courses: [],
  courseId: Number(localStorage.getItem('fc_course')) || null,
  page: null,
  timers: [],           // intervals of the current page, cleared when the page changes
  selectedSessionId: null,
  param: null,          // the number after the page name, e.g. #/room/15
  cleanups: [],         // things to undo when the page changes (e.g. resize listeners)
};

const $ = (sel, root = document) => root.querySelector(sel);
const $$ = (sel, root = document) => Array.from(root.querySelectorAll(sel));

/** Escape text before putting it in HTML (answers are typed by users). */
function esc(value) {
  return String(value ?? '').replace(/[&<>"']/g, c => (
    { '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#39;' }[c]));
}

function fmtMarks(n) {
  const v = Number(n);
  return Number.isInteger(v) ? String(v) : v.toFixed(1);
}
const marksLabel = n => `${fmtMarks(n)} ${Number(n) === 1 ? 'mark' : 'marks'}`;
const pct = n => `${Math.round(Number(n) || 0)}%`;
const fmtDate = iso => new Date(iso).toLocaleString('en-GB', { day: '2-digit', month: 'short', hour: '2-digit', minute: '2-digit' });
const mmss = s => `${String(Math.floor(s / 60)).padStart(2, '0')}:${String(Math.floor(s % 60)).padStart(2, '0')}`;
const initials = name => name.replace(/^Dr\.?\s*/i, '').split(/\s+/).map(p => p[0]).slice(0, 2).join('').toUpperCase();
const AVATAR_COLORS = ['#4f46e5', '#0ea5e9', '#10b981', '#f59e0b', '#f43f5e', '#8b5cf6', '#14b8a6', '#ec4899'];
const avatar = (name, id = 0) =>
  `<div class="avatar" style="background:${AVATAR_COLORS[id % AVATAR_COLORS.length]}">${esc(initials(name))}</div>`;
const toneFor = p => (p >= 70 ? 'green' : p >= 40 ? 'amber' : 'rose');

const STATUS_BADGE = {
  DRAFT: 'gray', SCHEDULED: 'gray', ACTIVE: 'green pulse', PUBLISHED: 'green pulse',
  COMPLETED: 'indigo', CLOSED: 'indigo',
};
const statusBadge = s => `<span class="badge ${STATUS_BADGE[s] || 'gray'}">${esc(s.charAt(0) + s.slice(1).toLowerCase())}</span>`;
const TYPE_CHIP = { 'Multiple Choice': 'violet', 'True or False': 'sky', 'Essay': 'amber' };
const typeChip = t => `<span class="chip ${TYPE_CHIP[t] || ''}">${esc(t)}</span>`;

function progress(value, max, tone) {
  const p = max > 0 ? Math.min(100, (value / max) * 100) : 0;
  return `<div class="progress ${tone || ''}"><div style="width:${p}%"></div></div>`;
}
function progressRow(percent) {
  return `<div class="progress-row">${progress(percent, 100, toneFor(percent))}<span class="pct">${pct(percent)}</span></div>`;
}

/** Calls the Java API. Throws an Error with the server's message when something fails. */
async function api(method, path, body) {
  const options = { method, headers: { 'Content-Type': 'application/json' } };
  if (state.token) options.headers.Authorization = `Bearer ${state.token}`;
  if (body !== undefined) options.body = JSON.stringify(body);
  const res = await fetch(path, options);
  const data = await res.json().catch(() => ({}));
  if (res.status === 401 && path !== '/api/login') {
    logoutLocal();
    throw new Error(data.error || 'Please log in again');
  }
  if (!res.ok) throw new Error(data.error || `Error ${res.status}`);
  return data;
}

function toast(message, type = '') {
  const el = document.createElement('div');
  el.className = `toast ${type}`;
  el.innerHTML = `<span>${type === 'success' ? '✅' : type === 'error' ? '⚠️' : 'ℹ️'}</span><span>${esc(message)}</span>`;
  $('#toasts').appendChild(el);
  setTimeout(() => el.remove(), 3800);
}

/** Runs an action and shows a toast if it fails. */
async function attempt(fn, successMessage) {
  try {
    const result = await fn();
    if (successMessage) toast(successMessage, 'success');
    return result;
  } catch (e) {
    toast(e.message, 'error');
    return undefined;
  }
}

function every(ms, fn) {
  state.timers.push(setInterval(fn, ms));
}
function clearTimers() {
  state.timers.forEach(clearInterval);
  state.timers = [];
  state.cleanups.forEach(fn => fn());
  state.cleanups = [];
}

// ===================================================================
// Modal
// ===================================================================
function openModal({ title, body, actions = [], wide = false, onOpen }) {
  const root = $('#modal-root');
  root.innerHTML = `
    <div class="modal-bg">
      <div class="modal ${wide ? 'wide' : ''}">
        <div class="modal-head"><h2>${esc(title)}</h2><button class="btn ghost x" data-close>✕</button></div>
        <div class="modal-body">${body}</div>
        <div class="modal-foot">
          <button class="btn" data-close>${actions.length ? 'Cancel' : 'Close'}</button>
          ${actions.map((a, i) => `<button class="btn ${a.primary ? 'primary' : ''}" data-action="${i}">${esc(a.label)}</button>`).join('')}
        </div>
      </div>
    </div>`;
  const modal = $('.modal', root);
  $$('[data-close]', root).forEach(b => b.onclick = closeModal);
  $('.modal-bg', root).onclick = e => { if (e.target.classList.contains('modal-bg')) closeModal(); };
  actions.forEach((a, i) => {
    $(`[data-action="${i}"]`, root).onclick = async () => {
      const ok = await a.run(modal);
      if (ok !== false) closeModal();
    };
  });
  if (onOpen) onOpen(modal);
  const first = $('input, textarea, select', modal);
  if (first) first.focus();
  return modal;
}
function closeModal() {
  $('#modal-root').innerHTML = '';
}
const modalOpen = () => $('#modal-root').children.length > 0;

// ===================================================================
// Login
// ===================================================================
function renderLogin() {
  clearTimers();
  $('#app').innerHTML = `
    <div class="login">
      <div class="login-brand">
        <div class="logo">FairClass</div>
        <div>
          <h1>Every student gets a fair chance to participate.</h1>
          <p>Ask live questions in class, let every student answer, grade automatically and see who is participating, all in one place.</p>
          <div class="brand-points">
            <div class="brand-point"><span>⚡</span> Live questions for the whole class</div>
            <div class="brand-point"><span>✅</span> Automatic grading for MCQ and True/False</div>
            <div class="brand-point"><span>⏱️</span> Timed quizzes that close by themselves</div>
            <div class="brand-point"><span>📊</span> Participation statistics and CSV export</div>
          </div>
        </div>
        <div class="small-text" style="color:#a5b4fc">CS3 · Object-Oriented Programming project</div>
      </div>
      <div class="login-form-wrap">
        <form class="login-form" id="login-form">
          <h2>Welcome back 👋</h2>
          <div class="sub">Log in to your FairClass account</div>
          <div class="field"><label>Email</label><input class="input" id="email" type="email" placeholder="name@fairclass.edu" required></div>
          <div class="field"><label>Password</label><input class="input" id="password" type="password" placeholder="Your password" required></div>
          <button class="btn primary block" type="submit">Log in</button>
          <div class="demo-box">
            <b>Demo accounts</b> (password <b>123456</b>)<br>
            <button type="button" class="btn small" data-demo="shady@fairclass.edu">👨‍🏫 Instructor</button>
            <button type="button" class="btn small" data-demo="rewaa@fairclass.edu">🎓 Rewaa</button>
            <button type="button" class="btn small" data-demo="jana@fairclass.edu">🎓 Jana</button>
            <button type="button" class="btn small" data-demo="moemen@fairclass.edu">🎓 Moemen</button>
          </div>
        </form>
      </div>
    </div>`;
  $$('[data-demo]').forEach(b => b.onclick = () => {
    $('#email').value = b.dataset.demo;
    $('#password').value = '123456';
  });
  $('#login-form').onsubmit = async e => {
    e.preventDefault();
    await attempt(async () => {
      const data = await api('POST', '/api/login', { email: $('#email').value, password: $('#password').value });
      state.token = data.token;
      state.user = data.user;
      localStorage.setItem('fc_token', data.token);
      localStorage.setItem('fc_user', JSON.stringify(data.user));
      location.hash = '#/dashboard';
      await start();
    });
  };
}

function logoutLocal() {
  state.token = null;
  state.user = null;
  localStorage.removeItem('fc_token');
  localStorage.removeItem('fc_user');
  closeModal();
  renderLogin();
}

async function logout() {
  await api('POST', '/api/logout').catch(() => {});
  logoutLocal();
}

// ===================================================================
// Shell: sidebar + top bar
// ===================================================================
const isInstructor = () => state.user && state.user.role === 'Instructor';

const INSTRUCTOR_PAGES = [
  { id: 'dashboard', icon: '🏠', label: 'Dashboard', render: instructorDashboard },
  { id: 'lectures', icon: '🎤', label: 'Lectures', render: lecturesPage },
  { id: 'room', icon: '🎥', label: 'Lecture Room', render: instructorRoomPage, hidden: true },
  { id: 'record', icon: '📄', label: 'Lecture Record', render: recordPage, hidden: true },
  { id: 'quizzes', icon: '📝', label: 'Quizzes', render: instructorQuizzesPage },
  { id: 'students', icon: '👥', label: 'Students', render: studentsPage },
  { id: 'statistics', icon: '📊', label: 'Statistics', render: statisticsPage },
];
const STUDENT_PAGES = [
  { id: 'dashboard', icon: '🏠', label: 'Dashboard', render: studentDashboard },
  { id: 'live', icon: '⚡', label: 'Live Lecture', render: studentRoomPage },
  { id: 'quizzes', icon: '📝', label: 'Quizzes', render: studentQuizzesPage },
  { id: 'results', icon: '🏆', label: 'My Results', render: resultsPage },
];
const pages = () => (isInstructor() ? INSTRUCTOR_PAGES : STUDENT_PAGES);
const course = () => state.courses.find(c => c.id === state.courseId);

function renderShell(page) {
  $('#app').innerHTML = `
    <div class="shell">
      <aside class="sidebar">
        <div class="logo">FairClass<small>${isInstructor() ? 'INSTRUCTOR PORTAL' : 'STUDENT PORTAL'}</small></div>
        ${pages().filter(p => !p.hidden || p.id === page.id).map(p => `
          <button class="nav-item ${p.id === page.id ? 'active' : ''}" data-page="${p.id}">
            <span class="icon">${p.icon}</span>${p.label}<span class="badge-count" id="nav-badge-${p.id}" hidden></span>
          </button>`).join('')}
        <div class="spacer"></div>
        <div class="user-card">
          ${avatar(state.user.name, state.user.id)}
          <div class="who"><div class="name">${esc(state.user.name)}</div><div class="role">${esc(state.user.role)}</div></div>
          <button class="btn small ghost" style="color:#c7d2fe" id="logout" title="Log out">⏻</button>
        </div>
      </aside>
      <main class="main">
        <div class="topbar">
          <div><h1 id="page-title">${page.label}</h1><div class="subtitle" id="page-subtitle"></div></div>
          <div class="right">
            <button class="btn theme-btn" id="theme-toggle" title="Light / dark mode">${document.documentElement.dataset.theme === 'dark' ? '☀️' : '🌙'}</button>
            <select class="input course-select" id="course-select">
              ${state.courses.map(c => `<option value="${c.id}" ${c.id === state.courseId ? 'selected' : ''}>${esc(c.name)}</option>`).join('')}
            </select>
          </div>
        </div>
        <div id="page"></div>
      </main>
    </div>`;
  $$('.nav-item').forEach(b => b.onclick = () => { location.hash = `#/${b.dataset.page}`; });
  $('#logout').onclick = logout;
  $('#theme-toggle').onclick = () => {
    setTheme(document.documentElement.dataset.theme === 'dark' ? 'light' : 'dark');
    $('#theme-toggle').textContent = document.documentElement.dataset.theme === 'dark' ? '☀️' : '🌙';
  };
  $('#course-select').onchange = e => {
    state.courseId = Number(e.target.value);
    localStorage.setItem('fc_course', state.courseId);
    state.selectedSessionId = null;
    route();
  };
}

function setSubtitle(text) {
  const el = $('#page-subtitle');
  if (el) el.textContent = text;
}

async function route() {
  if (!state.token) return renderLogin();
  clearTimers();
  closeModal();
  const parts = (location.hash.replace('#/', '') || 'dashboard').split('/');
  const id = parts[0];
  state.param = Number(parts[1]) || null;
  const page = pages().find(p => p.id === id) || pages()[0];
  state.page = page.id;
  renderShell(page);
  if (!course()) {
    $('#page').innerHTML = emptyState('📚', 'No courses yet',
      isInstructor() ? 'You do not teach any course.' : 'You are not enrolled in any course yet.');
    return;
  }
  setSubtitle(course().name);
  await attempt(() => page.render($('#page')));
}

async function start() {
  if (!state.token) return renderLogin();
  try {
    state.user = await api('GET', '/api/me');
    state.courses = await api('GET', '/api/courses');
  } catch (e) {
    return;
  }
  if (!state.courses.some(c => c.id === state.courseId)) {
    state.courseId = state.courses.length ? state.courses[0].id : null;
  }
  await route();
}

window.addEventListener('hashchange', route);

function emptyState(icon, title, text) {
  return `<div class="empty"><div class="big">${icon}</div><h3>${esc(title)}</h3><div>${esc(text)}</div></div>`;
}

function statCard(icon, value, label, tone) {
  return `<div class="card stat tone-${tone}"><div class="stat-icon">${icon}</div>
    <div><div class="value">${value}</div><div class="label">${esc(label)}</div></div></div>`;
}

function barChart(items) {
  if (!items.length) return emptyState('📉', 'No data yet', 'Run a lecture to see participation here.');
  return `<div class="bars">${items.map(i => `
    <div class="bar-col">
      <div class="bar-wrap"><div class="bar" style="height:${Math.max(2, i.value)}%"><span>${pct(i.value)}</span></div></div>
      <div class="bar-label" title="${esc(i.label)}">${esc(i.label)}</div>
    </div>`).join('')}</div>`;
}

// ===================================================================
// Instructor pages
// ===================================================================
async function instructorDashboard(el) {
  const [stats, quizzes] = await Promise.all([
    api('GET', `/api/courses/${state.courseId}/stats`),
    api('GET', `/api/courses/${state.courseId}/quizzes`),
  ]);
  const leaders = [...stats.studentsByParticipation].reverse().slice(0, 5);
  const live = quizzes.filter(q => q.status === 'PUBLISHED').length;
  el.innerHTML = `
    ${hero(`${greeting()}, ${state.user.name} 👋`,
      stats.nonParticipants.length
        ? `${stats.nonParticipants.length} student(s) have not answered any question yet. Ask everyone, not just the first hand up.`
        : `${stats.askedQuestions} live questions asked so far, and every student took part. 🎉`,
      `<a class="btn hero-btn" href="#/lectures">🎤 Go to lectures</a><a class="btn hero-btn ghost-light" href="#/statistics">📊 Grades & statistics</a>`,
      stats.classParticipation)}
    <div class="grid cols-4 mt">
      ${statCard('👥', stats.students, 'Enrolled students', 'indigo')}
      ${statCard('📈', pct(stats.classParticipation), 'Class participation', toneFor(stats.classParticipation) === 'green' ? 'green' : 'amber')}
      ${statCard('⚡', stats.askedQuestions, 'Live questions asked', 'sky')}
      ${statCard('📝', `${stats.quizzes}${live ? ` <span class="small-text muted">(${live} live)</span>` : ''}`, 'Quizzes', 'violet')}
    </div>
    <div class="grid wide-left mt">
      <div class="card"><h3>📊 Participation per lecture</h3>
        ${barChart(stats.sessions.map(s => ({ label: `${s.name} · ${fmtDate(s.startTime)}`, value: s.participation })))}
      </div>
      <div class="card"><h3>🔔 Needs attention <span class="muted small-text">did not participate yet</span></h3>
        ${stats.nonParticipants.length
          ? `<div class="tags">${stats.nonParticipants.map(n => `<span class="chip rose-chip">${esc(n)}</span>`).join('')}</div>
             <p class="muted small-text">Try asking these students directly in the next lecture.</p>`
          : emptyState('🎉', 'Everyone participated', 'Every student answered at least one question.')}
      </div>
    </div>
    <div class="grid cols-2 mt">
      <div class="card"><h3>🏆 Top participants</h3>
        ${leaders.length ? leaders.map((s, i) => `
          <div class="leader"><span class="rank">#${i + 1}</span>${avatar(s.name, s.id)}
            <div class="grow"><b>${esc(s.name)}</b><div class="muted small-text">${s.answered} answers</div></div>
            <div style="width:160px">${progressRow(s.participation)}</div></div>`).join('')
          : emptyState('👥', 'No students', 'Enroll students from the Students page.')}
      </div>
      <div class="card"><h3>📝 Quiz averages</h3>
        ${stats.quizAverages.length ? stats.quizAverages.map(q => `
          <div class="leader"><div class="grow"><b>${esc(q.title)}</b> ${statusBadge(q.status)}
            <div class="muted small-text">Average ${fmtMarks(q.average)} / ${fmtMarks(q.totalMarks)}</div></div>
            <div style="width:160px">${progressRow(q.totalMarks ? (q.average / q.totalMarks) * 100 : 0)}</div></div>`).join('')
          : emptyState('📝', 'No quizzes yet', 'Create one from the Quizzes page.')}
      </div>
    </div>`;
}

// ----- Live lectures -----
async function lecturesPage(el) {
  el.innerHTML = `
    <div class="grid split">
      <div class="card">
        <div class="card-head"><h3>🎤 Lectures</h3><div class="right"><button class="btn primary small" id="new-lecture">+ New lecture</button></div></div>
        <div class="list" id="lecture-list"></div>
      </div>
      <div class="card" id="lecture-detail"></div>
    </div>`;
  $('#new-lecture').onclick = async () => {
    const s = await attempt(() => api('POST', `/api/courses/${state.courseId}/sessions`), 'Lecture created');
    if (s) { state.selectedSessionId = s.id; await loadLectures(); }
  };
  await loadLectures();
  every(3000, () => { if (!modalOpen()) loadLectures(); }); // answers come in live
}

async function loadLectures() {
  const sessions = await api('GET', `/api/courses/${state.courseId}/sessions`);
  if (!$('#lecture-list')) return;
  if (!sessions.some(s => s.id === state.selectedSessionId)) {
    const active = sessions.find(s => s.status === 'ACTIVE');
    state.selectedSessionId = (active || sessions[sessions.length - 1] || {}).id ?? null;
  }
  $('#lecture-list').innerHTML = sessions.length ? sessions.map(s => `
    <div class="list-item ${s.id === state.selectedSessionId ? 'selected' : ''}" data-id="${s.id}">
      <div class="row"><span class="title">${esc(s.name)}</span><span class="grow"></span>${statusBadge(s.status)}</div>
      <div class="muted small-text" style="margin:6px 0 8px">${fmtDate(s.startTime)} · ${s.questions.length} questions</div>
      ${progressRow(s.participation)}
    </div>`).join('') : emptyState('🎤', 'No lectures', 'Create your first lecture.');
  $$('#lecture-list .list-item').forEach(item => item.onclick = () => {
    state.selectedSessionId = Number(item.dataset.id);
    loadLectures();
  });
  renderLectureDetail(sessions.find(s => s.id === state.selectedSessionId));
}

function renderLectureDetail(session) {
  const box = $('#lecture-detail');
  if (!session) {
    box.innerHTML = emptyState('👈', 'Select a lecture', 'Pick a lecture on the left to manage its questions.');
    return;
  }
  const action = session.status === 'SCHEDULED'
    ? '<button class="btn green" id="start-lecture">▶ Start lecture</button>'
    : session.status === 'ACTIVE' ? `<a class="btn primary" href="#/room/${session.id}">🎥 Open lecture room</a>`
    : `<a class="btn" href="#/record/${session.id}">📄 Lecture record & PDF</a>`;
  box.innerHTML = `
    <div class="card-head">
      <div><h3 style="margin:0">${esc(session.name)} ${statusBadge(session.status)}</h3>
        <div class="muted small-text" style="margin-top:4px">${fmtDate(session.startTime)}</div></div>
      <div class="right">${session.status !== 'COMPLETED' ? '<button class="btn" id="add-q">+ Add question</button>' : ''}${action}</div>
    </div>
    ${session.status === 'SCHEDULED' ? '<p class="muted">You can prepare questions here before the lecture. Press <b>Start lecture</b> to open the lecture room with the board.</p>' : ''}
    ${session.status === 'ACTIVE' ? '<p class="muted">This lecture is running. Use the lecture room to write on the board and send questions with a timer.</p>' : ''}
    ${session.questions.length ? session.questions.map(q => `
      <div class="q-card ${q.status === 'ACTIVE' ? 'live-card' : ''}">
        <div class="row">${typeChip(q.type)}<span class="muted small-text">${marksLabel(q.marks)}</span><span class="grow"></span>${statusBadge(q.status)}</div>
        <div class="q-text">${esc(q.text)}</div>
        ${q.options ? `<div class="muted small-text" style="margin-bottom:10px">Options: ${q.options.map(esc).join(' · ')}</div>` : ''}
        <div class="progress-row">${progress(q.answered, q.enrolled, q.status === 'ACTIVE' ? 'green' : '')}
          <span class="small-text" style="width:110px;text-align:right"><b>${q.answered}</b> / ${q.enrolled} answered</span></div>
        <div class="q-foot">
          ${q.status === 'ACTIVE' ? `<button class="btn small" data-close-q="${q.id}">Close question</button>` : ''}
          <button class="btn small" data-answers="${q.id}">Answers & grading</button>
        </div>
      </div>`).join('') : emptyState('❓', 'No questions yet', 'Add questions you want to ask in this lecture.')}`;
  const start = $('#start-lecture'), end = $('#end-lecture'), add = $('#add-q');
  if (start) start.onclick = async () => {
    if (await attempt(() => api('POST', `/api/sessions/${session.id}/start`), 'Lecture started')) location.hash = `#/room/${session.id}`;
  };
  if (add) add.onclick = () => questionModal(`/api/sessions/${session.id}/questions`, loadLectures);
  $$('[data-close-q]', box).forEach(b => b.onclick = async () => {
    await attempt(() => api('POST', `/api/questions/${b.dataset.closeQ}/close`), 'Question closed');
    loadLectures();
  });
  $$('[data-answers]', box).forEach(b => b.onclick = () => answersModal(b.dataset.answers, loadLectures));
}

/** Form to create a question of any type; posts to the given address. */
function questionModal(postUrl, afterSave) {
  openModal({
    title: 'New question',
    body: `
      <div class="field"><label>Type</label>
        <select class="input" id="q-type"><option>Multiple Choice</option><option>True or False</option><option>Essay</option></select></div>
      <div class="field"><label>Question</label><textarea class="input" id="q-text" placeholder="Type the question"></textarea></div>
      <div class="field"><label>Marks</label><input class="input" id="q-marks" type="number" min="0.5" step="0.5" value="1"></div>
      <div id="q-mc">
        <div class="field"><label>Options <span class="muted">(select the correct one)</span></label>
          <div class="options" id="q-options"></div></div>
        <button class="btn small" id="q-add-option" type="button">+ Add option</button>
      </div>
      <div id="q-tf" hidden><div class="field"><label>Correct answer</label>
        <select class="input" id="q-tf-answer"><option value="true">True</option><option value="false">False</option></select></div></div>
      <div id="q-essay" hidden><p class="muted">You will grade essay answers yourself after students submit.</p></div>`,
    actions: [{
      label: 'Create question', primary: true,
      run: async modal => {
        const type = $('#q-type', modal).value;
        const options = $$('.opt-text', modal).map(i => i.value.trim()).filter(Boolean);
        const checked = $('input[name="correct"]:checked', modal);
        const correct = type === 'True or False' ? $('#q-tf-answer', modal).value
          : checked ? $(`.opt-text[data-i="${checked.value}"]`, modal).value.trim() : '';
        const saved = await attempt(() => api('POST', postUrl, {
          type, text: $('#q-text', modal).value, marks: $('#q-marks', modal).value, options, correctAnswer: correct,
        }), 'Question added');
        if (!saved) return false;
        afterSave();
        return true;
      },
    }],
    onOpen: modal => {
      let count = 0;
      const addOption = (value = '') => {
        const i = count++;
        const row = document.createElement('label');
        row.className = 'option';
        row.innerHTML = `<input type="radio" name="correct" value="${i}" ${i === 0 ? 'checked' : ''}>
          <input class="input opt-text" data-i="${i}" placeholder="Option ${i + 1}" value="${esc(value)}" style="border:0;padding:4px;box-shadow:none">`;
        $('#q-options', modal).appendChild(row);
      };
      for (let i = 0; i < 4; i++) addOption();
      $('#q-add-option', modal).onclick = () => addOption();
      $('#q-type', modal).onchange = e => {
        $('#q-mc', modal).hidden = e.target.value !== 'Multiple Choice';
        $('#q-tf', modal).hidden = e.target.value !== 'True or False';
        $('#q-essay', modal).hidden = e.target.value !== 'Essay';
      };
    },
  });
}

/** Every student's answer to one question, with grading. */
async function answersModal(questionId, afterChange) {
  const data = await attempt(() => api('GET', `/api/questions/${questionId}/responses`));
  if (!data) return;
  const q = data.question;
  const rows = data.responses.map(r => `
    <tr>
      <td><div class="person">${avatar(r.student, r.id)}<div><b>${esc(r.student)}</b><div class="muted small-text">${esc(r.regNumber)}</div></div></div></td>
      <td style="max-width:280px">${esc(r.answer)}</td>
      <td style="width:110px"><input class="input" type="number" min="0" max="${r.marks}" step="0.5" data-grade="${r.id}" value="${r.graded ? fmtMarks(r.grade) : ''}" placeholder="/${fmtMarks(r.marks)}"></td>
      <td><input class="input" data-feedback="${r.id}" value="${esc(r.feedback)}" placeholder="Feedback"></td>
      <td><button class="btn small primary" data-save="${r.id}">Save</button></td>
    </tr>`).join('');
  openModal({
    title: 'Answers & grading', wide: true,
    body: `
      <div class="row" style="margin-bottom:6px">${typeChip(q.type)}<span class="muted small-text">${marksLabel(q.marks)} · ${q.answered}/${q.enrolled} answered</span></div>
      <div class="q-text" style="font-weight:700;font-size:16px;margin-bottom:14px">${esc(q.text)}</div>
      ${q.type !== 'Essay' ? '<p class="muted small-text">Graded automatically. You can still change a grade.</p>' : ''}
      ${data.responses.length ? `<table class="table"><thead><tr><th>Student</th><th>Answer</th><th>Grade</th><th>Feedback</th><th></th></tr></thead><tbody>${rows}</tbody></table>`
        : emptyState('⏳', 'No answers yet', 'Answers appear here as students submit them.')}`,
    onOpen: modal => {
      $$('[data-save]', modal).forEach(b => b.onclick = async () => {
        const id = b.dataset.save;
        const ok = await attempt(() => api('POST', `/api/responses/${id}/grade`, {
          grade: $(`[data-grade="${id}"]`, modal).value,
          feedback: $(`[data-feedback="${id}"]`, modal).value,
        }), 'Grade saved');
        if (ok && afterChange) afterChange();
      });
    },
  });
}

// ----- Quizzes (instructor) -----
async function instructorQuizzesPage(el) {
  el.innerHTML = `
    <div class="row" style="margin-bottom:16px"><span class="muted">Create a quiz, add questions, then publish it. It closes automatically when the time is over.</span>
      <span class="grow"></span><button class="btn primary" id="new-quiz">+ New quiz</button></div>
    <div class="grid cols-2" id="quiz-grid"></div>`;
  $('#new-quiz').onclick = () => openModal({
    title: 'New quiz',
    body: `
      <div class="field"><label>Title</label><input class="input" id="qz-title" placeholder="Quiz 2: Interfaces"></div>
      <div class="field"><label>Description</label><input class="input" id="qz-desc" placeholder="Optional"></div>
      <div class="field"><label>Duration (minutes)</label><input class="input" id="qz-min" type="number" min="1" value="10"></div>`,
    actions: [{
      label: 'Create quiz', primary: true,
      run: async m => {
        const ok = await attempt(() => api('POST', `/api/courses/${state.courseId}/quizzes`, {
          title: $('#qz-title', m).value, description: $('#qz-desc', m).value, durationMinutes: $('#qz-min', m).value,
        }), 'Quiz created');
        if (!ok) return false;
        loadQuizzes();
        return true;
      },
    }],
  });
  await loadQuizzes();
  every(1000, tickCountdowns);
  every(5000, () => { if (!modalOpen()) loadQuizzes(); });
}

async function loadQuizzes() {
  const quizzes = await api('GET', `/api/courses/${state.courseId}/quizzes`);
  const grid = $('#quiz-grid');
  if (!grid) return;
  grid.innerHTML = quizzes.length ? quizzes.map(q => `
    <div class="card quiz-card">
      <div class="row"><h3 style="margin:0">${esc(q.title)}</h3><span class="grow"></span>${statusBadge(q.status)}</div>
      ${q.description ? `<div class="muted">${esc(q.description)}</div>` : ''}
      <div class="meta"><span>⏱️ ${q.durationMinutes} min</span><span>❓ ${q.questionCount} questions</span><span>🎯 ${marksLabel(q.totalMarks)}</span>
        ${q.status !== 'DRAFT' ? `<span>📊 avg ${fmtMarks(q.average)}</span>` : ''}</div>
      ${q.status === 'PUBLISHED' ? `<div>Time left: <span class="countdown" data-seconds="${q.remainingSeconds}">${mmss(q.remainingSeconds)}</span></div>` : ''}
      <div class="list">${q.questions.map((x, i) => `
        <div class="row small-text" style="border-top:1px solid #f1f2f5;padding-top:8px">
          <b>${i + 1}.</b><span class="grow">${esc(x.text)}</span>${typeChip(x.type)}
          ${q.status !== 'DRAFT' ? `<button class="btn small" data-answers="${x.id}">${x.answered}/${x.enrolled} answers</button>` : `<span class="muted">${marksLabel(x.marks)}</span>`}
        </div>`).join('')}</div>
      <div class="row wrap">
        ${q.status === 'DRAFT' ? `<button class="btn small" data-addq="${q.id}">+ Add question</button>
          <button class="btn small primary" data-publish="${q.id}">🚀 Publish</button>` : ''}
        ${q.status === 'PUBLISHED' ? `<button class="btn small danger" data-closequiz="${q.id}">Close now</button>` : ''}
        ${q.status !== 'DRAFT' ? `<a class="btn small" href="/api/quizzes/${q.id}/grades.csv?token=${state.token}">⬇ Grades CSV</a>` : ''}
      </div>
    </div>`).join('') : `<div class="card" style="grid-column:1/-1">${emptyState('📝', 'No quizzes yet', 'Create your first quiz.')}</div>`;
  $$('[data-addq]', grid).forEach(b => b.onclick = () => questionModal(`/api/quizzes/${b.dataset.addq}/questions`, loadQuizzes));
  $$('[data-publish]', grid).forEach(b => b.onclick = async () => {
    if (!confirm('Publish this quiz? The timer starts now and questions can no longer be added.')) return;
    await attempt(() => api('POST', `/api/quizzes/${b.dataset.publish}/publish`), 'Quiz published. The timer is running');
    loadQuizzes();
  });
  $$('[data-closequiz]', grid).forEach(b => b.onclick = async () => {
    await attempt(() => api('POST', `/api/quizzes/${b.dataset.closequiz}/close`), 'Quiz closed');
    loadQuizzes();
  });
  $$('[data-answers]', grid).forEach(b => b.onclick = () => answersModal(b.dataset.answers, loadQuizzes));
}

function tickCountdowns() {
  $$('.countdown[data-seconds]').forEach(el => {
    const s = Math.max(0, Number(el.dataset.seconds) - 1);
    el.dataset.seconds = s;
    el.textContent = mmss(s);
    el.classList.toggle('low', s <= 60);
  });
}

// ----- Students -----
async function studentsPage(el) {
  const stats = await api('GET', `/api/courses/${state.courseId}/stats`);
  const students = [...stats.studentsByParticipation].sort((a, b) => a.name.localeCompare(b.name));
  el.innerHTML = `
    <div class="card">
      <div class="card-head"><h3>👥 Enrolled students <span class="chip">${students.length}</span></h3>
        <div class="right"><button class="btn" id="enroll">Enroll existing</button><button class="btn primary" id="new-student">+ New student</button></div></div>
      ${students.length ? `<table class="table"><thead><tr><th>Student</th><th>Reg number</th><th>Email</th><th style="width:220px">Participation</th><th>Quiz total</th><th></th></tr></thead>
        <tbody>${students.map(s => `<tr>
          <td><div class="person">${avatar(s.name, s.id)}<b>${esc(s.name)}</b></div></td>
          <td>${esc(s.regNumber)}</td><td class="muted">${esc(s.email)}</td>
          <td>${progressRow(s.participation)}</td><td><b>${fmtMarks(s.quizTotal)}</b></td>
          <td><button class="btn small danger" data-remove="${s.id}" data-name="${esc(s.name)}">Remove</button></td></tr>`).join('')}</tbody></table>`
        : emptyState('👥', 'No students yet', 'Add a new student or enroll an existing one.')}
    </div>`;
  $('#new-student').onclick = () => openModal({
    title: 'New student',
    body: `
      <div class="field"><label>Full name</label><input class="input" id="s-name"></div>
      <div class="field"><label>Email</label><input class="input" id="s-email" type="email"></div>
      <div class="field"><label>Registration number</label><input class="input" id="s-reg"></div>
      <div class="field"><label>Password <span class="muted">(at least 6 characters)</span></label><input class="input" id="s-pass" type="password"></div>`,
    actions: [{
      label: 'Create & enroll', primary: true,
      run: async m => {
        const ok = await attempt(() => api('POST', `/api/courses/${state.courseId}/students`, {
          name: $('#s-name', m).value, email: $('#s-email', m).value, regNumber: $('#s-reg', m).value, password: $('#s-pass', m).value,
        }), 'Student added');
        if (!ok) return false;
        route();
        return true;
      },
    }],
  });
  $('#enroll').onclick = async () => {
    const available = await attempt(() => api('GET', `/api/courses/${state.courseId}/available-students`));
    if (!available) return;
    if (!available.length) return toast('Every student is already enrolled.');
    openModal({
      title: 'Enroll a student',
      body: `<div class="field"><label>Student</label><select class="input" id="enroll-id">
        ${available.map(s => `<option value="${s.id}">${esc(s.name)} (${esc(s.regNumber)})</option>`).join('')}</select></div>`,
      actions: [{
        label: 'Enroll', primary: true,
        run: async m => {
          const ok = await attempt(() => api('POST', `/api/courses/${state.courseId}/enroll`, { studentId: $('#enroll-id', m).value }), 'Student enrolled');
          if (ok) route();
          return Boolean(ok);
        },
      }],
    });
  };
  $$('[data-remove]').forEach(b => b.onclick = async () => {
    if (!confirm(`Remove ${b.dataset.name} from this course?`)) return;
    await attempt(() => api('POST', `/api/courses/${state.courseId}/unenroll`, { studentId: b.dataset.remove }), 'Student removed');
    route();
  });
}

// ----- Statistics -----
async function statisticsPage(el) {
  const stats = await api('GET', `/api/courses/${state.courseId}/stats`);
  const buckets = { high: 0, mid: 0, low: 0 };
  stats.studentsByParticipation.forEach(s => { buckets[s.participation >= 70 ? 'high' : s.participation >= 40 ? 'mid' : 'low']++; });
  el.innerHTML = `
    <div class="grid cols-4">
      ${statCard('📈', pct(stats.classParticipation), 'Class participation', 'indigo')}
      ${statCard('🟢', buckets.high, 'Active (70%+)', 'green')}
      ${statCard('🟡', buckets.mid, 'Medium (40–69%)', 'amber')}
      ${statCard('🔴', buckets.low, 'Low (under 40%)', 'rose')}
    </div>
    <div class="grid wide-left mt">
      <div class="card">
        <div class="card-head"><h3>Students <span class="muted small-text">lowest participation first</span></h3>
          <div class="right"><a class="btn small" href="/api/courses/${state.courseId}/participation.csv?token=${state.token}">⬇ Export CSV</a></div></div>
        <table class="table"><thead><tr><th>Student</th><th>Answered</th><th style="width:200px">Participation</th><th>✅ Right</th><th>❌ Wrong</th><th>⏰ Missed</th><th>Live marks</th><th>Quiz total</th></tr></thead>
          <tbody>${stats.studentsByParticipation.map(s => `<tr>
            <td><div class="person">${avatar(s.name, s.id)}<div><b>${esc(s.name)}</b><div class="muted small-text">${esc(s.regNumber)}</div></div></div></td>
            <td>${s.answered} / ${s.asked}</td><td>${progressRow(s.participation)}</td><td class="c-green">${s.correct}</td><td class="c-rose">${s.wrong}</td><td class="muted">${s.missed}</td><td><b>${fmtMarks(s.liveMarks)}</b> <span class="muted small-text">/ ${fmtMarks(s.liveMarksPossible)}</span></td><td><b>${fmtMarks(s.quizTotal)}</b></td></tr>`).join('')}</tbody></table>
      </div>
      <div class="card"><h3>Participation per lecture</h3>
        ${barChart(stats.sessions.map(s => ({ label: s.name, value: s.participation })))}
      </div>
    </div>`;
}

// ===================================================================
// Student pages
// ===================================================================
function ring(percent, color = 'var(--primary)') {
  const r = 64, c = 2 * Math.PI * r, off = c * (1 - Math.min(100, percent) / 100);
  return `<div class="ring"><svg width="150" height="150">
      <circle cx="75" cy="75" r="${r}" stroke="#eef0f4" stroke-width="14" fill="none"/>
      <circle cx="75" cy="75" r="${r}" stroke="${color}" stroke-width="14" fill="none" stroke-linecap="round"
        stroke-dasharray="${c}" stroke-dashoffset="${off}"/></svg>
    <div class="ring-text"><div><b>${pct(percent)}</b><span class="muted small-text">participation</span></div></div></div>`;
}

async function studentDashboard(el) {
  const [results, live, quizzes] = await Promise.all([
    api('GET', `/api/courses/${state.courseId}/my-results`),
    api('GET', `/api/courses/${state.courseId}/live`),
    api('GET', `/api/courses/${state.courseId}/quizzes`),
  ]);
  const openQuizzes = quizzes.filter(q => q.status === 'PUBLISHED' && !q.submitted);
  const color = { green: 'var(--green)', amber: 'var(--amber)', rose: 'var(--rose)' }[toneFor(results.participation)];
  el.innerHTML = `
    ${hero(`${greeting()}, ${state.user.name.split(' ')[0]} 👋`,
      live.questions.length ? `Your instructor is asking ${live.questions.length} question(s) right now. Your voice counts!`
        : live.lectureRunning ? 'Your lecture is live. Open it to follow the board and answer questions.'
        : `You answered ${results.answered} of ${results.asked} live questions in this course.`,
      `${live.lectureRunning ? '<a class="btn hero-btn" href="#/live">⚡ Join the lecture</a>' : ''}<a class="btn hero-btn ghost-light" href="#/results">🏆 My results</a>`,
      results.participation)}
    <div class="grid cols-4 mt">
      ${statCard('⚡', live.questions.length, 'Open live questions', live.questions.length ? 'rose' : 'sky')}
      ${statCard('✅', `${results.answered}/${results.asked}`, 'Questions answered', 'green')}
      ${statCard('📝', openQuizzes.length, 'Quizzes open now', 'violet')}
      ${statCard('🏆', fmtMarks(results.quizTotal), 'Quiz marks total', 'amber')}
    </div>
    <div class="grid cols-3 mt">
      <div class="card" style="text-align:center"><h3>Your participation</h3>${ring(results.participation, color)}
        <p class="muted">Class average: <b>${pct(results.classParticipation)}</b></p>
        <p class="small-text">${results.participation >= results.classParticipation ? '🎉 You are at or above the class average!' : '💪 Answer the next live question to catch up.'}</p></div>
      <div class="card" style="grid-column: span 2">
        <div class="card-head"><h3>⚡ Live now</h3><div class="right"><a class="btn small primary" href="#/live">Go to live questions</a></div></div>
        ${live.questions.length ? live.questions.map(q => `<div class="leader">${typeChip(q.type)}<span class="grow">${esc(q.text)}</span><span class="badge green pulse">Open</span></div>`).join('')
          : emptyState(live.lectureRunning ? '✅' : '😴', live.lectureRunning ? 'All caught up' : 'No lecture right now',
            live.lectureRunning ? 'Wait for the next question from your instructor.' : 'Questions appear here when your instructor asks them.')}
        ${openQuizzes.length ? `<div class="mt"><b>📝 Open quizzes:</b> ${openQuizzes.map(q => `<a class="chip violet" href="#/quizzes">${esc(q.title)}</a>`).join(' ')}</div>` : ''}
      </div>
    </div>`;
  every(4000, () => { if (state.page === 'dashboard') refreshLiveBadge(); });
}

async function refreshLiveBadge() {
  const live = await api('GET', `/api/courses/${state.courseId}/live`).catch(() => null);
  const badge = $('#nav-badge-live');
  if (!live || !badge) return;
  badge.hidden = live.questions.length === 0;
  badge.textContent = live.questions.length;
}

// ----- Live questions (student) -----
function answerInput(q) {
  if (q.type === 'Multiple Choice') {
    return `<div class="options">${q.options.map(o => `
      <label class="option"><input type="radio" name="a-${q.id}" value="${esc(o)}"> ${esc(o)}</label>`).join('')}</div>`;
  }
  if (q.type === 'True or False') {
    return `<div class="options tf">
      <label class="option"><input type="radio" name="a-${q.id}" value="true"> ✔ True</label>
      <label class="option"><input type="radio" name="a-${q.id}" value="false"> ✘ False</label></div>`;
  }
  return `<textarea class="input" name="a-${q.id}" placeholder="Write your answer here"></textarea>`;
}

function bindAnswerInputs(root) {
  $$('.option input', root).forEach(input => input.onchange = () => {
    $$(`input[name="${input.name}"]`, root).forEach(i => i.closest('.option').classList.toggle('checked', i.checked));
  });
}

function readAnswer(card) {
  const checked = $('input[type="radio"]:checked', card);
  if (checked) return checked.value;
  const text = $('textarea', card);
  return text ? text.value.trim() : '';
}

// ----- Quizzes (student) -----
async function studentQuizzesPage(el) {
  const take = location.hash.match(/#\/quizzes\/take\/(\d+)/);
  if (take) return takeQuiz(el, Number(take[1]));
  const quizzes = await api('GET', `/api/courses/${state.courseId}/quizzes`);
  el.innerHTML = quizzes.length ? `<div class="grid cols-2">${quizzes.map(q => `
    <div class="card quiz-card">
      <div class="row"><h3 style="margin:0">${esc(q.title)}</h3><span class="grow"></span>${statusBadge(q.status)}</div>
      ${q.description ? `<div class="muted">${esc(q.description)}</div>` : ''}
      <div class="meta"><span>⏱️ ${q.durationMinutes} min</span><span>❓ ${q.questionCount} questions</span><span>🎯 ${marksLabel(q.totalMarks)}</span></div>
      ${q.submitted ? `<div><b>Your score:</b> ${fmtMarks(q.score)} / ${fmtMarks(q.totalMarks)} ${q.fullyGraded ? '' : '<span class="muted small-text">(essay not graded yet)</span>'}
          ${progress(q.score, q.totalMarks, 'green')}</div>`
        : q.status === 'PUBLISHED' ? `<div class="row">Time left: <span class="countdown" data-seconds="${q.remainingSeconds}">${mmss(q.remainingSeconds)}</span>
          <span class="grow"></span><a class="btn primary" href="#/quizzes/take/${q.id}">Start quiz →</a></div>`
        : '<div class="muted">This quiz is closed.</div>'}
    </div>`).join('')}</div>`
    : `<div class="card">${emptyState('📝', 'No quizzes yet', 'Quizzes appear here when your instructor publishes them.')}</div>`;
  every(1000, tickCountdowns);
}

async function takeQuiz(el, quizId) {
  let quiz;
  try {
    quiz = await api('GET', `/api/quizzes/${quizId}/take`);
  } catch (e) {
    toast(e.message, 'error');
    location.hash = '#/quizzes';
    return;
  }
  setSubtitle('Answer what you can. Unanswered questions get 0. The quiz is submitted automatically when time is over.');
  el.innerHTML = `
    <div class="quiz-take-head"><h2>${esc(quiz.title)}</h2><span class="chip">${marksLabel(quiz.totalMarks)}</span>
      <span class="countdown" id="quiz-clock" data-seconds="${quiz.remainingSeconds}">⏱ ${mmss(quiz.remainingSeconds)}</span></div>
    ${quiz.questions.map((q, i) => `
      <div class="card q-card" data-q="${q.id}">
        <div class="row"><b>Question ${i + 1}</b>${typeChip(q.type)}<span class="grow"></span><span class="muted small-text">${marksLabel(q.marks)}</span></div>
        <div class="q-text">${esc(q.text)}</div>${answerInput(q)}
      </div>`).join('')}
    <div class="row mt"><span class="grow"></span><button class="btn primary" id="submit-quiz">Submit quiz</button></div>`;
  bindAnswerInputs(el);
  let sent = false;
  const submit = async auto => {
    if (sent) return;
    sent = true;
    const answers = {};
    $$('[data-q]', el).forEach(card => { answers[card.dataset.q] = readAnswer(card); });
    const r = await attempt(() => api('POST', `/api/quizzes/${quizId}/submit`, { answers }));
    if (r) toast(`${auto ? 'Time is over! ' : ''}${r.submittedAnswers} answer(s) submitted.`, 'success');
    location.hash = '#/quizzes';
  };
  $('#submit-quiz').onclick = () => { if (confirm('Submit your answers? You cannot change them later.')) submit(false); };
  every(1000, () => {
    const clock = $('#quiz-clock');
    if (!clock) return;
    const s = Math.max(0, Number(clock.dataset.seconds) - 1);
    clock.dataset.seconds = s;
    clock.textContent = `⏱ ${mmss(s)}`;
    clock.classList.toggle('low', s <= 60);
    if (s === 0) submit(true);
  });
}

// ----- Results (student) -----
async function resultsPage(el) {
  const r = await api('GET', `/api/courses/${state.courseId}/my-results`);
  el.innerHTML = `
    <div class="grid cols-3">
      ${statCard('📈', pct(r.participation), 'My participation', toneFor(r.participation) === 'green' ? 'green' : 'amber')}
      ${statCard('👥', pct(r.classParticipation), 'Class average', 'indigo')}
      ${statCard('🏆', fmtMarks(r.quizTotal), 'Quiz marks total', 'violet')}
    </div>
    <div class="card mt"><h3>📋 My answers</h3>
      ${r.answers.length ? `<table class="table"><thead><tr><th>Where</th><th>Question</th><th>My answer</th><th>Grade</th><th>Feedback</th></tr></thead>
        <tbody>${r.answers.map(a => `<tr>
          <td><span class="chip">${esc(a.where)}</span></td><td>${esc(a.question)}</td><td>${esc(a.answer)}</td>
          <td>${a.graded ? `<span class="badge ${a.grade >= a.marks ? 'green' : a.grade > 0 ? 'amber' : 'rose'}">${fmtMarks(a.grade)} / ${fmtMarks(a.marks)}</span>` : '<span class="badge gray">Not graded</span>'}</td>
          <td class="muted">${esc(a.feedback)}</td></tr>`).join('')}</tbody></table>`
        : emptyState('🗒️', 'No answers yet', 'Your answers and grades will appear here.')}
    </div>`;
}

// ===================================================================
// ===================================================================
// Creative extras: theme, hero banner, confetti
// ===================================================================
function setTheme(theme) {
  document.documentElement.dataset.theme = theme;
  localStorage.setItem('fc_theme', theme);
}
setTheme(localStorage.getItem('fc_theme') || 'light');

function greeting() {
  const h = new Date().getHours();
  return h < 12 ? 'Good morning' : h < 18 ? 'Good afternoon' : 'Good evening';
}

/** Big colourful banner at the top of the dashboards. */
function hero(title, text, buttons, percent, extra = '') {
  const r = 46, c = 2 * Math.PI * r, off = c * (1 - Math.min(100, percent || 0) / 100);
  return `<div class="hero">
    <div class="hero-blob b1"></div><div class="hero-blob b2"></div>
    <div class="hero-text">
      <div class="hero-course">${esc(course().name)}</div>
      <h2>${esc(title)}</h2><p>${esc(text)}</p>
      ${extra ? `<div class="hero-badges">${extra}</div>` : ''}
      <div class="row wrap">${buttons}</div>
    </div>
    <div class="hero-ring"><svg width="120" height="120" viewBox="0 0 120 120">
        <circle cx="60" cy="60" r="${r}" stroke="rgba(255,255,255,.18)" stroke-width="12" fill="none"/>
        <circle cx="60" cy="60" r="${r}" stroke="#fff" stroke-width="12" fill="none" stroke-linecap="round"
          stroke-dasharray="${c}" stroke-dashoffset="${off}" transform="rotate(-90 60 60)"/></svg>
      <div><b>${pct(percent)}</b><span>participation</span></div></div>
  </div>`;
}

function confetti(count = 120) {
  const colors = ['#4f46e5', '#f43f5e', '#10b981', '#f59e0b', '#0ea5e9', '#8b5cf6', '#ec4899'];
  const layer = document.createElement('div');
  layer.className = 'confetti';
  for (let i = 0; i < count; i++) {
    const piece = document.createElement('i');
    piece.style.left = `${Math.random() * 100}%`;
    piece.style.background = colors[i % colors.length];
    piece.style.animationDelay = `${Math.random() * 0.6}s`;
    piece.style.animationDuration = `${2.2 + Math.random() * 1.6}s`;
    piece.style.transform = `rotate(${Math.random() * 360}deg)`;
    layer.appendChild(piece);
  }
  document.body.appendChild(layer);
  setTimeout(() => layer.remove(), 4500);
}

// ===================================================================
// Whiteboard (shared by the instructor room, the student room and the record)
// ===================================================================
const BOARD_RATIO = 9 / 16;
const PEN_COLORS = ['#111827', '#2563eb', '#dc2626', '#059669', '#d97706', '#7c3aed'];

/** Draws a list of strokes on a canvas. Widths are for a 1000px wide board. */
function paintStrokes(ctx, strokes, w, h) {
  ctx.lineCap = 'round';
  ctx.lineJoin = 'round';
  for (const st of strokes) {
    const p = st.points;
    ctx.strokeStyle = st.color;
    ctx.fillStyle = st.color;
    ctx.lineWidth = st.width * (w / 1000);
    if (p.length === 2) {
      ctx.beginPath(); ctx.arc(p[0] * w, p[1] * h, ctx.lineWidth / 2, 0, Math.PI * 2); ctx.fill();
      continue;
    }
    ctx.beginPath();
    ctx.moveTo(p[0] * w, p[1] * h);
    for (let i = 2; i < p.length; i += 2) ctx.lineTo(p[i] * w, p[i + 1] * h);
    ctx.stroke();
  }
}

/**
 * A live whiteboard. The instructor can draw; students only watch.
 * Both ask the server every second for new strokes, so everyone sees the same board.
 */
function createBoard(box, sessionId, editable) {
  box.innerHTML = `<canvas class="board-canvas"></canvas><div class="board-page" id="board-page"></div>`;
  const canvas = $('canvas', box);
  const ctx = canvas.getContext('2d');
  const board = { page: 1, pages: 1, strokes: [], color: PEN_COLORS[0], width: 4, busy: false };
  let current = null;

  function size() {
    const w = box.clientWidth, h = Math.round(w * BOARD_RATIO), dpr = window.devicePixelRatio || 1;
    canvas.style.height = `${h}px`;
    canvas.width = w * dpr; canvas.height = h * dpr;
    ctx.setTransform(dpr, 0, 0, dpr, 0, 0);
    redraw();
  }
  function redraw() {
    const w = canvas.width / (window.devicePixelRatio || 1), h = canvas.height / (window.devicePixelRatio || 1);
    ctx.clearRect(0, 0, w, h);
    paintStrokes(ctx, current ? [...board.strokes, current] : board.strokes, w, h);
    const label = $('#board-page', box);
    if (label) label.textContent = `Page ${board.page} / ${board.pages}`;
  }
  async function sync(full) {
    if (board.busy) return;
    board.busy = true;
    try {
      let from = full ? 0 : board.strokes.length;
      let r = await api('GET', `/api/sessions/${sessionId}/board/${board.page}/from/${from}`);
      if (r.pages !== board.pages || (!editable && r.pages > board.page)) {
        board.pages = r.pages;
        if (r.pages > board.page) { // a new page was opened: follow it
          board.page = r.pages; board.strokes = [];
          r = await api('GET', `/api/sessions/${sessionId}/board/${board.page}/from/0`);
          from = 0;
        }
      }
      if (r.total < board.strokes.length) { // undo or clear happened: reload the page
        r = await api('GET', `/api/sessions/${sessionId}/board/${board.page}/from/0`);
        from = 0;
      }
      board.strokes = from === 0 ? r.strokes : board.strokes.concat(r.strokes);
      redraw();
    } catch (e) { /* try again next second */ } finally { board.busy = false; }
  }

  if (editable) {
    const pos = e => {
      const rect = canvas.getBoundingClientRect();
      return [Math.min(1, Math.max(0, (e.clientX - rect.left) / rect.width)),
              Math.min(1, Math.max(0, (e.clientY - rect.top) / rect.height))];
    };
    canvas.onpointerdown = e => {
      canvas.setPointerCapture(e.pointerId);
      current = { color: board.color, width: board.width, points: pos(e) };
      redraw();
    };
    canvas.onpointermove = e => {
      if (!current) return;
      const [x, y] = pos(e), p = current.points;
      if (Math.abs(p[p.length - 2] - x) + Math.abs(p[p.length - 1] - y) < 0.002) return;
      p.push(x, y);
      redraw();
    };
    canvas.onpointerup = canvas.onpointercancel = async () => {
      if (!current) return;
      const stroke = current;
      current = null;
      let pts = stroke.points.map(v => Math.round(v * 10000) / 10000);
      while (pts.length > 4000) pts = pts.filter((_, i) => i % 4 < 2); // keep every other point
      stroke.points = pts;
      board.strokes.push(stroke);
      redraw();
      await api('POST', `/api/sessions/${sessionId}/board/stroke`, stroke).catch(e => toast(e.message, 'error'));
    };
  }

  board.setColor = c => { board.color = c; };
  board.setWidth = w => { board.width = w; };
  board.undo = async () => { await attempt(() => api('POST', `/api/sessions/${sessionId}/board/undo`)); await sync(true); };
  board.clear = async () => { await attempt(() => api('POST', `/api/sessions/${sessionId}/board/clear`)); await sync(true); };
  board.newPage = async () => {
    const r = await attempt(() => api('POST', `/api/sessions/${sessionId}/board/page`));
    if (r) { board.page = r.page; board.pages = r.page; board.strokes = []; redraw(); }
  };
  board.goTo = async n => {
    if (n < 1 || n > board.pages) return;
    board.page = n; board.strokes = []; redraw(); await sync(true);
  };
  board.sync = sync;
  window.addEventListener('resize', size);
  state.cleanups.push(() => window.removeEventListener('resize', size));
  size();
  sync(true);
  every(1000, () => sync(false));
  return board;
}

/** Turns a saved board page into a picture (used in the lecture record / PDF). */
function boardImage(strokes, width = 1000) {
  const c = document.createElement('canvas');
  c.width = width; c.height = Math.round(width * BOARD_RATIO);
  const ctx = c.getContext('2d');
  ctx.fillStyle = '#fff'; ctx.fillRect(0, 0, c.width, c.height);
  paintStrokes(ctx, strokes, c.width, c.height);
  return c.toDataURL('image/png');
}

// ===================================================================
// Shared pieces for questions
// ===================================================================
const OPTION_COLORS = ['#6366f1', '#f43f5e', '#10b981', '#f59e0b', '#0ea5e9', '#a855f7'];
const RESULT_INFO = {
  CORRECT: { icon: '✅', label: 'Right', cls: 'green' },
  WRONG: { icon: '❌', label: 'Wrong', cls: 'rose' },
  PARTIAL: { icon: '🟡', label: 'Partly right', cls: 'amber' },
  PENDING: { icon: '📝', label: 'To grade', cls: 'sky' },
  NOT_ANSWERED: { icon: '⏰', label: 'No answer', cls: 'gray' },
  WAITING: { icon: '⏳', label: 'Thinking', cls: 'gray' },
};

function timerRing(remaining, total, size = 92) {
  const r = size / 2 - 8, c = 2 * Math.PI * r, frac = total ? Math.max(0, remaining) / total : 0;
  const color = remaining <= 5 ? '#f43f5e' : remaining <= 10 ? '#f59e0b' : '#6366f1';
  return `<div class="timer-ring" style="width:${size}px;height:${size}px">
    <svg width="${size}" height="${size}"><circle cx="${size / 2}" cy="${size / 2}" r="${r}" stroke="rgba(127,127,127,.18)" stroke-width="8" fill="none"/>
      <circle cx="${size / 2}" cy="${size / 2}" r="${r}" stroke="${color}" stroke-width="8" fill="none" stroke-linecap="round"
        stroke-dasharray="${c}" stroke-dashoffset="${c * (1 - frac)}" transform="rotate(-90 ${size / 2} ${size / 2})"/></svg>
    <b style="color:${color}">${Math.ceil(Math.max(0, remaining))}</b></div>`;
}

/** Distribution bars; the right option is marked when showCorrect is true. */
function distributionBars(q, showCorrect = true) {
  if (!q.distribution.length) return '<p class="muted small-text">✍️ Essay question: you grade the answers yourself.</p>';
  const most = Math.max(1, ...q.distribution.map(d => d.count));
  return `<div class="dist">${q.distribution.map((d, i) => {
    const right = showCorrect && q.correctAnswer && d.option.toLowerCase() === q.correctAnswer.toLowerCase();
    return `<div class="dist-row ${right ? 'right' : ''}"><span class="dist-key" style="background:${OPTION_COLORS[i % 6]}">${String.fromCharCode(65 + i)}</span>
      <span class="dist-label">${esc(d.option)} ${right ? '✔' : ''}</span>
      <div class="dist-bar"><div style="width:${(d.count / most) * 100}%;background:${OPTION_COLORS[i % 6]}"></div></div><b>${d.count}</b></div>`;
  }).join('')}</div>`;
}

function peopleChips(q) {
  return `<div class="people">${q.people.map(p => {
    const live = q.status === 'ACTIVE';
    const info = live ? (p.answer ? { icon: '✔', cls: 'indigo' } : { icon: '⏳', cls: 'gray' }) : RESULT_INFO[p.result];
    return `<span class="person-chip ${info.cls}" title="${esc(p.answer || 'no answer')}">${info.icon} ${esc(p.name)}</span>`;
  }).join('')}</div>`;
}

// ===================================================================
// Instructor: lecture room (board + quick timed questions + live results)
// ===================================================================
async function instructorRoomPage(el) {
  const sessionId = state.param;
  let room = await api('GET', `/api/sessions/${sessionId}/room`);
  if (room.status !== 'ACTIVE') { location.hash = `#/record/${sessionId}`; return; }
  setSubtitle(`${course().name} · ${room.name} · live now`);
  const timerChoices = [15, 30, 60, 120, 0];
  el.innerHTML = `
    <div class="room">
      <div class="room-main">
        <div class="card board-card">
          <div class="board-tools">
            ${PEN_COLORS.map((c, i) => `<button class="swatch ${i === 0 ? 'on' : ''}" data-color="${c}" style="background:${c}" title="Pen colour"></button>`).join('')}
            <span class="tool-sep"></span>
            ${[3, 6, 12].map((w, i) => `<button class="pen-size ${i === 0 ? 'on' : ''}" data-width="${w}" title="Pen size"><i style="width:${w + 2}px;height:${w + 2}px"></i></button>`).join('')}
            <button class="pen-size" data-width="40" data-eraser="1" title="Eraser">🧽</button>
            <span class="tool-sep"></span>
            <button class="btn small" id="b-undo">↶ Undo</button>
            <button class="btn small" id="b-clear">🗑 Clear page</button>
            <span class="grow"></span>
            <button class="btn small" id="b-prev">‹</button><button class="btn small" id="b-next">›</button>
            <button class="btn small primary" id="b-new">+ New page</button>
          </div>
          <div class="board" id="board"></div>
        </div>
        <div class="card mt"><div class="card-head"><h3>🗂 Questions in this lecture</h3>
          <div class="right"><a class="btn small" href="#/record/${sessionId}">📄 Record</a>
            <button class="btn small danger" id="end-lecture">■ End lecture</button></div></div>
          <div id="history"></div></div>
      </div>
      <div class="room-side">
        <div class="card" id="live-result"></div>
        <div class="card composer mt">
          <h3>⚡ Ask the class</h3>
          <div class="seg" id="c-type">
            <button data-type="True or False" class="on">True / False</button>
            <button data-type="Multiple Choice">Choices</button>
            <button data-type="Essay">Written</button></div>
          <textarea class="input" id="c-text" rows="2" placeholder="Type the question… e.g. A class can extend two classes."></textarea>
          <div id="c-tf" class="tf-pick"><span class="muted small-text">Right answer:</span>
            <label class="option checked"><input type="radio" name="c-tf" value="true" checked> True</label>
            <label class="option"><input type="radio" name="c-tf" value="false"> False</label></div>
          <div id="c-mc" hidden>
            ${[0, 1, 2, 3].map(i => `<label class="option mc-opt"><input type="radio" name="c-correct" value="${i}" ${i === 0 ? 'checked' : ''}>
              <span class="dist-key" style="background:${OPTION_COLORS[i]}">${String.fromCharCode(65 + i)}</span>
              <input class="input c-opt" placeholder="Option ${String.fromCharCode(65 + i)}${i > 1 ? ' (optional)' : ''}"></label>`).join('')}
            <p class="muted small-text">Tick the right option.</p></div>
          <div class="c-row"><span class="muted small-text">⏱ Timer</span>
            <div class="chips" id="c-timer">${timerChoices.map(t => `<button data-sec="${t}" class="${t === 30 ? 'on' : ''}">${t ? (t >= 60 ? `${t / 60} min` : `${t}s`) : 'No timer'}</button>`).join('')}</div></div>
          <div class="c-row"><span class="muted small-text">👥 Send to</span>
            <div class="chips" id="c-to"><button data-to="all" class="on">Everyone</button><button data-to="some">Choose students</button></div></div>
          <div id="c-students" class="pick-students" hidden>${room.students.map(s => `
            <label><input type="checkbox" value="${s.id}"> ${esc(s.name)}</label>`).join('')}</div>
          <div class="c-row"><span class="muted small-text">Marks</span><input class="input" id="c-marks" type="number" min="0.5" step="0.5" value="1" style="width:90px"></div>
          <button class="btn primary block" id="c-send">🚀 Send question</button>
          ${room.questions.some(q => q.status === 'DRAFT') ? `<div class="prepared"><div class="muted small-text" style="margin:12px 0 6px">Prepared questions (uses the timer and students above)</div>
            ${room.questions.filter(q => q.status === 'DRAFT').map(q => `<div class="prep-item">${typeChip(q.type)}<span class="grow">${esc(q.text)}</span>
              <button class="btn small" data-send="${q.id}">Send</button></div>`).join('')}</div>` : ''}
        </div>
      </div>
    </div>`;

  const board = createBoard($('#board'), sessionId, true);
  $$('.swatch', el).forEach(b => b.onclick = () => {
    $$('.swatch', el).forEach(x => x.classList.remove('on')); b.classList.add('on'); board.setColor(b.dataset.color);
    $$('[data-eraser]', el).forEach(x => x.classList.remove('on'));
    if ($('.pen-size.on', el) === null) $$('.pen-size', el)[0].classList.add('on');
    board.setWidth(Number($('.pen-size.on', el).dataset.width));
  });
  $$('.pen-size', el).forEach(b => b.onclick = () => {
    $$('.pen-size', el).forEach(x => x.classList.remove('on')); b.classList.add('on');
    board.setWidth(Number(b.dataset.width));
    if (b.dataset.eraser) board.setColor('#ffffff'); else board.setColor($('.swatch.on', el).dataset.color);
  });
  $('#b-undo').onclick = () => board.undo();
  $('#b-clear').onclick = () => board.clear();
  $('#b-new').onclick = () => board.newPage();
  $('#b-prev').onclick = () => board.goTo(board.page - 1);
  $('#b-next').onclick = () => board.goTo(board.page + 1);
  $('#end-lecture').onclick = async () => {
    if (await attempt(() => api('POST', `/api/sessions/${sessionId}/end`), 'Lecture ended and saved')) location.hash = `#/record/${sessionId}`;
  };

  // composer
  let type = 'True or False', seconds = 30, toAll = true;
  const pick = (box, fn) => $$('button', box).forEach(b => b.onclick = () => { $$('button', box).forEach(x => x.classList.remove('on')); b.classList.add('on'); fn(b); });
  pick($('#c-type'), b => { type = b.dataset.type; $('#c-tf').hidden = type !== 'True or False'; $('#c-mc').hidden = type !== 'Multiple Choice'; });
  pick($('#c-timer'), b => { seconds = Number(b.dataset.sec); });
  pick($('#c-to'), b => { toAll = b.dataset.to === 'all'; $('#c-students').hidden = toAll; });
  $$('.tf-pick .option', el).forEach(l => l.onclick = () => { $$('.tf-pick .option', el).forEach(x => x.classList.remove('checked')); l.classList.add('checked'); });
  const audience = () => {
    if (toAll) return [];
    const ids = $$('#c-students input:checked').map(i => Number(i.value));
    if (!ids.length) throw new Error('Choose at least one student, or send to everyone.');
    return ids;
  };
  $('#c-send').onclick = async () => {
    let body;
    try {
      const studentIds = audience();
      const text = $('#c-text').value.trim();
      if (!text) throw new Error('Write the question first.');
      body = { type, text, marks: $('#c-marks').value, seconds, studentIds, options: [], correctAnswer: '' };
      if (type === 'True or False') body.correctAnswer = $('input[name="c-tf"]:checked').value;
      if (type === 'Multiple Choice') {
        const opts = $$('.c-opt').map(i => i.value.trim());
        const idx = Number($('input[name="c-correct"]:checked').value);
        body.correctAnswer = opts[idx];
        body.options = opts.filter(Boolean);
        if (!body.correctAnswer) throw new Error('The ticked option is empty.');
      }
    } catch (e) { return toast(e.message, 'error'); }
    const r = await attempt(() => api('POST', `/api/sessions/${sessionId}/ask`, body),
      toAll ? 'Sent to every student' : `Sent to ${body.studentIds.length} student(s)`);
    if (r) { $('#c-text').value = ''; $$('.c-opt').forEach(i => { i.value = ''; }); refresh(); }
  };
  $$('[data-send]', el).forEach(b => b.onclick = async () => {
    let studentIds;
    try { studentIds = audience(); } catch (e) { return toast(e.message, 'error'); }
    if (await attempt(() => api('POST', `/api/questions/${b.dataset.send}/activate`, { seconds, studentIds }), 'Question sent')) {
      b.closest('.prep-item').remove(); refresh();
    }
  });

  let lastSig = '';
  function renderResults() {
    const asked = room.asked;
    const live = asked.filter(q => q.status === 'ACTIVE');
    const focus = live[live.length - 1] || asked[asked.length - 1];
    const box = $('#live-result');
    if (!box) return;
    if (!focus) {
      box.innerHTML = emptyState('🎯', 'No question yet', 'Write a question above and press Send. It pops up on every student\'s screen with the timer.');
    } else {
      const t = focus.totals, done = focus.status !== 'ACTIVE';
      box.innerHTML = `
        <div class="row"><h3 style="margin:0">${done ? '📊 Results' : '🔴 Live'}</h3><span class="grow"></span>
          ${!done && focus.hasTimer ? `<span id="focus-timer" data-left="${focus.remainingSeconds}" data-total="${focus.totalSeconds}">${timerRing(focus.remainingSeconds, focus.totalSeconds, 64)}</span>` : ''}
          ${!done ? `<button class="btn small" data-stop="${focus.id}">Stop now</button>` : ''}</div>
        <div class="q-text">${esc(focus.text)}</div>
        <div class="muted small-text">${focus.forEveryone ? 'Sent to everyone' : `Sent to ${focus.targets.map(esc).join(', ')}`}</div>
        <div class="big-count"><b>${focus.answered}</b> / ${focus.enrolled} answered</div>
        ${progress(focus.answered, focus.enrolled, 'green')}
        ${done && focus.distribution.length ? `<div class="totals"><span class="c-green">✅ ${t.CORRECT} right</span><span class="c-rose">❌ ${t.WRONG} wrong</span><span class="muted">⏰ ${t.NOT_ANSWERED} no answer</span></div>` : ''}
        ${done && !focus.distribution.length ? `<div class="totals"><span>📝 ${t.PENDING} to grade</span><button class="btn small" data-grade-q="${focus.id}">Grade answers</button></div>` : ''}
        <div class="mt">${distributionBars(focus, done)}</div>
        ${peopleChips(focus)}`;
    }
    $('#history').innerHTML = asked.length ? `<table class="table"><thead><tr><th>#</th><th>Question</th><th>Timer</th><th>Answered</th><th>✅</th><th>❌</th><th>⏰</th><th></th></tr></thead><tbody>
      ${asked.map((q, i) => `<tr><td>${i + 1}</td><td>${typeChip(q.type)} ${esc(q.text)}${q.forEveryone ? '' : ` <span class="chip">👤 ${q.targets.length}</span>`}</td>
        <td>${q.status === 'ACTIVE' ? '<span class="badge green pulse">Live</span>' : 'Closed'}</td>
        <td>${q.answered}/${q.enrolled}</td><td class="c-green">${q.totals.CORRECT}</td><td class="c-rose">${q.totals.WRONG}</td><td class="muted">${q.totals.NOT_ANSWERED}</td>
        <td>${q.type === 'Essay' ? `<button class="btn small" data-grade-q="${q.id}">Grade</button>` : ''}</td></tr>`).join('')}</tbody></table>`
      : '<p class="muted">Questions you send appear here with who answered right and wrong.</p>';
    $$('[data-stop]').forEach(b => b.onclick = async () => { await attempt(() => api('POST', `/api/questions/${b.dataset.stop}/close`), 'Question closed'); refresh(); });
    $$('[data-grade-q]').forEach(b => b.onclick = () => answersModal(b.dataset.gradeQ, refresh));
  }
  async function refresh() {
    const r = await api('GET', `/api/sessions/${sessionId}/room`).catch(() => null);
    if (!r || state.page !== 'room') return;
    room = r;
    const sig = JSON.stringify(r.asked.map(q => [q.id, q.status, q.answered, q.totals]));
    if (sig !== lastSig) { lastSig = sig; renderResults(); }
  }
  renderResults();
  every(1000, refresh);
  every(250, () => tickRing('#focus-timer'));
}

/** Counts a timer ring down on the screen between two server refreshes. */
function tickRing(sel) {
  const t = $(sel);
  if (!t) return;
  const left = Math.max(0, Number(t.dataset.left) - 0.25);
  t.dataset.left = left;
  const size = Number(t.dataset.size) || 64;
  t.innerHTML = timerRing(left, Number(t.dataset.total), size);
}

// ===================================================================
// Student: live lecture (board + question pops up like a slide)
// ===================================================================
async function studentRoomPage(el) {
  const first = await api('GET', `/api/courses/${state.courseId}/room`);
  if (!first.lectureRunning) {
    el.innerHTML = `<div class="card">${emptyState('😴', 'No lecture right now', 'When your instructor starts the lecture, the board and the questions appear here by themselves.')}</div>`;
    every(3000, async () => {
      const r = await api('GET', `/api/courses/${state.courseId}/room`).catch(() => null);
      if (r && r.lectureRunning && state.page === 'live') route();
    });
    return;
  }
  setSubtitle(`${course().name} · ${first.session} · live now`);
  el.innerHTML = `
    <div class="card board-card student-board"><div class="row" style="margin-bottom:10px"><span class="badge green pulse">Live</span>
      <b>${esc(first.session)}</b><span class="grow"></span><span class="muted small-text">The board updates as your instructor writes</span></div>
      <div class="board" id="board"></div></div>
    <div class="card mt"><h3>📋 My answers in this lecture</h3><div id="my-results"></div></div>
    <div id="slide"></div>`;
  createBoard($('#board'), first.sessionId, false);

  const seenKey = `fc_seen_${state.user.id}`;
  const seen = new Set(JSON.parse(localStorage.getItem(seenKey) || '[]'));
  first.myResults.filter(r => r.result !== 'WAITING').forEach(r => seen.add(r.id)); // old results: do not pop up again
  const saveSeen = () => localStorage.setItem(seenKey, JSON.stringify([...seen]));
  saveSeen();
  let shown = null;      // id of the question on the slide
  let sent = new Set();  // answered, waiting for the result

  function renderMine(list) {
    $('#my-results').innerHTML = list.length ? `<div class="people">${list.map(r => {
      const info = r.result === 'WAITING' ? { icon: '⏳', cls: 'indigo', label: 'Waiting' } : RESULT_INFO[r.result];
      return `<span class="person-chip ${info.cls}" title="${esc(r.text)}">${info.icon} ${esc(r.text.length > 40 ? r.text.slice(0, 40) + '…' : r.text)}</span>`;
    }).join('')}</div>` : '<p class="muted">No questions yet. Stay on this page; questions pop up by themselves.</p>';
  }

  function showQuestion(q) {
    shown = q.id;
    const box = $('#slide');
    const opts = q.options.length ? `<div class="slide-options ${q.options.length === 2 ? 'two' : ''}">${q.options.map((o, i) => `
        <button class="slide-opt" data-answer="${esc(o)}" style="--c:${OPTION_COLORS[i % 6]}"><span>${String.fromCharCode(65 + i)}</span>${esc(o)}</button>`).join('')}</div>`
      : `<textarea class="input slide-essay" id="essay" rows="4" placeholder="Write your answer…"></textarea>
         <button class="btn primary big-btn" id="send-essay">Send answer</button>`;
    box.innerHTML = `<div class="slide-bg"><div class="slide">
      <div class="slide-top"><span class="chip">${esc(q.type)}</span><span class="muted small-text">${marksLabel(q.marks)}${q.onlyForSome ? ' · sent to you personally' : ''}</span><span class="grow"></span>
        ${q.hasTimer ? `<span id="slide-timer" data-left="${q.remainingSeconds}" data-total="${q.totalSeconds}" data-size="96">${timerRing(q.remainingSeconds, q.totalSeconds, 96)}</span>` : ''}</div>
      <h1 class="slide-q">${esc(q.text)}</h1>${opts}
      ${q.hasTimer ? `<div class="slide-bar"><div id="slide-bar" style="width:${(q.remainingSeconds / q.totalSeconds) * 100}%"></div></div>` : ''}
    </div></div>`;
    const send = async answer => {
      if (!answer) return toast('Write an answer first.', 'error');
      $$('.slide-opt, #send-essay', box).forEach(b => { b.disabled = true; });
      const r = await attempt(() => api('POST', `/api/questions/${q.id}/answer`, { answer }));
      if (r) { sent.add(q.id); waiting(answer); } else { $$('.slide-opt, #send-essay', box).forEach(b => { b.disabled = false; }); }
    };
    $$('.slide-opt', box).forEach(b => b.onclick = () => { b.classList.add('picked'); send(b.dataset.answer); });
    const essay = $('#send-essay', box);
    if (essay) essay.onclick = () => send($('#essay', box).value.trim());
  }
  function waiting(answer) {
    $('#slide').innerHTML = `<div class="slide-bg"><div class="slide center"><div class="big-emoji">📨</div>
      <h2>Answer sent!</h2><p class="muted">You answered <b>${esc(answer)}</b>. The result shows when the time is over.</p></div></div>`;
  }
  function reveal(r) {
    const good = r.result === 'CORRECT';
    const info = {
      CORRECT: ['🎉', 'Correct!', `+${marksLabel(r.grade)}`],
      WRONG: ['😕', 'Not this time', r.correctAnswer ? `The right answer is <b>${esc(r.correctAnswer)}</b>` : ''],
      NOT_ANSWERED: ['⏰', 'Time is up', r.correctAnswer ? `The right answer was <b>${esc(r.correctAnswer)}</b>` : 'You did not answer this one.'],
      PENDING: ['📝', 'Sent to your instructor', 'Your written answer will be graded.'],
      PARTIAL: ['🟡', 'Partly right', `${fmtMarks(r.grade)} / ${fmtMarks(r.marks)}`],
    }[r.result];
    $('#slide').innerHTML = `<div class="slide-bg"><div class="slide center result-${r.result.toLowerCase()}">
      <div class="big-emoji">${info[0]}</div><h2>${info[1]}</h2><p>${info[2]}</p>
      <div class="muted small-text" style="margin-bottom:18px">${esc(r.text)}${r.myAnswer ? ` · your answer: ${esc(r.myAnswer)}` : ''}</div>
      <button class="btn primary" id="close-slide">Back to the lecture</button></div></div>`;
    if (good) confetti();
    $('#close-slide').onclick = () => { $('#slide').innerHTML = ''; shown = null; };
  }

  async function refresh() {
    const room = await api('GET', `/api/courses/${state.courseId}/room`).catch(() => null);
    if (!room || state.page !== 'live') return;
    if (!room.lectureRunning) { toast('The lecture has ended.', ''); route(); return; }
    renderMine(room.myResults);
    const result = room.myResults.find(r => r.result !== 'WAITING' && !seen.has(r.id));
    if (result) { seen.add(result.id); saveSeen(); sent.delete(result.id); reveal(result); return; }
    const q = room.open[0];
    if (q && shown !== q.id && !sent.has(q.id) && !$('#close-slide')) showQuestion(q);
    if (!q && shown && !sent.has(shown) && !$('#close-slide')) { $('#slide').innerHTML = ''; shown = null; }
  }
  renderMine(first.myResults);
  if (first.open[0]) showQuestion(first.open[0]);
  every(1000, refresh);
  every(250, () => {
    tickRing('#slide-timer');
    const t = $('#slide-timer'), bar = $('#slide-bar');
    if (t && bar) bar.style.width = `${(Number(t.dataset.left) / Number(t.dataset.total)) * 100}%`;
    if (t && Number(t.dataset.left) <= 0) $$('.slide-opt, #send-essay').forEach(b => { b.disabled = true; });
  });
}

// ===================================================================
// Lecture record: everything that happened, ready to print as PDF
// ===================================================================
async function recordPage(el) {
  const sessionId = state.param;
  const r = await api('GET', `/api/sessions/${sessionId}/record`);
  setSubtitle(`${r.course} · ${r.name} · ${fmtDate(r.startTime)}`);
  const asked = r.questions;
  const totals = k => asked.reduce((n, q) => n + q.totals[k], 0);
  const drawn = r.board.filter(p => p.strokes.length);
  el.innerHTML = `
    <div class="record">
      <div class="row no-print" style="margin-bottom:16px">
        <a class="btn" href="#/lectures">‹ Lectures</a><span class="grow"></span>
        ${r.status === 'ACTIVE' ? `<a class="btn" href="#/room/${sessionId}">🎥 Back to the room</a>` : ''}
        <a class="btn" href="/api/sessions/${sessionId}/record.csv?token=${state.token}">⬇ Excel (CSV)</a>
        <button class="btn primary" id="print">🖨 Save as PDF</button></div>
      <div class="print-only record-title"><h1>FairClass · Lecture record</h1>
        <p>${esc(r.course)} · ${esc(r.name)} · ${fmtDate(r.startTime)} · ${esc(r.instructor)}</p></div>
      <div class="grid cols-4">
        ${statCard('❓', asked.length, 'Questions asked', 'indigo')}
        ${statCard('✅', totals('CORRECT'), 'Right answers', 'green')}
        ${statCard('❌', totals('WRONG'), 'Wrong answers', 'rose')}
        ${statCard('⏰', totals('NOT_ANSWERED'), 'No answer', 'amber')}
      </div>
      <div class="card mt"><h3>👥 Students <span class="muted small-text">participation ${pct(r.participation)}</span></h3>
        <table class="table"><thead><tr><th>Student</th><th>✅ Right</th><th>❌ Wrong</th><th>⏰ No answer</th><th>📝 To grade</th><th>Marks</th></tr></thead>
        <tbody>${r.students.map(s => `<tr><td><div class="person">${avatar(s.name, s.id)}<div><b>${esc(s.name)}</b><div class="muted small-text">${esc(s.regNumber)}</div></div></div></td>
          <td class="c-green"><b>${s.correct}</b></td><td class="c-rose"><b>${s.wrong}</b></td><td class="muted">${s.missed}</td><td>${s.pending}</td>
          <td><b>${fmtMarks(s.marks)}</b> / ${fmtMarks(s.possible)}</td></tr>`).join('')}</tbody></table></div>
      <h2 class="section-title">❓ Questions</h2>
      ${asked.length ? asked.map((q, i) => `<div class="card record-q">
        <div class="row"><b>Q${i + 1}</b>${typeChip(q.type)}<span class="muted small-text">${q.askedAt ? fmtDate(q.askedAt) : ''} · ${marksLabel(q.marks)}
          ${q.hasTimer || q.totalSeconds ? ` · ⏱ ${q.totalSeconds}s` : ''}${q.forEveryone ? '' : ` · to ${q.targets.map(esc).join(', ')}`}</span>
          <span class="grow"></span>${q.type === 'Essay' ? `<button class="btn small no-print" data-grade-q="${q.id}">Grade</button>` : ''}</div>
        <div class="q-text">${esc(q.text)}</div>
        ${distributionBars(q, true)}
        <div class="totals"><span class="c-green">✅ ${q.totals.CORRECT}</span><span class="c-rose">❌ ${q.totals.WRONG}</span><span class="muted">⏰ ${q.totals.NOT_ANSWERED}</span>${q.totals.PENDING ? `<span>📝 ${q.totals.PENDING}</span>` : ''}</div>
        ${peopleChips(q)}</div>`).join('') : `<div class="card">${emptyState('❓', 'No questions asked', 'This lecture had no questions.')}</div>`}
      <h2 class="section-title">🖊 Board</h2>
      ${drawn.length ? drawn.map(p => `<div class="card board-print"><div class="muted small-text">Page ${p.page} · ${fmtDate(p.createdAt)}</div>
        <img src="${boardImage(p.strokes)}" alt="Board page ${p.page}"></div>`).join('') : `<div class="card">${emptyState('🖊', 'Nothing written', 'Board pages appear here.')}</div>`}
    </div>`;
  $('#print').onclick = () => window.print();
  $$('[data-grade-q]', el).forEach(b => b.onclick = () => answersModal(b.dataset.gradeQ, () => route()));
}

start();
