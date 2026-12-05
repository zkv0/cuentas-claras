import test from 'node:test';
import assert from 'node:assert/strict';
import { readFileSync } from 'node:fs';
import vm from 'node:vm';
import { statisticsHtml } from '../src/ui/statistics-view.js';

test('el resumen académico y las gráficas distinguen créditos cursados y aprobados', () => {
  const semesters = [
    {
      name: '2026-1',
      subjects: [
        { id: 'a', credits: '3', min: 3, archived: true, rows: [{ p: 100, g: 4 }] },
        { id: 'b', credits: '2', min: 3, rows: [{ p: 100, g: 2 }] },
        { id: 'c', credits: '1,5', min: 3, rows: [{ p: 50, g: 5 }] },
        { id: 'd', credits: '4', min: 3, cancelled: true, rows: [] },
      ],
      absences: [{ ids: ['a', 'a', 'removed'] }],
    },
    {
      name: '2026-2',
      subjects: [{ id: 'e', credits: '', min: 3, rows: [{ p: 100, g: 3 }] }],
      absences: [],
    },
  ];
  const html = statisticsHtml(semesters, 5, 10);

  assert.match(html, /Promedio acumulado de la carrera<\/dt><dd>3\.20<\/dd>.*Materias cursadas<\/dt><dd>4<\/dd>.*Créditos aprobados<\/dt><dd>3<\/dd>.*Créditos restantes<\/dt><dd>7<\/dd>.*Semestres<\/dt><dd>2<\/dd>/);
  assert.doesNotMatch(statisticsHtml(semesters, 5), /Créditos restantes/);
  assert.match(statisticsHtml(semesters, 5, 2), /Créditos restantes<\/dt><dd>0<\/dd>/);
  assert.match(html, /Materias aprobadas por semestre[\s\S]*?3 de 6,5 créditos aprobados/);
  assert.match(html, /Aprobadas: 1 · 3 créditos/);
  assert.match(html, /Reprobadas: 1 · 2 créditos/);
  assert.match(html, /Sin nota definitiva: 1 · 1,5 créditos/);
  assert.match(html, /Canceladas: 1 · 4 créditos/);
  assert.match(html, /Faltas por semestre[\s\S]*?<span>2026-1<\/span><strong>1<\/strong>/);
  assert.doesNotMatch(html, /Créditos cursados|Evaluaciones calificadas|Faltas por materia|Detalle por semestre/);
});

// DOM mínimo: comprueba el arranque y la conexión entre módulos sin dependencias.
// No sustituye una prueba visual en un navegador real.
const elements = new Map();
const listeners = new Map();
const memory = new Map();
function element(id) {
  if (elements.has(id)) return elements.get(id);
  const style = new Map();
  style.setProperty = style.set.bind(style);
  style.removeProperty = style.delete.bind(style);
  elements.set(id, {
    hidden: id === 'onboardDlg', innerHTML: '', value: '', textContent: '', dataset: {},
    style,
    classList: { toggle() {}, add() {}, remove() {} },
    handlers: {},
    addEventListener(event, handler) { this.handlers[event] = handler; },
    querySelectorAll() { return []; },
    querySelector() { return null; },
    focus() {}, select() {}, click() {}, scrollIntoView() {},
  });
  return elements.get(id);
}
const session = new Map();
const storageMock = store => ({
  get length() { return store.size; },
  key: index => [...store.keys()][index] ?? null,
  getItem: key => store.get(key) ?? null,
  setItem: (key, value) => store.set(key, value),
  removeItem: key => store.delete(key),
});
globalThis.localStorage = storageMock(memory);
globalThis.sessionStorage = storageMock(session);
globalThis.document = {
  documentElement: element('html'),
  getElementById: element,
  body: element("body"),
  querySelector: selector => selector === ".top" ? element("top") : null,
  querySelectorAll: () => [],
  addEventListener(event, handler) {
    if (!listeners.has(event)) listeners.set(event, []);
    listeners.get(event).push(handler);
  },
};
const windowListeners = new Map();
globalThis.window = {
  location: { hash:'' },
  addEventListener(event, handler) { windowListeners.set(event, handler); },
};
function clickAction(action, data = {}) {
  const button = {
    dataset: { act: action, ...data },
    closest(selector) { return selector === 'button' ? this : null; },
    hasAttribute() { return false; },
  };
  for (const handler of listeners.get('click') ?? []) handler({ target: button });
}

