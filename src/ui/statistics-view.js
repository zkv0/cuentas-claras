import { esc, f, num } from '../core/utils.js';
import { semesterAverage, weightedAverage } from '../domain/averages.js';
import { calc } from '../domain/grades.js';

const outcomes = [
  ['passed', 'Aprobadas'],
  ['failed', 'Reprobadas'],
  ['pending', 'Sin nota definitiva'],
  ['invalid', 'Porcentajes por revisar'],
  ['cancelled', 'Canceladas'],
];

function summarizeSemester(semester) {
  const { subjects, absences } = semester;
  const results = Object.fromEntries(outcomes.map(([key]) => [key, { count: 0, credits: 0 }]));
  const subjectIds = new Set(subjects.map(subject => subject.id));
  let startedSubjects = 0;
  let attemptedCredits = 0;
  for (const subject of subjects) {
    const grade = calc(subject);
    const final = !grade.over && Math.abs(grade.graded - 100) <= .001;
    let status = 'pending';
    if (subject.cancelled) status = 'cancelled';
    else if (grade.over) status = 'invalid';
    else if (final) status = grade.earned >= grade.min - .0001 ? 'passed' : 'failed';

    const value = num(subject.credits);
    const credits = Number.isFinite(value) && value > 0 ? value : 0;
    results[status].count++;
    results[status].credits += credits;
    if (!subject.cancelled) {
      startedSubjects++;
      attemptedCredits += credits;
    }
  }
  return {
    semester, results, startedSubjects, attemptedCredits,
    average: semesterAverage(subjects),
    absences: absences.reduce((sum, absence) =>
      sum + [...new Set(absence.ids || [])].filter(id => subjectIds.has(id)).length, 0),
  };
}

const creditFormat = new Intl.NumberFormat('es-CO', { maximumFractionDigits: 6 });

function barChart(items, max) {
  return '<ul class="stats-bars">' + items.map(({name, value, label}) => `
    <li>
      <span>${esc(name)}</span><strong>${label}</strong>
      <div class="stats-track" aria-hidden="true">${value === null ? '' :
        `<span style="width:${Math.min(100, Math.max(0, value / max * 100))}%"></span>`}
      </div>
    </li>`).join('') + '</ul>';
}

export function statisticsHtml(semesters, scaleMax, degreeCredits) {
  const summaries = semesters.map(summarizeSemester);
  const subjects = semesters.flatMap(semester => semester.subjects);
  const academicAverage = weightedAverage(subjects);
  const approvedCredits = summaries.reduce((sum, item) => sum + item.results.passed.credits, 0);
  const totals = [
    ['Promedio acumulado de la carrera', academicAverage.value === null ? 'Sin datos' : f(academicAverage.value)],
    ['Materias cursadas', summaries.reduce((sum, item) => sum + item.startedSubjects, 0)],
    ['Créditos aprobados', creditFormat.format(approvedCredits)],
    ['Semestres', semesters.length],
  ];
  if (Number.isSafeInteger(degreeCredits) && degreeCredits > 0) {
    totals.splice(3, 0, ['Créditos restantes', creditFormat.format(Math.max(0, degreeCredits - approvedCredits))]);
  }
  const gradeBars = summaries.map(({semester, average}) => ({
    name: semester.name, value: average, label: average === null ? 'Sin promedio' : f(average),
  }));
  const absenceBars = summaries.map(({semester, absences}) => ({
    name: semester.name, value: absences, label: absences,
  }));
  return `<div class="statistics">
    <section class="stats-section" id="estadisticas-resumen" aria-labelledby="statsSummaryTitle">
      <h2 id="statsSummaryTitle">Resumen académico</h2>
      <dl class="stats-totals">${totals.map(([label, value]) => `<div><dt>${label}</dt><dd>${value}</dd></div>`).join('')}</dl>
    </section>
    ${subjects.length ? `<section class="stats-section" id="estadisticas-graficos" aria-labelledby="statsChartsTitle">
      <h2 id="statsChartsTitle">Gráficos por semestre</h2>
      <div class="stats-charts">
        <section class="stats-card">
          <h3>Promedio por semestre</h3>
          <p>Usa las notas calificadas hasta ahora. Escala de 0 a ${scaleMax}.</p>
          ${barChart(gradeBars, scaleMax)}
        </section>
        <section class="stats-card">
          <h3>Faltas por semestre</h3>
          <p>Cada materia marcada en una fecha suma una falta.</p>
          ${barChart(absenceBars, Math.max(1, ...absenceBars.map(item => item.value)))}
        </section>
      </div>
      <section class="stats-card">
        <h3>Materias aprobadas por semestre</h3>
        <ul class="stats-outcomes">${summaries.map(({semester, results, attemptedCredits}) => `
          <li>
            <div class="stats-outcome-heading">
              <strong>${esc(semester.name)}</strong>
              <span>${creditFormat.format(results.passed.credits)} de ${creditFormat.format(attemptedCredits)} créditos aprobados</span>
            </div>
            <div class="stats-track stats-stacked" aria-hidden="true">${outcomes.map(([key]) =>
              results[key].count ? `<span class="stats-${key}" style="flex-grow:${results[key].count}"></span>` : '').join('')}</div>
            <div class="stats-legend">${outcomes.filter(([key]) => key === 'passed' || results[key].count).map(([key, label]) => {
              const { count, credits } = results[key];
              const creditLabel = credits === 1 ? 'crédito' : 'créditos';
              return `<span><i class="stats-${key}" aria-hidden="true"></i>${label}: ${count} · ${creditFormat.format(credits)} ${creditLabel}</span>`;
            }).join('')}</div>
          </li>`).join('')}</ul>
      </section>
    </section>` : '<p class="stats-card">Agrega materias para ver tus gráficas por semestre.</p>'}
  </div>`;
}
