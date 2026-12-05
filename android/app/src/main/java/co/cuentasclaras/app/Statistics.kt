package co.cuentasclaras.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable private fun Metric(label:String,value:String,modifier: Modifier) {
    Card(modifier) { Column(Modifier.padding(14.dp)) { Muted(label);Text(value,style=MaterialTheme.typography.headlineSmall) } }
}
@Composable fun StatisticsScreen(book: Book) {
    val subjects=book.periods.flatMap {it.subjects}
    fun outcome(s: Subject):String {
        val r=s.result(book.min)
        return when { s.cancelled->"Canceladas";r.over->"Porcentajes por revisar";!r.final->"En curso";r.earned>=book.min-.0001->"Aprobadas";else->"Reprobadas" }
    }
    val credits=subjects.filter { outcome(it)=="Aprobadas" }.sumOf { it.credits ?: 0.0 }
    val maxAbs=book.periods.maxOf {p->p.absences.values.sumOf {it.size}}.coerceAtLeast(1)
    Column(verticalArrangement=Arrangement.spacedBy(14.dp)) {
        Heading("Progreso académico",Icons.Outlined.BarChart)
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Metric("Promedio de carrera",book.careerAverage().averageText(),Modifier.weight(1f))
            Metric("Materias cursadas",subjects.count { !it.cancelled }.toString(),Modifier.weight(1f))
        }
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
            Metric("Créditos aprobados",credits.display(),Modifier.weight(1f))
            Metric("Créditos restantes",book.totalCredits?.let { (it-credits).coerceAtLeast(0.0).display() } ?: "Sin meta",Modifier.weight(1f))
        }
        Heading("Semestres · ${book.periods.size}",Icons.Outlined.School)
        book.periods.forEach {p->
            val avg=p.average(book);val absenceCount=p.absences.values.sumOf {it.size}
            Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(8.dp)) {
                Text(p.name,style=MaterialTheme.typography.titleLarge)
                Text("Promedio · ${avg.averageText()}"); LinearProgressIndicator(progress={((avg ?: 0.0)/book.max).toFloat().coerceIn(0f,1f)},modifier=Modifier.fillMaxWidth())
                Text("Faltas · $absenceCount"); LinearProgressIndicator(progress={absenceCount.toFloat()/maxAbs},modifier=Modifier.fillMaxWidth())
                p.subjects.groupBy(::outcome).forEach { (name,items)->Muted("$name · ${items.size}    ${items.sumOf {it.credits ?: 0.0}.display()} créditos") }
            } }
        }
    }
}