test('la distribución sin módulos arranca, crea, guarda y exporta sin servicios externos', async t => {
  const html = readFileSync(new URL('../index.html', import.meta.url), 'utf8');
  assert.doesNotMatch(html, /^(?:<<<<<<< |=======$|>>>>>>> )/m);
  assert.match(html, /<script defer src="\.\/assets\/app\.bundle\.js"><\/script>/);
  assert.match(html, /assets\/qrcode\.js/);
  assert.match(html, /assets\/jsQR\.js/);
  const statisticsLink = html.match(/<a class="icon profile-button"[^>]+>/)?.[0];
  assert.match(statisticsLink, /href="#estadisticas"/);
  assert.doesNotMatch(statisticsLink, /\btarget=/);
  assert.match(html, /<a class="stats-back" href="#academicHome">\s*<svg[\s\S]*?<\/svg>\s*Volver a inicio/);
  assert.doesNotMatch(html, /href="#estadisticas-semestres"/);
  assert.doesNotMatch(html, /data-act="wipeAll"/);
  assert.doesNotMatch(html, /type="module"/);
  vm.runInThisContext(readFileSync(new URL('../assets/qrcode.js', import.meta.url), 'utf8'));
  vm.runInThisContext(readFileSync(new URL('../assets/lz-string.min.js', import.meta.url), 'utf8'));
  const previousThemeKey = ['nota', 'clara', 'theme'].join('-');
  t.mock.getter(globalThis, 'navigator', () => ({userAgentData: {platform: 'Windows'}}));
  const apkLink = element('androidDownload');
  apkLink.hasAttribute = name => name === 'data-apk-ready';
  const download = t.mock.method(apkLink, 'click');
  memory.set(previousThemeKey, 'jade');
  vm.runInThisContext(readFileSync(new URL('../assets/app.bundle.js', import.meta.url), 'utf8'));
  assert.equal(element('html').dataset.theme, 'jade');
  assert.equal(memory.get('cuentas-claras-theme'), 'jade');
  assert.equal(memory.has(previousThemeKey), false);
  assert.match(element('app').innerHTML, /Aún no tienes materias/);
  assert.doesNotMatch(element('averageSummary').innerHTML, /Promedio acumulado de la carrera/);
  const manualAction = element('app').innerHTML.match(/class="p" data-act="([^"]+)">Añadir materia/);
  assert.ok(manualAction);
  assert.match(html, /id="onboardDlg" hidden/);
  assert.equal(element('onboardDlg').hidden, true);
  clickAction('openOnboard');
  assert.equal(element('onboardDlg').hidden, false);
  element('obAnswer').value = JSON.stringify({materias:[{nombre:'Álgebra', bloques:[{dia:2,inicio:'08:00',fin:'10:00'}]}]});

  element('obReviewAnswer').handlers.click();
  assert.equal(element('obReview').hidden, false);
  element('obBack').handlers.click();
  element('obSkip').handlers.click();
  assert.equal(element('onboardDlg').hidden, true);
  assert.equal(element('dlg').hidden, false);
  assert.equal(element('dt').textContent, 'Añadir materia');
  element('dx').handlers.click();
  clickAction(manualAction[1]);
  assert.equal(element('dlg').hidden, false);
  assert.equal(element('dt').textContent, 'Añadir materia');
  const scheduleDay = String(new Date().getDay());
  const setScheduleTime = (time, value) =>
    element('dtab').handlers.change({ target: { dataset: { block: '0', time }, value } });
  element('asName').value = 'Cálculo';
  element('dtab').handlers.click({
    target: { closest: selector => selector === '[data-eday]' ? { dataset: { eday: scheduleDay } } : null },
  });
  setScheduleTime('s', '07:00');
  setScheduleTime('e', '09:00');
  element('dgo').handlers.click();
  const saved = JSON.parse(memory.get('calc-notas-v2'));
  const beforeStatistics = memory.get('calc-notas-v2');
  window.location.hash = '#estadisticas';
  windowListeners.get('hashchange')();
  assert.equal(element('academicHome').hidden, true);
  assert.equal(element('statisticsPage').hidden, false);
  assert.equal(element('dlg').hidden, true);
  assert.match(element('statisticsContent').innerHTML, /Promedio por semestre/);
  assert.match(element('statisticsContent').innerHTML, /Materias cursadas<\/dt><dd>1<\/dd>/);
  assert.match(element('statisticsContent').innerHTML, /Sin nota definitiva: 1/);
  window.location.hash = '#estadisticas-graficos';
  windowListeners.get('hashchange')();
  assert.equal(element('statisticsPage').hidden, false);
  window.location.hash = '#academicHome';
  windowListeners.get('hashchange')();
  assert.equal(element('statisticsPage').hidden, true);
  assert.equal(element('academicHome').hidden, false);
  assert.equal(memory.get('calc-notas-v2'), beforeStatistics);
  clickAction('addSched');
  element('asName').value = 'Cálculo';
  element('dgo').handlers.click();
  assert.match(element('dmsg').textContent, /Ya existe una materia/);
  assert.deepEqual(JSON.parse(memory.get('calc-notas-v2')).subjects, saved.subjects);
  element('dx').handlers.click();
  assert.equal(saved.subjects.length, 1);
  assert.equal(saved.subjects[0].name, 'Cálculo');
  assert.deepEqual(saved.subjects[0].days, [Number(scheduleDay)]);
  assert.deepEqual(saved.subjects[0].blocks, [{d:Number(scheduleDay),s:'07:00',e:'09:00'}]);
  assert.equal(saved.subjects[0].rows.length, 3);
  assert.equal(element('dlg').hidden, true);
  assert.match(element('app').innerHTML, /Faltas de asistencia/);
  assert.doesNotMatch(html, /data-act="(?:export|import)"/);
  // La escala global valida y actualiza todas las materias guardadas.
  clickAction('gradeSettings');
  assert.equal(element('dt').textContent, 'Ajustes generales');
  assert.match(element('dtab').innerHTML, /id="settingsAppTitle"[\s\S]*?data-act="downloadApk"[\s\S]*?Descargar APK/);
  clickAction('downloadApk');
  assert.equal(download.mock.callCount(), 1);
  assert.equal(element('dlg').hidden, false);
  assert.match(element('dtab').innerHTML, /data-act="themes"/);
  assert.match(element('dtab').innerHTML, /id="contrastSwitch" type="checkbox" role="switch">/);
  for (const handler of listeners.get('input')) handler({target:{id:'settingsRadius',value:'0'}});
  assert.equal(memory.get('cuentas-claras-radius'), '0');
  const changeContrast = checked => {
    for (const handler of listeners.get('change') ?? []) handler({target:{id:'contrastSwitch', checked}});
  };
  changeContrast(true);
  assert.equal(document.documentElement.dataset.contrast, 'high');
  assert.equal(memory.get('cuentas-claras-high-contrast'), 'true');
  clickAction('gradeSettings');
  assert.match(element('dtab').innerHTML, /id="contrastSwitch" type="checkbox" role="switch" checked>/);
  changeContrast(false);
  assert.equal(document.documentElement.dataset.contrast, 'normal');
  assert.equal(memory.get('cuentas-claras-high-contrast'), 'false');
  assert.equal(document.documentElement.dataset.theme, 'jade');
  element('globalMax').value='4,5';
  assert.equal(document.documentElement.dataset.typeface, 'atkinson');
  clickAction('typography');
  assert.equal(element('dt').textContent, 'Tipografía');
  assert.equal((element('dtab').innerHTML.match(/data-typeface-option=/g) || []).length, 10);
  clickAction('selectTypeface', { typefaceOption: 'fraunces' });
  assert.equal(document.documentElement.dataset.typeface, 'fraunces');
  assert.equal(memory.get('cuentas-claras-typeface'), 'fraunces');
  element('dx').handlers.click();
  assert.match(element('dtab').innerHTML, /id="globalMax"[^>]*value="4,5"/);
  clickAction('themes');
  assert.equal(element('dt').textContent, 'Temas');
  assert.deepEqual([...element('dtab').innerHTML.matchAll(/data-theme="([^"]+)"/g)].map(match => match[1]),
    ['default','rose','red','white','blue','eclipse','jade','amber']);
  assert.match(element('dtab').innerHTML, /Eclipse total/);
  assert.match(element('dtab').innerHTML, /Bosque de jade/);
  assert.match(element('dtab').innerHTML, /Ámbar del desierto/);
  clickAction('selectTheme', { theme: 'eclipse' });
  assert.equal(document.documentElement.dataset.theme, 'eclipse');
  clickAction('selectTheme', { theme: 'blue' });
  assert.equal(document.documentElement.dataset.theme, 'blue');
  assert.equal(memory.get('cuentas-claras-theme'), 'blue');
  element('dx').handlers.click();
  assert.match(element('dtab').innerHTML, /id="globalMax"[^>]*value="4,5"/);
  clickAction('themes');
  assert.match(element('dtab').innerHTML, /data-theme="blue" aria-pressed="true"/);
  globalThis.getComputedStyle = () => ({getPropertyValue: () => ''});
  clickAction('editCustomTheme');
  element('customThemeName').value = 'Mi tema';
  element('customColor-background').value = '#eef4ff';
  assert.doesNotMatch(element('dtab').innerHTML, /customRadius/);
  element('customStroke').value = '3';
  element('customContrast').value = 'high';
  assert.equal(document.documentElement.style.get('--custom-radius'), '0px');
  assert.equal(document.documentElement.dataset.theme, 'blue');
  element('dgo').handlers.click();
  const custom = JSON.parse(memory.get('cuentas-claras-custom-themes'))[0];
  assert.equal(custom.name, 'Mi tema');
  assert.equal(memory.get('cuentas-claras-theme'), custom.id);
  assert.equal(document.documentElement.dataset.theme, 'custom');
  assert.equal(document.documentElement.dataset.contrast, 'high');
  assert.equal(document.documentElement.style.get('--custom-stroke'), '3px');
  clickAction('editCustomTheme', { themeId: custom.id });
  assert.match(element('dtab').innerHTML, /value="Mi tema"/);
  element('dx').handlers.click();
  clickAction('selectTheme', { theme: 'default' });
  assert.equal(document.documentElement.style.has('--custom-stroke'), false);
  element('dx').handlers.click();
  clickAction('typography');
  const fileInput = element('customFontFile');
  fileInput.id = 'customFontFile';
  fileInput.files = [{name:'Mi fuente.woff2'}];
  globalThis.FileReader = class {
    readAsDataURL() { this.result = 'data:font/woff2;base64,AQID'; this.onload(); }
  };
  globalThis.FontFace = class {
    constructor(family, bytes) { this.family = family; assert.deepEqual([...bytes],[1,2,3]); }
    async load() { return this; }
  };
  document.fonts = new Set();
  for (const handler of listeners.get('change')) handler({target:fileInput});
  await new Promise(resolve => setImmediate(resolve));
  const customFont = JSON.parse(memory.get('cuentas-claras-custom-fonts'))[0];
  assert.equal(customFont.name, 'Mi fuente');
  assert.equal(document.documentElement.dataset.typeface, customFont.id);
  assert.equal(document.documentElement.style.get('--ui-typeface'), customFont.id);
  assert.equal(document.fonts.size, 1);
  clickAction('selectTypeface', { typefaceOption: 'fraunces' });
  assert.equal(document.documentElement.style.has('--ui-typeface'), false);
  delete globalThis.getComputedStyle;
  delete globalThis.FileReader;
  delete globalThis.FontFace;
  element('dx').handlers.click();
  assert.match(element('dtab').innerHTML, /data-act="export"/);
  assert.match(element('dtab').innerHTML, /data-act="exportSettingsSchedule"/);
  assert.doesNotMatch(element('dtab').innerHTML, /id="exportScheduleSemester"/);
  assert.match(element('dtab').innerHTML, /data-act="import"/);
  assert.match(element('dtab').innerHTML, /data-act="wipeAll"/);
  element('globalMin').value='6';element('globalMax').value='5';
  element('dgo').handlers.click();
  assert.match(element('dmsg').textContent, /mínima/);
  assert.equal(element('dlg').hidden, false);
  element('globalMin').value='2,5';element('globalMax').value='4';
  element('dgo').handlers.click();
  const scaled=JSON.parse(memory.get('calc-notas-v2'));
  assert.deepEqual(scaled.gradeScale,{min:2.5,max:4});
  assert.equal(scaled.subjects[0].min,2.5);
  assert.equal(scaled.subjects[0].max,4);
  assert.equal(element('dlg').hidden,true);
  clickAction('gradeSettings');
  element('globalMin').value='3';element('globalMax').value='5';
  element('dgo').handlers.click();
  // El acceso abre una ventana independiente y conserva la página sin desplegarla.
  assert.match(element('app').innerHTML, /class="attendance-entry"/);
  assert.doesNotMatch(element('app').innerHTML, /data-id="faltas"|data-sem=/);
  element('attendanceDlg').hidden = true;
  element('cal').hidden = true;
  // Pulsar el espacio de la tarjeta abre el historial, sin registrar una falta.
  const shortcut = { closest: selector => selector === '.attendance-shortcut' ? shortcut : null };
  for (const handler of listeners.get('click') ?? []) handler({ target: shortcut });
  assert.equal(element('attendanceDlg').hidden, false);
  assert.equal(element('cal').hidden, true);
  element('attendanceClose').handlers.click();
  // El botón + conserva prioridad aunque esté dentro de la tarjeta.
  const addButton = { closest: selector => selector === '[data-act="addFalta"]' ? addButton : selector === '.attendance-shortcut' ? shortcut : null };
  for (const handler of listeners.get('click') ?? []) handler({ target: addButton });
  assert.equal(element('cal').hidden, false);
  assert.equal(element('attendanceDlg').hidden, true);
  element('cx').handlers.click();
  clickAction('openAttendance');
  assert.equal(element('attendanceDlg').hidden, false);
  assert.equal(element('app').inert, true);
  assert.doesNotMatch(element('attendanceContent').innerHTML, /Horario semanal/);
  element('attendanceClose').handlers.click();
  clickAction('openSchedule');
  assert.equal(element('attendanceTitle').textContent, 'Horario');
  assert.match(element('attendanceContent').innerHTML, /Horario semanal/);
  assert.deepEqual([...element('attendanceContent').innerHTML.matchAll(/<button[^>]+data-act="([^"]+)"/g)].map(match => match[1]),
    ['editHorario', 'exportScheduleImage']);
  assert.doesNotMatch(element('attendanceContent').innerHTML, /data-act="addFalta"|data-sem=/);
  element('attendanceClose').handlers.click();
  clickAction('openAttendance');
  assert.equal(element('attendanceTitle').textContent, 'Faltas de asistencia');
  assert.match(element('attendanceContent').innerHTML, /data-sem="start"/);
  assert.match(element('attendanceContent').innerHTML, /data-act="addFalta"/);
  element('attendanceClose').handlers.click();
  assert.equal(element('attendanceDlg').hidden, true);
  assert.equal(element('app').inert, false);
  clickAction('export');
  assert.equal(element('dlg').hidden, false);
  assert.equal(element('dqrexport').hidden, false);
  assert.equal(element('dqrimport').hidden, true);
  assert.equal(JSON.parse(element('dta').value).subjects.length, 1);
  element('dx').handlers.click();
  clickAction('editHorario');
  assert.equal(element('dgo').textContent, 'Guardar horario');
  assert.match(element('dtab').innerHTML, /data-hl-new/);
  assert.match(element('dtab').innerHTML, /Añadir materia/);
  assert.doesNotMatch(element('dtab').innerHTML, /Sin horario|Agregar horario|data-hl-edit/);
  assert.match(element('dtab').innerHTML, /data-time="s" value="07:00"/);
  const row = {dataset:{hlSubject:saved.subjects[0].id}};
  element('dtab').handlers.change({target:{
    dataset:{block:'0',time:'s'}, value:'08:00',
    closest: selector => selector === '[data-hl-subject]' ? row : null,
  }});
  element('dgo').handlers.click();
  assert.equal(JSON.parse(memory.get('calc-notas-v2')).subjects[0].blocks[0].s, '08:00');
  clickAction('editHorario');
  element('dtab').handlers.click({
    target: { closest: selector => selector === '[data-hl-new]' ? {} : null },
  });
  assert.equal(element('dt').textContent, 'Añadir materia');
  assert.doesNotMatch(element('dtab').innerHTML, /data-add-another/);
  assert.equal(element('dgo').textContent, 'Añadir materia');
  assert.equal(element('dx').textContent, 'Cerrar');
  // Cambiar de diálogo debe mostrar los controles de importación.
  clickAction('import');
  assert.equal(element('dgo').hidden, false);
  assert.equal(element('dqrimport').hidden, false);
  assert.equal(element('dqrexport').hidden, true);
  clickAction('gradeSettings');
  assert.equal(element('dt').textContent, 'Ajustes generales');
  assert.match(element('dtab').innerHTML, /Inteligencia artificial/);
  assert.match(element('dtab').innerHTML, /data-act="updateGradesAI"/);
  assert.match(element('dtab').innerHTML, /data-act="uploadScheduleAI"/);
  assert.match(element('dtab').innerHTML, /Conectar API de IA/);
  clickAction('updateGradesAI');
  assert.equal(element('dlg').hidden, true);
  assert.equal(element('gradesAiDlg').hidden, false);
  element('gradesAiClose').handlers.click();
  // Sin clave configurada, subir una foto desde IA abre el formulario de conexión.
  clickAction('gradeSettings');
  clickAction('uploadScheduleAI');
  assert.equal(element('onboardDlg').hidden, false);
  element('obAdjustAI').handlers.click();
  assert.equal(element('onboardDlg').hidden, true);
  assert.equal(element('dt').textContent, 'Conectar IA');
  assert.match(element('dtab').innerHTML, /id="aiProvider"/);
  assert.match(element('dtab').innerHTML, /OpenAI/);
  assert.match(element('dtab').innerHTML, /id="aiKey"/);
  element('aiProvider').value = 'deepseek';
  element('aiKey').value = 'sk-test';
  element('aiModel').value = 'deepseek-flash';
  element('aiBase').value = 'https://api.deepseek.com';
  element('aiRemember').checked = true;
  element('dgo').handlers.click();
  assert.equal(JSON.parse(memory.get('calc-notas-ai')).apiKey, 'sk-test');
  assert.equal(element('dlg').hidden, true);
  assert.equal(element('onboardDlg').hidden, false);
  element('onboardDlg').handlers.click({target:element('onboardDlg')});
  clickAction('gradeSettings');
  assert.match(element('dtab').innerHTML, /Gestionar API de IA/);
  clickAction('aiConfig');
  assert.equal(element('dt').textContent, 'Conectar IA');
  assert.match(element('dtab').innerHTML, /data-ai-test/);
  assert.match(element('dtab').innerHTML, /data-ai-clear/);
  element('dx').handlers.click();

  // La exportación por QR genera un SVG con la copia completa.
  clickAction('export');
  element('dqrexport').handlers.click();
  assert.equal(element('dt').textContent, 'Exportar por QR');
  assert.match(element('dtab').innerHTML, /<svg/);
  element('dx').handlers.click();

  // El botón de cámara abre el escáner y se puede cancelar.
  clickAction('import');
  element('dqrimport').handlers.click();
  assert.equal(element('qrScanDlg').hidden, false);
  assert.match(element('qrScanMsg').textContent, /cámara|navegador/i);
  element('qrScanCancel').handlers.click();
  assert.equal(element('qrScanDlg').hidden, true);
  element('dx').handlers.click();

  // Registrar una falta y eliminar la materia debe limpiar también esa falta.
  clickAction('openAttendance');
  clickAction('addFalta');
  const today = new Date();
  const dateKey = today.getFullYear() + '-' + ('0' + (today.getMonth() + 1)).slice(-2) + '-' + ('0' + today.getDate()).slice(-2);
  element('cgrid').handlers.click({ target: { closest: () => ({ dataset: { date: dateKey } }) } });
  assert.equal(element('attendanceDlg').hidden, false);
  assert.match(element('attendanceContent').innerHTML, /attendance-total">1</);
  assert.match(element('app').innerHTML, /<strong>1<\/strong>/);
  for (const handler of listeners.get('keydown') ?? []) handler({ key: 'Escape' });
  assert.equal(element('attendanceDlg').hidden, true);
  const subjectId = JSON.parse(memory.get('calc-notas-v2')).subjects[0].id;
  const deleteButton = {
    dataset: { act: 'delSub' }, textContent: 'Eliminar materia', style: {}, isConnected: true,
    hasAttribute() { return false; },
    closest(selector) {
      if (selector === 'button') return this;
      if (selector === '.card') return { dataset: { id: subjectId } };
      return null;
    },
  };
  const realSetTimeout = globalThis.setTimeout;
  globalThis.setTimeout = () => 0;
  try {
    for (const handler of listeners.get('click') ?? []) handler({ target: deleteButton });
    for (const handler of listeners.get('click') ?? []) handler({ target: deleteButton });
  } finally {
    globalThis.setTimeout = realSetTimeout;
  }
  const afterDelete = JSON.parse(memory.get('calc-notas-v2'));
  assert.equal(afterDelete.subjects.length, 0);
  assert.equal(afterDelete.absences.length, 0);

  // Crear y renombrar semestres mantiene el selector actualizado.
  clickAction('addSemester');
  element('semesterName').value='2027-1';
  element('semesterStart').value='2027-01-20';
  element('semesterEnd').value='2027-01-01';
  element('dgo').handlers.click();
  assert.match(element('dmsg').textContent,/posterior/);
  element('semesterEnd').value='2027-06-15';
  element('dgo').handlers.click();
  assert.match(element('semesterSelect').innerHTML,/2027-1/);
  assert.equal(JSON.parse(memory.get('calc-notas-v2')).semesters.length,2);
  assert.match(element('averageSummary').innerHTML, /Promedio acumulado de la carrera/);
  assert.equal(JSON.parse(memory.get('calc-notas-v2')).sem.start,'2027-01-20');
  assert.equal(JSON.parse(memory.get('calc-notas-v2')).sem.end,'2027-06-15');
  const beforeReorder = JSON.parse(memory.get('calc-notas-v2'));
  assert.equal(element('semesterOrderButton').hidden, false);
  clickAction('reorderSemesters');
  assert.match(element('dtab').innerHTML, /<ol class="semester-order-list">/);
  clickAction('moveSemester', { index: '1', direction: '-1' });
  element('dx').handlers.click();
  assert.deepEqual(JSON.parse(memory.get('calc-notas-v2')).semesters, beforeReorder.semesters);
  clickAction('reorderSemesters');
  clickAction('moveSemester', { index: '1', direction: '-1' });
  element('dgo').handlers.click();
  const afterReorder = JSON.parse(memory.get('calc-notas-v2'));
  assert.deepEqual(afterReorder.semesters, [...beforeReorder.semesters].reverse());
  assert.equal(afterReorder.activeSemesterId, beforeReorder.activeSemesterId);
  assert.match(element('semesterSelect').innerHTML, /selected>2027-1<\/option><option/);
  clickAction('gradeSettings');
  assert.doesNotMatch(element('dtab').innerHTML, /id="exportScheduleSemester"/);
  element('globalAbsencePct').value='20';
  element('degreeCredits').value='160';
  clickAction('exportSettingsSchedule');
  assert.equal(element('dt').textContent, 'Descargar horario');
  assert.match(element('dtab').innerHTML, /id="exportScheduleSemester"/);
  assert.match(element('dtab').innerHTML, /<option[^>]+selected>2027-1<\/option>/);
  element('exportScheduleSemester').value = JSON.parse(memory.get('calc-notas-v2')).activeSemesterId;
  element('dgo').handlers.click();
  assert.match(element('dmsg').textContent, /semestre no tiene un horario/);
  element('globalAbsencePct').value='';
  element('dx').handlers.click();
  assert.equal(element('dt').textContent, 'Ajustes generales');
  assert.match(element('dtab').innerHTML, /id="globalAbsencePct"[^>]*value="20"/);
  assert.match(element('dtab').innerHTML, /id="degreeCredits"[^>]*value="160"/);
  element('globalAbsencePct').value='20';
  element('dgo').handlers.click();
  assert.ok(JSON.parse(memory.get('calc-notas-v2')).semesters.every(x=>x.sem.pct===20));
  assert.equal(JSON.parse(memory.get('calc-notas-v2')).degreeCredits, 160);
  window.location.hash = '#estadisticas';
  windowListeners.get('hashchange')();
  assert.match(element('statisticsContent').innerHTML, /Créditos restantes<\/dt><dd>160<\/dd>/);
  window.location.hash = '';
  windowListeners.get('hashchange')();
  clickAction('renameSemester');
  element('semesterName').value='2027-2';
  element('dgo').handlers.click();
  assert.match(element('semesterSelect').innerHTML,/2027-2/);
  const fixture = {
    gradeScale: { min: 3, max: 5 }, absencePct: 20, activeSemesterId: 'second', subjects: [],
    semesters: [
      { id: 'first', name: '2027-1', subjects: [{ id: 'physics', name: 'Física', credits: '3', days: [1],
        blocks: [{ d: 1, s: '08:00', e: '10:00' }], rows: [{ label: 'Parcial', p: '40', g: '4.2' }] }],
        absences: [{ date: '2027-02-01', ids: ['physics'] }] },
      { id: 'second', name: '2027-2', subjects: [], absences: [], sem: { start: '2027-07-01', end: '2027-11-30' } },
    ],
  };
  function importText(value) {
    clickAction('import');
    element('dta').value = value;
    element('dgo').handlers.click();
  }
  function assertRestored() {
    const data = JSON.parse(memory.get('calc-notas-v2'));
    assert.deepEqual(data.semesters.map(period => period.name), ['2027-1', '2027-2']);
    assert.equal(data.activeSemesterId, data.semesters[1].id);
    assert.equal(data.sem.start, '2027-07-01');
    assert.equal(data.absencePct, 20);
    const first = data.semesters[0], subject = first.subjects[0];
    assert.equal(subject.name, 'Física');
    assert.equal(subject.credits, '3');
    assert.deepEqual(subject.blocks, fixture.semesters[0].subjects[0].blocks);
    assert.deepEqual(subject.rows[0], { label: 'Parcial', p: '40', g: '4.2', pred: '' });
    assert.equal(first.absences[0].date, '2027-02-01');
    assert.deepEqual(first.absences[0].ids, [subject.id]);
  }
  importText(JSON.stringify(fixture));
  clickAction('export');
  const backup = element('dta').value;
  assert.equal(Object.hasOwn(JSON.parse(backup), 'ai'), false);
  let downloadedName, downloadedBlob;
  const createObjectURL = URL.createObjectURL;
  const appendChild = document.body.appendChild;
  try {
    URL.createObjectURL = blob => { downloadedBlob = blob; return createObjectURL(blob); };
    document.body.appendChild = () => {};
    document.createElement = () => ({ click() { downloadedName = this.download; }, remove() {} });
    element('backupDownload').handlers.click();
  } finally {
    URL.createObjectURL = createObjectURL;
    document.body.appendChild = appendChild;
    delete document.createElement;
  }
  assert.match(downloadedName, /^cuentas-claras-\d{4}-\d{2}-\d{2}\.json$/);
  assert.equal(downloadedBlob.type, 'application/json');
  assert.equal(await downloadedBlob.text(), backup);
  importText('[{"name":"Materia temporal","rows":[]}]');
  assert.equal(JSON.parse(memory.get('calc-notas-v2')).subjects[0].name, 'Materia temporal');
  const beforeInvalid = memory.get('calc-notas-v2');
  importText('{');
  assert.match(element('dmsg').textContent, /No pude leer/);
  assert.equal(memory.get('calc-notas-v2'), beforeInvalid);
  importText(backup);
  assertRestored();

  importText('[{"name":"Materia temporal","rows":[]}]');
  const beforeFile = memory.get('calc-notas-v2');
  clickAction('import');
  const selectFile = file => element('backupFile').handlers.change.call({ files: [file] });
  await selectFile(new Blob(['{"subjects":[],"semesters":[null]}']));
  assert.match(element('dmsg').textContent, /No pude leer el archivo/);
  assert.equal(memory.get('calc-notas-v2'), beforeFile);
  await selectFile(downloadedBlob);
  assert.match(element('dmsg').textContent, /Copia lista/);
  assert.equal(memory.get('calc-notas-v2'), beforeFile);
  element('dgo').handlers.click();
  assertRestored();

  // Genera un QR real, convierte sus módulos a píxeles y restaura con el lector de imágenes.
  vm.runInThisContext(readFileSync(new URL('../assets/jsQR.js', import.meta.url), 'utf8'));
  const originalQr = globalThis.qrcode;
  let pixels;
  const qrImages = [];
  globalThis.qrcode = (...args) => {
    const qr = originalQr(...args);
    const make = qr.make;
    qr.make = () => {
      make();
      const size = (qr.getModuleCount() + 8) * 4;
      const data = new Uint8ClampedArray(size * size * 4).fill(255);
      for (let y = 16; y < size - 16; y++) {
        for (let x = 16; x < size - 16; x++) {
          if (!qr.isDark((y - 16) >> 2, (x - 16) >> 2)) continue;
          const offset = (y * size + x) * 4;
          data.fill(0, offset, offset + 3);
        }
      }
      pixels = { data, width: size, height: size };
      qrImages.push(pixels);
    };
    return qr;
  };
  try {
    clickAction('export');
    element('dqrexport').handlers.click();
    for (let page = 0; page < 10 && /data-qr-next>/.test(element('dtab').innerHTML); page++) {
      const next = { closest: selector => selector === '[data-qr-next]' ? next : null };
      for (const handler of listeners.get('click') ?? []) handler({ target: next });
    }
    assert.doesNotMatch(element('dtab').innerHTML, /data-qr-next>/);
  } finally {
    globalThis.qrcode = originalQr;
  }
  assert.ok(pixels);
  element('dx').handlers.click();
  importText('[{"name":"Materia temporal","rows":[]}]');
  try {
    globalThis.FileReader = class { readAsDataURL() { this.onload(); } };
    globalThis.Image = class {
      width = pixels.width;
      height = pixels.height;
      set src(value) { this.onload(); }
    };
    document.createElement = () => ({ getContext: () => ({ drawImage() {}, getImageData: () => pixels }) });
    clickAction('import');
    element('dqrimport').handlers.click();
    for (pixels of qrImages) element('qrScanFile').handlers.change.call({ files: [{}] });
    assert.equal(element('dt').textContent, 'Restaurar desde QR', element('qrScanMsg').textContent);
    assert.match(element('dtab').innerHTML, /<b>1<\/b> materia y <b>1<\/b> falta/);
    element('dgo').handlers.click();
    assertRestored();
  } finally {
    delete globalThis.FileReader;
    delete globalThis.Image;
    delete document.createElement;
  }
  // El borrado total limpia también la IA y la marca de bienvenida.
  memory.set('otra-app-preferencia','conservar');
  memory.set('cuentas-claras-preferencia-futura','borrar');
  memory.set(['nota','clara','theme'].join('-'),'rose');
  session.set('calc-notas-ai','borrar');
  session.set('calc-notas-deepseek','borrar');
  clickAction('wipeAll');
  assert.equal(element('dlg').hidden, false);
  assert.equal(element('dt').textContent, 'Eliminar todos los datos');
  const wipeBackup = JSON.parse(memory.get('calc-notas-v2'));
  assert.match(element('dtab').innerHTML, new RegExp(wipeBackup.semesters.length + ' semestre'));
  assert.match(element('dtab').innerHTML, /1 materia, incluidas las archivadas/);
  assert.match(element('dtab').innerHTML, /1 horario de materia y 1 registro de faltas/);
  assert.equal(element('dx').textContent, 'Cancelar');
  assert.equal(element('dgo').textContent, 'Eliminar todo');
  await element('dgo').handlers.click();
  assert.equal(element('dlg').hidden, true);
  assert.deepEqual([...memory], [['otra-app-preferencia','conservar']]);
  assert.equal(session.size, 0);
  assert.equal(document.documentElement.dataset.theme, 'default');
  assert.equal(document.documentElement.dataset.typeface, 'atkinson');
  assert.equal(document.fonts.size, 0);
  assert.equal(document.documentElement.dataset.contrast, 'normal');
  assert.match(element('app').innerHTML, /Aún no tienes materias/);
});

