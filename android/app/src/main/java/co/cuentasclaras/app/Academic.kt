package co.cuentasclaras.app

import java.text.Normalizer
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.Locale
import java.util.UUID
import kotlin.math.abs
import kotlin.math.floor

fun id(): String = UUID.randomUUID().toString()
fun String.key() = Normalizer.normalize(trim(), Normalizer.Form.NFD)
    .replace(Regex("\\p{M}+"), "").lowercase(Locale.ROOT).replace(Regex("\\s+"), " ")
fun String.decimal() = trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }
fun Double.display() = String.format(Locale.forLanguageTag("es-CO"), "%.2f", this).trimEnd('0').trimEnd(',', '.')
fun Double?.averageText() = this?.display() ?: "Sin promedio"

data class Grade(val label: String = "", val p: Double? = null, val g: Double? = null, val pred: Double? = null)
data class Block(val day: Int, val start: String = "", val end: String = "")
data class Subject(val name: String, val id: String = id(), val credits: Double? = null,
    val rows: List<Grade> = emptyList(), val blocks: List<Block> = emptyList(),
    val archived: Boolean = false, val cancelled: Boolean = false)
data class Period(val name: String = "Semestre 1", val id: String = id(), val start: String = "", val end: String = "",
    val subjects: List<Subject> = emptyList(), val absences: Map<String, Set<String>> = emptyMap()) {
    fun save(subject: Subject) = copy(subjects = if (subjects.any { it.id == subject.id })
        subjects.map { if (it.id == subject.id) subject else it } else subjects + subject)
    fun remove(subject: Subject) = copy(subjects = subjects.filterNot { it.id == subject.id },
        absences = absences.mapValues { it.value - subject.id }.filterValues { it.isNotEmpty() })
}
data class Book(val periods: List<Period> = listOf(Period()), val selected: String = periods.first().id,
    val min: Double = 3.0, val max: Double = 5.0, val absencePct: Double? = null, val totalCredits: Int? = null) {
    val active get() = periods.first { it.id == selected }
    fun save(period: Period) = copy(periods = periods.map { if (it.id == period.id) period else it })
    fun remove(period: Period): Book {
        val rest = periods.filterNot { it.id == period.id }.ifEmpty { listOf(Period()) }
        return copy(periods = rest, selected = if (period.id == selected) rest.first().id else selected)
    }
}
fun <T> List<T>.move(index: Int, offset: Int): List<T> {
    if (index !in indices || index + offset !in indices) return this
    return toMutableList().apply { add(index + offset, removeAt(index)) }
}
data class Result(val earned: Double, val graded: Double, val assigned: Double, val projection: Double, val need: Double?) {
    val over get() = assigned > 100.001
    val final get() = !over && abs(graded - 100) <= .001
    fun status(book: Book) = when {
        over -> "Revisa los porcentajes"
        assigned == 0.0 -> "Sin evaluaciones"
        final -> if (earned >= book.min - .0001) "Aprobada" else "Reprobada"
        need == null -> "Proyección · ${projection.display()}"
        need <= 0 -> "Mínima alcanzada"
        need > book.max -> "Fuera de alcance · ${need.display()}"
        else -> "Necesitas ${need.display()}"
    }
}
fun Subject.result(min: Double): Result {
    val weighted = rows.filter { (it.p ?: 0.0) > 0 }
    val graded = weighted.filter { it.g != null }
    val earned = graded.sumOf { it.p!! * it.g!! / 100 }
    val gradedPct = graded.sumOf { it.p!! }
    val assigned = weighted.sumOf { it.p!! }
    val pending = weighted.filter { it.g == null }
    val projection = earned + pending.sumOf { it.p!! * (it.pred ?: 0.0) / 100 }
    val open = pending.filter { it.pred == null }.sumOf { it.p!! }.takeIf { it > .0001 } ?: (100 - assigned)
    return Result(earned, gradedPct, assigned, projection, if (open > .0001) (min - projection) * 100 / open else null)
}
fun Period.average(book: Book): Double? {
    val grades = subjects.filterNot { it.cancelled }.map { it to it.result(book.min) }
        .filter { !it.second.over && it.second.graded > 0 }
    if (grades.isEmpty()) return null
    val weighted = grades.all { (it.first.credits ?: 0.0) > 0 }
    fun weight(s: Subject) = if (weighted) s.credits!! else 1.0
    return grades.sumOf { (s, r) -> r.earned * 100 / r.graded * weight(s) } / grades.sumOf { weight(it.first) }
}
fun Book.careerAverage(): Double? {
    val finals = periods.flatMap { it.subjects }.filter { !it.cancelled && (it.credits ?: 0.0) > 0 && it.result(min).final }
    return if (finals.isEmpty()) null else finals.sumOf { it.result(min).earned * it.credits!! } / finals.sumOf { it.credits!! }
}
fun Period.allowed(subject: Subject, pct: Double?): Int? {
    if (pct == null || start.isBlank() || end.isBlank() || subject.blocks.isEmpty()) return null
    val first = LocalDate.parse(start)
    val length = ChronoUnit.DAYS.between(first, LocalDate.parse(end)) + 1
    val days = subject.blocks.map { it.day }.toSet()
    val classes = length / 7 * days.size + (0 until (length % 7).toInt()).count { (first.dayOfWeek.value + it) % 7 in days }
    return if (classes > 0) floor(classes * pct / 100 + 1e-9).toInt() else null
}
val weekdays = listOf("Domingo", "Lunes", "Martes", "Miércoles", "Jueves", "Viernes", "Sábado")
val weekOrder = listOf(1, 2, 3, 4, 5, 6, 0)
