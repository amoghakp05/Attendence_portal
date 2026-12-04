// Use same-origin /api when served by the Spring Boot backend; fall back to :8095 if previewed from Live Server or file://.
const DEV_PORTS = ['5500', '5501', '3000', '5173'];
const BASE = (window.location.protocol === 'file:' || DEV_PORTS.includes(window.location.port))
  ? 'http://localhost:8095/api'
  : '/api';

let session = null;

const $ = s => document.querySelector(s);
const app = $('#app');
const esc = s => String(s ?? '').replace(/[&<>"']/g, c => ({'&':'&amp;','<':'&lt;','>':'&gt;','"':'&quot;',"'":'&#39;'}[c]));
const cls = p => p >= 75 ? 'ok' : p >= 65 ? 'mid' : 'low';
const col = p => p >= 75 ? 'var(--ok)' : p >= 65 ? 'var(--warn)' : 'var(--bad)';
const todayIso = () => new Date().toLocaleDateString('en-CA');

function toast(msg) {
  const t = $('#toast');
  t.textContent = msg;
  t.style.display = 'block';
  clearTimeout(toast._t);
  toast._t = setTimeout(() => { t.style.display = 'none'; }, 2500);
}

function showError(target, err) {
  target.innerHTML = `<div class="card"><p class="low" style="margin:0">${esc(err?.message || 'Something went wrong.')}</p></div>`;
}

async function http(path, opts = {}) {
  const res = await fetch(BASE + path, {
    credentials: 'include',
    headers: { 'Content-Type': 'application/json' },
    ...opts
  });
  if (res.status === 401 && path !== '/login' && path !== '/me') {
    session = null;
    loginView();
    throw new Error('Session expired. Please log in again.');
  }
  if (!res.ok) {
    let msg = `Request failed (${res.status})`;
    try { msg = (await res.json()).error || msg; } catch {}
    throw new Error(msg);
  }
  return res.json();
}

const api = {
  me: () => http('/me'),
  login: (username, password, role) => http('/login', { method: 'POST', body: JSON.stringify({ username, password, role }) }),
  logout: () => http('/logout', { method: 'POST' }),
  classes: () => http('/classes'),
  courses: () => http('/courses'),
  students: (classId) => http('/students' + (classId ? '?classId=' + encodeURIComponent(classId) : '')),
  getSession: (classId, courseId, date) =>
    http(`/attendance?classId=${encodeURIComponent(classId)}&courseId=${encodeURIComponent(courseId)}&date=${encodeURIComponent(date)}`),
  saveAttendance: (payload) => http('/attendance', { method: 'POST', body: JSON.stringify(payload) }),
  studentSummary: (usn, from, to) => {
    const q = new URLSearchParams();
    if (from) q.set('from', from);
    if (to) q.set('to', to);
    const qs = q.toString();
    return http('/attendance/student/' + encodeURIComponent(usn) + (qs ? '?' + qs : ''));
  },
  reports: (params) => {
    const q = new URLSearchParams();
    Object.entries(params).forEach(([k, v]) => { if (v) q.set(k, v); });
    const qs = q.toString();
    return http('/attendance/reports' + (qs ? '?' + qs : ''));
  },
  admin: {
    listClasses: () => http('/admin/classes'),
    createClass: (d) => http('/admin/classes', { method: 'POST', body: JSON.stringify(d) }),
    updateClass: (id, d) => http(`/admin/classes/${id}`, { method: 'PUT', body: JSON.stringify(d) }),
    deleteClass: (id) => http(`/admin/classes/${id}`, { method: 'DELETE' }),
    listCourses: () => http('/admin/courses'),
    createCourse: (d) => http('/admin/courses', { method: 'POST', body: JSON.stringify(d) }),
    updateCourse: (id, d) => http(`/admin/courses/${id}`, { method: 'PUT', body: JSON.stringify(d) }),
    deleteCourse: (id) => http(`/admin/courses/${id}`, { method: 'DELETE' }),
    listTeachers: () => http('/admin/teachers'),
    createTeacher: (d) => http('/admin/teachers', { method: 'POST', body: JSON.stringify(d) }),
    updateTeacher: (id, d) => http(`/admin/teachers/${id}`, { method: 'PUT', body: JSON.stringify(d) }),
    deleteTeacher: (id) => http(`/admin/teachers/${id}`, { method: 'DELETE' }),
    listStudents: (classId) => http('/admin/students' + (classId ? '?classId=' + encodeURIComponent(classId) : '')),
    createStudent: (d) => http('/admin/students', { method: 'POST', body: JSON.stringify(d) }),
    updateStudent: (id, d) => http(`/admin/students/${id}`, { method: 'PUT', body: JSON.stringify(d) }),
    deleteStudent: (id) => http(`/admin/students/${id}`, { method: 'DELETE' })
  }
};

function loginView() {
  $('#who').textContent = '';
  $('#logout').classList.add('hide');
  app.innerHTML = `<div class="card login" id="lf">
    <h2>Log in</h2>
    <label for="r">Role</label>
    <select id="r">
      <option value="STUDENT">Student</option>
      <option value="TEACHER">Teacher</option>
      <option value="ADMIN">Admin</option>
    </select>
    <label for="u" id="ul">Student USN</label>
    <input id="u" autocomplete="username">
    <label for="p">Password</label>
    <input id="p" type="password" autocomplete="current-password">
    <p class="note" id="err" style="color:var(--bad);min-height:20px"></p>
    <button type="button" id="go" class="primary" style="width:100%">Log in</button>
    <p class="note" id="hint"></p>
  </div>`;

  const updateHint = () => {
    const r = $('#r').value;
    $('#ul').textContent = r === 'STUDENT' ? 'Student USN' : 'Username';
    $('#u').placeholder = r === 'STUDENT' ? 'e.g. 1ST25AI013' : (r === 'TEACHER' ? 'e.g. teacher1' : 'e.g. admin');
    $('#hint').textContent =
      r === 'STUDENT' ? 'Demo USNs: 1ST25AI001 to 1ST25AI053 (1ST25AI013 has low attendance) · Password: student123' :
      r === 'TEACHER' ? 'Demo Teacher: teacher1 / teacher123' :
      'Default Admin: admin / admin123';
  };
  $('#r').onchange = updateHint;
  updateHint();

  const doLogin = async () => {
    $('#err').textContent = '';
    try {
      session = await api.login($('#u').value.trim(), $('#p').value, $('#r').value);
      await openPortal();
    } catch (e) {
      $('#err').textContent = e.message;
    }
  };
  $('#go').onclick = doLogin;
  $('#lf').addEventListener('keydown', e => { if (e.key === 'Enter') doLogin(); });
}

$('#logout').onclick = async () => {
  try { await api.logout(); } catch {}
  session = null;
  loginView();
};

async function openPortal() {
  $('#who').textContent = `${session.name} · ${session.role}`;
  $('#logout').classList.remove('hide');
  if (session.role === 'STUDENT') {
    await studentView(session);
  } else {
    await staffView(session);
  }
}

/* ============ STUDENT VIEW ============ */
async function studentView(user) {
  app.innerHTML = `<div class="card"><div class="row">
    <div><label for="sf">From date</label><input id="sf" type="date"></div>
    <div><label for="st">To date</label><input id="st" type="date"></div>
    <div style="flex:0"><button id="sapply" class="primary">Apply</button></div>
    <div style="flex:0"><button id="sclear">Clear</button></div>
  </div></div><div id="sbody"></div>`;

  const load = async () => {
    try {
      const ov = await api.studentSummary(user.usn, $('#sf').value, $('#st').value);
      const lowSubs = ov.subjects.filter(s => s.below75);
      const warningHtml = ov.below75
        ? `<div class="alert">Attendance Warning: Your overall attendance is ${ov.percentage}%, which is below the required 75% minimum.</div>`
        : (lowSubs.length ? `<div class="alert">Subject Warning: ${lowSubs.length} subject(s) are currently below 75%.</div>` : '');

      $('#sbody').innerHTML = `
        <p class="note">${esc(ov.usn)} · ${esc(ov.className)} · Late counts as attended</p>
        ${warningHtml}
        <div class="stats">
          <div class="stat"><span class="note">Overall attendance</span><b class="${ov.total ? cls(ov.percentage) : ''}">${ov.total ? ov.percentage + '%' : '—'}</b></div>
          <div class="stat"><span class="note">Attended / Total</span><b>${ov.attended}/${ov.total}</b><span class="note">P:${ov.present} · L:${ov.late} · A:${ov.absent}</span></div>
          <div class="stat"><span class="note">Subjects below 75%</span><b class="${lowSubs.length ? 'low' : 'ok'}">${lowSubs.length}</b></div>
        </div>
        <div class="card">
          <h2>Subject-wise attendance</h2>
          ${ov.total ? '' : '<p class="note">No classes recorded in this range.</p>'}
          <div class="scroll"><table>
            <tr><th>Code</th><th>Subject</th><th>P / L / A</th><th>Attended</th><th>Percentage</th><th>Status</th></tr>
            ${ov.subjects.map(s => {
              const need = Math.max(0, Math.ceil((0.75 * s.total - s.attended) / 0.25));
              return `<tr>
                <td>${esc(s.courseCode)}</td>
                <td>${esc(s.courseName)}</td>
                <td>${s.present} / ${s.late} / ${s.absent}</td>
                <td>${s.attended}/${s.total}</td>
                <td class="${s.total ? cls(s.percentage) : ''}">${s.total ? s.percentage + '%' : '—'}</td>
                <td>
                  <div class="bar"><i style="width:${s.percentage}%;background:${col(s.percentage)}"></i></div>
                  ${s.below75 ? `<span class="note low">Below 75% — attend next ${need} class(es)</span>` : (s.total ? '<span class="note ok">Eligible (>=75%)</span>' : '<span class="note">No classes yet</span>')}
                </td>
              </tr>`;
            }).join('')}
          </table></div>
        </div>`;
    } catch (e) {
      showError($('#sbody'), e);
    }
  };
  $('#sapply').onclick = load;
  $('#sclear').onclick = () => { $('#sf').value = ''; $('#st').value = ''; load(); };
  await load();
}

/* ============ TEACHER & ADMIN SHELL ============ */
async function staffView(user) {
  const isAdmin = user.role === 'ADMIN';
  app.innerHTML = `<div class="tabs">
    <button class="on" data-t="mark">Mark / Edit Attendance</button>
    <button data-t="reports">Reports & CSV</button>
    ${isAdmin ? `
      <button data-t="students">Manage Students</button>
      <button data-t="teachers">Manage Teachers</button>
      <button data-t="courses">Manage Courses</button>
      <button data-t="classes">Manage Classes</button>
    ` : ''}
  </div><div id="pane"></div>`;

  const handlers = {
    mark: markPane,
    reports: reportsPane,
    students: studentsPane,
    teachers: teachersPane,
    courses: coursesPane,
    classes: classesPane
  };

  app.querySelectorAll('.tabs button').forEach(btn => {
    btn.onclick = () => {
      app.querySelectorAll('.tabs button').forEach(b => b.classList.toggle('on', b === btn));
      handlers[btn.dataset.t]();
    };
  });
  await markPane();
}

/* ============ MARK / EDIT ATTENDANCE ============ */
async function markPane() {
  let classList, courseList;
  try {
    [classList, courseList] = await Promise.all([api.classes(), api.courses()]);
  } catch (e) { return showError($('#pane'), e); }

  if (!classList.length || !courseList.length) {
    $('#pane').innerHTML = `<div class="card"><p class="note">Please ask an Admin to create at least one class and one course first.</p></div>`;
    return;
  }

  $('#pane').innerHTML = `<div class="card">
    <h2>Mark or edit attendance</h2>
    <div class="row">
      <div><label for="mc">Class / Section</label><select id="mc">${classList.map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join('')}</select></div>
      <div><label for="ms">Course / Subject</label><select id="ms">${courseList.map(c => `<option value="${c.id}">${esc(c.code)} — ${esc(c.name)}</option>`).join('')}</select></div>
      <div><label for="md">Date</label><input id="md" type="date" value="${todayIso()}" max="${todayIso()}"></div>
      <div style="flex:0"><button id="mallp">All Present</button></div>
    </div>
    <p class="note" id="mflag" style="margin-top:10px"></p>
    <div class="scroll"><table id="mtbl"></table></div>
    <p class="note" id="mcnt"></p>
    <button class="primary" id="msave">Save attendance</button>
  </div>`;

  let entries = [];
  const state = {};

  const updateCounts = () => {
    const vals = Object.values(state);
    const p = vals.filter(v => v === 'PRESENT').length;
    const l = vals.filter(v => v === 'LATE').length;
    const a = vals.filter(v => v === 'ABSENT').length;
    $('#mcnt').textContent = `${p} Present · ${l} Late · ${a} Absent (Total ${entries.length})`;
  };

  const paintRow = (id) => {
    const wrap = document.querySelector(`[data-sid="${id}"]`);
    if (!wrap) return;
    wrap.querySelector('.p').classList.toggle('on', state[id] === 'PRESENT');
    wrap.querySelector('.l').classList.toggle('on', state[id] === 'LATE');
    wrap.querySelector('.a').classList.toggle('on', state[id] === 'ABSENT');
  };

  const loadSession = async () => {
    const cid = $('#mc').value, crid = $('#ms').value, dt = $('#md').value;
    if (!dt) return;
    try {
      const res = await api.getSession(cid, crid, dt);
      entries = res.records;
      Object.keys(state).forEach(k => delete state[k]);
      entries.forEach(e => { state[e.studentId] = e.status; });

      $('#mflag').innerHTML = res.alreadyMarked
        ? '<span class="badge mid">Editing existing attendance for this date</span>'
        : '<span class="badge ok">New session (not yet saved)</span>';

      $('#mtbl').innerHTML = '<tr><th>USN</th><th>Name</th><th>Status</th></tr>' +
        (entries.length ? entries.map(e => `<tr>
          <td>${esc(e.usn)}</td>
          <td>${esc(e.name)}</td>
          <td><span class="pa" data-sid="${e.studentId}">
            <button type="button" class="p ${e.status === 'PRESENT' ? 'on' : ''}">Present</button>
            <button type="button" class="l ${e.status === 'LATE' ? 'on' : ''}">Late</button>
            <button type="button" class="a ${e.status === 'ABSENT' ? 'on' : ''}">Absent</button>
          </span></td>
        </tr>`).join('') : '<tr><td colspan="3" class="note">No students in this class yet.</td></tr>');

      document.querySelectorAll('.pa').forEach(el => {
        const sid = Number(el.dataset.sid);
        el.querySelector('.p').onclick = () => { state[sid] = 'PRESENT'; paintRow(sid); updateCounts(); };
        el.querySelector('.l').onclick = () => { state[sid] = 'LATE'; paintRow(sid); updateCounts(); };
        el.querySelector('.a').onclick = () => { state[sid] = 'ABSENT'; paintRow(sid); updateCounts(); };
      });
      updateCounts();
    } catch (e) {
      toast(e.message);
    }
  };

  $('#mc').onchange = loadSession;
  $('#ms').onchange = loadSession;
  $('#md').onchange = loadSession;
  $('#mallp').onclick = () => {
    entries.forEach(e => { state[e.studentId] = 'PRESENT'; paintRow(e.studentId); });
    updateCounts();
  };
  $('#msave').onclick = async () => {
    if (!entries.length) return toast('No students in this class.');
    if (!$('#md').value) return toast('Pick a date first.');
    try {
      const payload = {
        classId: Number($('#mc').value),
        courseId: Number($('#ms').value),
        date: $('#md').value,
        records: entries.map(e => ({ studentId: e.studentId, status: state[e.studentId] }))
      };
      const out = await api.saveAttendance(payload);
      toast(`Saved attendance for ${out.count} student(s).`);
      await loadSession();
    } catch (e) {
      toast(e.message);
    }
  };
  await loadSession();
}

/* ============ REPORTS & CSV ============ */
async function reportsPane() {
  let classList, courseList, studentList;
  try {
    [classList, courseList, studentList] = await Promise.all([api.classes(), api.courses(), api.students()]);
  } catch (e) { return showError($('#pane'), e); }

  $('#pane').innerHTML = `<div class="card">
    <h2>Attendance reports & CSV export</h2>
    <div class="row">
      <div><label for="rc">Class</label><select id="rc"><option value="">All classes</option>${classList.map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join('')}</select></div>
      <div><label for="rs">Subject</label><select id="rs"><option value="">All subjects</option>${courseList.map(c => `<option value="${c.id}">${esc(c.code)} — ${esc(c.name)}</option>`).join('')}</select></div>
      <div><label for="rst">Student</label><select id="rst"><option value="">All students</option>${studentList.map(s => `<option value="${s.id}">${esc(s.usn)} — ${esc(s.name)}</option>`).join('')}</select></div>
      <div><label for="rf">From date</label><input id="rf" type="date"></div>
      <div><label for="rt">To date</label><input id="rt" type="date"></div>
    </div>
    <div class="row" style="margin-top:10px">
      <div style="flex:0"><button id="rrun" class="primary">Generate report</button></div>
      <div style="flex:0"><button id="rlow">Below 75% only</button></div>
      <div style="flex:0"><button id="rcsv">Export CSV</button></div>
    </div>
  </div><div id="rbody"></div>`;

  let belowOnly = false;
  let lastData = null;

  const getParams = () => ({
    classId: $('#rc').value,
    courseId: $('#rs').value,
    studentId: $('#rst').value,
    from: $('#rf').value,
    to: $('#rt').value
  });

  const render = () => {
    if (!lastData) return;
    const stuRows = belowOnly ? lastData.byStudent.filter(r => r.below75) : lastData.byStudent;
    const subRows = lastData.bySubject;
    const detRows = lastData.records;

    $('#rbody').innerHTML = `
      <div class="card">
        <h2>By student (${stuRows.length})</h2>
        <div class="scroll"><table>
          <tr><th>USN</th><th>Name</th><th>Class</th><th>P / L / A</th><th>Attended</th><th>%</th><th>Status</th></tr>
          ${stuRows.length ? stuRows.map(r => `<tr>
            <td>${esc(r.usn)}</td><td>${esc(r.name)}</td><td>${esc(r.className)}</td>
            <td>${r.present} / ${r.late} / ${r.absent}</td><td>${r.attended}/${r.total}</td>
            <td class="${r.total ? cls(r.percentage) : ''}">${r.total ? r.percentage + '%' : '—'}</td>
            <td>${r.below75 ? '<span class="badge low">Below 75%</span>' : (r.total ? '<span class="badge ok">OK</span>' : '<span class="note">No classes</span>')}</td>
          </tr>`).join('') : '<tr><td colspan="7" class="note">No matching students.</td></tr>'}
        </table></div>
      </div>
      <div class="card">
        <h2>By subject (${subRows.length})</h2>
        <div class="scroll"><table>
          <tr><th>Code</th><th>Subject</th><th>P / L / A</th><th>Attended</th><th>%</th></tr>
          ${subRows.length ? subRows.map(r => `<tr>
            <td>${esc(r.courseCode)}</td><td>${esc(r.courseName)}</td>
            <td>${r.present} / ${r.late} / ${r.absent}</td><td>${r.attended}/${r.total}</td>
            <td class="${r.total ? cls(r.percentage) : ''}">${r.total ? r.percentage + '%' : '—'}</td>
          </tr>`).join('') : '<tr><td colspan="5" class="note">No subject records.</td></tr>'}
        </table></div>
      </div>
      <div class="card">
        <h2>Detailed records (${detRows.length})</h2>
        <div class="scroll"><table>
          <tr><th>Date</th><th>USN</th><th>Student</th><th>Class</th><th>Course</th><th>Status</th><th>Marked By</th></tr>
          ${detRows.length ? detRows.slice(0, 300).map(r => `<tr>
            <td>${esc(r.date)}</td><td>${esc(r.usn)}</td><td>${esc(r.studentName)}</td><td>${esc(r.className)}</td>
            <td>${esc(r.courseCode)} — ${esc(r.courseName)}</td>
            <td><span class="badge ${r.status === 'PRESENT' ? 'ok' : r.status === 'LATE' ? 'mid' : 'low'}">${esc(r.status)}</span></td>
            <td>${esc(r.markedBy)}</td>
          </tr>`).join('') : '<tr><td colspan="7" class="note">No records in selected filter range.</td></tr>'}
        </table></div>
        ${detRows.length > 300 ? `<p class="note">Showing first 300 of ${detRows.length} rows in table; Export CSV downloads all ${detRows.length} rows.</p>` : ''}
      </div>`;
  };

  const load = async () => {
    try {
      lastData = await api.reports(getParams());
      render();
    } catch (e) { toast(e.message); }
  };

  $('#rrun').onclick = load;
  $('#rlow').onclick = e => {
    belowOnly = !belowOnly;
    e.target.textContent = belowOnly ? 'Show all students' : 'Below 75% only';
    render();
  };
  $('#rcsv').onclick = async () => {
    const q = new URLSearchParams();
    Object.entries(getParams()).forEach(([k, v]) => { if (v) q.set(k, v); });
    try {
      const res = await fetch(`${BASE}/attendance/reports/export?${q.toString()}`, { credentials: 'include' });
      if (res.status === 401) { session = null; loginView(); return toast('Session expired. Please log in again.'); }
      if (!res.ok) {
        let msg = `Export failed (${res.status})`;
        try { msg = (await res.json()).error || msg; } catch {}
        return toast(msg);
      }
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = 'attendance-report.csv';
      document.body.appendChild(a);
      a.click();
      a.remove();
      URL.revokeObjectURL(url);
    } catch (e) {
      toast(e.message || 'Export failed.');
    }
  };
  await load();
}

/* ============ ADMIN: STUDENTS ============ */
async function studentsPane() {
  let classList;
  try { classList = await api.admin.listClasses(); } catch (e) { return showError($('#pane'), e); }
  if (!classList.length) {
    $('#pane').innerHTML = '<div class="card"><p class="note">Create at least one class in <b>Manage Classes</b> before adding students.</p></div>';
    return;
  }

  let editingId = null;
  let searchQ = '';

  $('#pane').innerHTML = `<div class="card">
    <h2 id="sftitle">Add student</h2>
    <div class="row">
      <div><label for="su">USN</label><input id="su" placeholder="e.g. 1ST25AI054"></div>
      <div><label for="sn">Name</label><input id="sn"></div>
      <div><label for="sc">Class</label><select id="sc">${classList.map(c => `<option value="${c.id}">${esc(c.name)}</option>`).join('')}</select></div>
      <div><label for="sp">Password</label><input id="sp" type="password" placeholder="Default: student123"></div>
    </div>
    <div class="row" style="margin-top:10px">
      <div style="flex:0"><button id="ssave" class="primary">Add student</button></div>
      <div style="flex:0"><button id="scancel" class="hide">Cancel edit</button></div>
    </div>
    <p class="note" id="serr" style="color:var(--bad);margin:8px 0 0"></p>
  </div>
  <div class="card">
    <h2 id="sct">Students</h2>
    <label for="ssq">Search by name, USN, or class</label>
    <input id="ssq" placeholder="Type to filter...">
    <div class="scroll" style="margin-top:10px"><table id="stbl"></table></div>
  </div>`;

  const resetForm = () => {
    editingId = null;
    $('#sftitle').textContent = 'Add student';
    $('#ssave').textContent = 'Add student';
    $('#scancel').classList.add('hide');
    $('#su').value = ''; $('#sn').value = ''; $('#sp').value = '';
    $('#sp').placeholder = 'Default: student123';
    $('#serr').textContent = '';
  };

  let all = [];
  const draw = async (reload = true) => {
    if (reload) {
      try { all = await api.admin.listStudents(); } catch (e) { return showError($('#pane'), e); }
    }
    const filtered = all.filter(s => (s.usn + ' ' + s.name + ' ' + s.className).toLowerCase().includes(searchQ));
    $('#sct').textContent = `Students (${all.length})`;
    $('#stbl').innerHTML = '<tr><th>USN</th><th>Name</th><th>Class</th><th></th></tr>' +
      (filtered.length ? filtered.map(s => `<tr>
        <td>${esc(s.usn)}</td><td>${esc(s.name)}</td><td>${esc(s.className)}</td>
        <td style="text-align:right">
          <button class="sm" data-e="${s.id}">Edit</button>
          <button class="sm danger" data-d="${s.id}">Delete</button>
        </td>
      </tr>`).join('') : '<tr><td colspan="4" class="note">No matching students.</td></tr>');
  };

  $('#scancel').onclick = resetForm;
  $('#ssq').oninput = e => { searchQ = e.target.value.toLowerCase(); draw(false); };
  $('#ssave').onclick = async () => {
    $('#serr').textContent = '';
    const payload = {
      usn: $('#su').value.trim().toUpperCase(),
      name: $('#sn').value.trim(),
      classId: Number($('#sc').value),
      password: $('#sp').value
    };
    try {
      if (editingId) {
        await api.admin.updateStudent(editingId, payload);
        toast('Student updated');
      } else {
        await api.admin.createStudent(payload);
        toast('Student added');
      }
      resetForm();
      await draw(true);
    } catch (e) { $('#serr').textContent = e.message; }
  };

  $('#stbl').onclick = async e => {
    const b = e.target.closest('button'); if (!b) return;
    if (b.dataset.e) {
      const s = all.find(x => x.id === Number(b.dataset.e)); if (!s) return;
      editingId = s.id;
      $('#sftitle').textContent = 'Edit student: ' + s.usn;
      $('#ssave').textContent = 'Save changes';
      $('#scancel').classList.remove('hide');
      $('#su').value = s.usn; $('#sn').value = s.name; $('#sc').value = String(s.classId); $('#sp').value = '';
      $('#sp').placeholder = 'Leave blank to keep current';
    } else if (b.dataset.d) {
      const s = all.find(x => x.id === Number(b.dataset.d));
      if (!s || !confirm(`Delete student ${s.name} (${s.usn}) and all their attendance records?`)) return;
      try { await api.admin.deleteStudent(s.id); toast('Student deleted'); if (editingId === s.id) resetForm(); await draw(true); }
      catch (err) { toast(err.message); }
    }
  };
  await draw(true);
}

/* ============ ADMIN: TEACHERS ============ */
async function teachersPane() {
  let editingId = null, all = [];
  $('#pane').innerHTML = `<div class="card">
    <h2 id="tftitle">Add teacher</h2>
    <div class="row">
      <div><label for="tu">Username</label><input id="tu" placeholder="e.g. teacher3"></div>
      <div><label for="tn">Full name</label><input id="tn"></div>
      <div><label for="tp">Password</label><input id="tp" type="password" placeholder="Min 6 characters"></div>
      <div style="flex:0"><button id="tsave" class="primary">Add teacher</button></div>
      <div style="flex:0"><button id="tcancel" class="hide">Cancel</button></div>
    </div>
    <p class="note" id="terr" style="color:var(--bad);margin:8px 0 0"></p>
  </div>
  <div class="card"><h2 id="tct">Teachers</h2><div class="scroll"><table id="ttbl"></table></div></div>`;

  const reset = () => {
    editingId = null;
    $('#tftitle').textContent = 'Add teacher';
    $('#tsave').textContent = 'Add teacher';
    $('#tcancel').classList.add('hide');
    $('#tu').value = ''; $('#tn').value = ''; $('#tp').value = '';
    $('#tp').placeholder = 'Min 6 characters'; $('#terr').textContent = '';
  };

  const draw = async () => {
    try { all = await api.admin.listTeachers(); } catch (e) { return showError($('#pane'), e); }
    $('#tct').textContent = `Teachers (${all.length})`;
    $('#ttbl').innerHTML = '<tr><th>Username</th><th>Full Name</th><th></th></tr>' +
      (all.length ? all.map(t => `<tr>
        <td>${esc(t.username)}</td><td>${esc(t.fullName)}</td>
        <td style="text-align:right"><button class="sm" data-e="${t.id}">Edit</button> <button class="sm danger" data-d="${t.id}">Delete</button></td>
      </tr>`).join('') : '<tr><td colspan="3" class="note">No teachers yet.</td></tr>');
  };

  $('#tcancel').onclick = reset;
  $('#tsave').onclick = async () => {
    $('#terr').textContent = '';
    const payload = { username: $('#tu').value.trim(), fullName: $('#tn').value.trim(), password: $('#tp').value };
    try {
      if (editingId) { await api.admin.updateTeacher(editingId, payload); toast('Teacher updated'); }
      else { await api.admin.createTeacher(payload); toast('Teacher added'); }
      reset(); await draw();
    } catch (e) { $('#terr').textContent = e.message; }
  };

  $('#ttbl').onclick = async e => {
    const b = e.target.closest('button'); if (!b) return;
    if (b.dataset.e) {
      const t = all.find(x => x.id === Number(b.dataset.e)); if (!t) return;
      editingId = t.id;
      $('#tftitle').textContent = 'Edit teacher: ' + t.username;
      $('#tsave').textContent = 'Save changes';
      $('#tcancel').classList.remove('hide');
      $('#tu').value = t.username; $('#tn').value = t.fullName; $('#tp').value = '';
      $('#tp').placeholder = 'Leave blank to keep current';
    } else if (b.dataset.d) {
      const t = all.find(x => x.id === Number(b.dataset.d));
      if (!t || !confirm(`Delete teacher ${t.fullName} (${t.username})?`)) return;
      try { await api.admin.deleteTeacher(t.id); toast('Teacher deleted'); if (editingId === t.id) reset(); await draw(); }
      catch (err) { toast(err.message); }
    }
  };
  await draw();
}

/* ============ ADMIN: COURSES ============ */
async function coursesPane() {
  let editingId = null, all = [];
  $('#pane').innerHTML = `<div class="card">
    <h2 id="cftitle">Add course / subject</h2>
    <div class="row">
      <div><label for="cc">Course code</label><input id="cc" placeholder="e.g. BCS306"></div>
      <div><label for="cn">Course name</label><input id="cn" placeholder="e.g. Machine Learning"></div>
      <div style="flex:0"><button id="csave" class="primary">Add course</button></div>
      <div style="flex:0"><button id="ccancel" class="hide">Cancel</button></div>
    </div>
    <p class="note" id="cerr" style="color:var(--bad);margin:8px 0 0"></p>
  </div>
  <div class="card"><h2 id="cct">Courses</h2><div class="scroll"><table id="ctbl"></table></div></div>`;

  const reset = () => {
    editingId = null;
    $('#cftitle').textContent = 'Add course / subject';
    $('#csave').textContent = 'Add course';
    $('#ccancel').classList.add('hide');
    $('#cc').value = ''; $('#cn').value = ''; $('#cerr').textContent = '';
  };

  const draw = async () => {
    try { all = await api.admin.listCourses(); } catch (e) { return showError($('#pane'), e); }
    $('#cct').textContent = `Courses (${all.length})`;
    $('#ctbl').innerHTML = '<tr><th>Code</th><th>Course Name</th><th></th></tr>' +
      (all.length ? all.map(c => `<tr>
        <td>${esc(c.code)}</td><td>${esc(c.name)}</td>
        <td style="text-align:right"><button class="sm" data-e="${c.id}">Edit</button> <button class="sm danger" data-d="${c.id}">Delete</button></td>
      </tr>`).join('') : '<tr><td colspan="3" class="note">No courses yet.</td></tr>');
  };

  $('#ccancel').onclick = reset;
  $('#csave').onclick = async () => {
    $('#cerr').textContent = '';
    const payload = { code: $('#cc').value.trim().toUpperCase(), name: $('#cn').value.trim() };
    try {
      if (editingId) { await api.admin.updateCourse(editingId, payload); toast('Course updated'); }
      else { await api.admin.createCourse(payload); toast('Course added'); }
      reset(); await draw();
    } catch (e) { $('#cerr').textContent = e.message; }
  };

  $('#ctbl').onclick = async e => {
    const b = e.target.closest('button'); if (!b) return;
    if (b.dataset.e) {
      const c = all.find(x => x.id === Number(b.dataset.e)); if (!c) return;
      editingId = c.id;
      $('#cftitle').textContent = 'Edit course: ' + c.code;
      $('#csave').textContent = 'Save changes';
      $('#ccancel').classList.remove('hide');
      $('#cc').value = c.code; $('#cn').value = c.name;
    } else if (b.dataset.d) {
      const c = all.find(x => x.id === Number(b.dataset.d));
      if (!c || !confirm(`Delete course ${c.code} (${c.name}) and its attendance records?`)) return;
      try { await api.admin.deleteCourse(c.id); toast('Course deleted'); if (editingId === c.id) reset(); await draw(); }
      catch (err) { toast(err.message); }
    }
  };
  await draw();
}

/* ============ ADMIN: CLASSES ============ */
async function classesPane() {
  let editingId = null, all = [];
  $('#pane').innerHTML = `<div class="card">
    <h2 id="kftitle">Add class / section</h2>
    <div class="row">
      <div><label for="kn">Class / section name</label><input id="kn" placeholder="e.g. AI - Sem 3 - C"></div>
      <div style="flex:0"><button id="ksave" class="primary">Add class</button></div>
      <div style="flex:0"><button id="kcancel" class="hide">Cancel</button></div>
    </div>
    <p class="note" id="kerr" style="color:var(--bad);margin:8px 0 0"></p>
  </div>
  <div class="card"><h2 id="kct">Classes</h2><div class="scroll"><table id="ktbl"></table></div></div>`;

  const reset = () => {
    editingId = null;
    $('#kftitle').textContent = 'Add class / section';
    $('#ksave').textContent = 'Add class';
    $('#kcancel').classList.add('hide');
    $('#kn').value = ''; $('#kerr').textContent = '';
  };

  const draw = async () => {
    try { all = await api.admin.listClasses(); } catch (e) { return showError($('#pane'), e); }
    $('#kct').textContent = `Classes (${all.length})`;
    $('#ktbl').innerHTML = '<tr><th>Class / Section Name</th><th></th></tr>' +
      (all.length ? all.map(c => `<tr>
        <td>${esc(c.name)}</td>
        <td style="text-align:right"><button class="sm" data-e="${c.id}">Edit</button> <button class="sm danger" data-d="${c.id}">Delete</button></td>
      </tr>`).join('') : '<tr><td colspan="2" class="note">No classes yet.</td></tr>');
  };

  $('#kcancel').onclick = reset;
  $('#ksave').onclick = async () => {
    $('#kerr').textContent = '';
    const payload = { name: $('#kn').value.trim() };
    try {
      if (editingId) { await api.admin.updateClass(editingId, payload); toast('Class updated'); }
      else { await api.admin.createClass(payload); toast('Class added'); }
      reset(); await draw();
    } catch (e) { $('#kerr').textContent = e.message; }
  };

  $('#ktbl').onclick = async e => {
    const b = e.target.closest('button'); if (!b) return;
    if (b.dataset.e) {
      const c = all.find(x => x.id === Number(b.dataset.e)); if (!c) return;
      editingId = c.id;
      $('#kftitle').textContent = 'Edit class: ' + c.name;
      $('#ksave').textContent = 'Save changes';
      $('#kcancel').classList.remove('hide');
      $('#kn').value = c.name;
    } else if (b.dataset.d) {
      const c = all.find(x => x.id === Number(b.dataset.d));
      if (!c || !confirm(`Delete class "${c.name}"?`)) return;
      try { await api.admin.deleteClass(c.id); toast('Class deleted'); if (editingId === c.id) reset(); await draw(); }
      catch (err) { toast(err.message); }
    }
  };
  await draw();
}

(async () => {
  try {
    session = await api.me();
    await openPortal();
  } catch {
    loginView();
  }
})();