test('añade una materia usando solo su nombre', () => {
  clickAction('addSched');
  element('asName').value = 'Álgebra';
  element('dgo').handlers.click();
  const [subject] = JSON.parse(memory.get('calc-notas-v2')).subjects;
  assert.equal(subject.name, 'Álgebra');
  assert.deepEqual(subject.days, []);
  assert.deepEqual(subject.blocks, []);
  assert.equal(element('dlg').hidden, true);
  assert.doesNotMatch(element('app').innerHTML, /class="fbox"/);
  clickAction('editHorario');
  assert.match(element('dtab').innerHTML, /data-eday="1" aria-pressed="false"/);
  assert.doesNotMatch(element('dtab').innerHTML, /data-time=/);
  const fields = element('test-hl-fields');
  const row = {dataset:{hlSubject:subject.id},querySelector:()=>fields};
  const name = {dataset:{hlName:''},value:'Álgebra lineal',closest:()=>row};
  element('dtab').handlers.input({target:name});
  const day = {dataset:{eday:'1'},closest:selector=>selector === '[data-hl-subject]' ? row : null};
  element('dtab').handlers.click({target:{closest:selector=>
    selector === '[data-eday]' ? day : day.closest(selector)}});
  assert.match(fields.innerHTML, /data-eday="1" aria-pressed="true"/);
  assert.match(fields.innerHTML, /data-time="s"/);
  element('dgo').handlers.click();
  assert.deepEqual(JSON.parse(memory.get('calc-notas-v2')).subjects[0].days,[1]);
  assert.equal(JSON.parse(memory.get('calc-notas-v2')).subjects[0].name, 'Álgebra lineal');
  assert.match(element('app').innerHTML, /class="fbox"/);
});

test('la papelera pide confirmar el semestre y cancelar conserva sus datos', () => {
  const before=memory.get('calc-notas-v2');
  const selected=JSON.parse(before).semesters[0];
  clickAction('deleteSemester');
  assert.equal(element('dlg').hidden,false);
  assert.equal(element('dt').textContent,'¿Deseas eliminar el semestre «'+selected.name+'»?');
  assert.equal(element('dx').textContent,'Cancelar');
  assert.equal(memory.get('calc-notas-v2'),before);
  element('dx').handlers.click();
  assert.equal(element('dlg').hidden,true);
  assert.equal(memory.get('calc-notas-v2'),before);
  clickAction('deleteSemester');
  element('dgo').handlers.click();
  const after=JSON.parse(memory.get('calc-notas-v2'));
  assert.equal(after.semesters.some(x=>x.id===selected.id),false);
  assert.equal(after.semesters.length,1);
  assert.deepEqual(after.subjects,[]);
  assert.equal(element('dlg').hidden,true);
  assert.equal(element('dx').textContent,'Cerrar');
});
