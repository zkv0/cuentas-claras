package co.cuentasclaras.app

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener
import java.time.LocalDate
import java.time.LocalTime

fun obj(vararg fields: Pair<String, Any?>) = JSONObject().apply { fields.forEach { (k,v) -> put(k, v ?: JSONObject.NULL) } }
fun JSONArray.objects() = (0 until length()).map { getJSONObject(it) }
fun JSONObject.str(key: String) = if (isNull(key)) "" else get(key).toString().trim()
fun JSONObject.number(key: String): Double? {
    val value = str(key)
    if (value.isEmpty()) return null
    return requireNotNull(value.decimal()) { "Valor numérico inválido en $key." }
}
fun normalizedTime(value: String): String {
    if (value.isBlank()) return ""
    val parts = value.split(':')
    require(parts.size == 2) { "Hora inválida." }
    return LocalTime.of(parts[0].toInt(), parts[1].toInt()).toString()
}
fun validateDates(start: String, end: String) {
    listOf(start, end).filter { it.isNotEmpty() }.forEach { LocalDate.parse(it) }
    require(start.isEmpty() || end.isEmpty() || start <= end) { "La fecha final debe ser posterior al inicio." }
}
object Backup {
    fun encode(book: Book): String {
        fun subject(s: Subject) = obj("id" to s.id, "name" to s.name, "credits" to (s.credits ?: ""),
            "min" to book.min, "max" to book.max, "archived" to s.archived, "cancelled" to s.cancelled,
            "rows" to JSONArray(s.rows.map { obj("label" to it.label, "p" to (it.p ?: ""), "g" to (it.g ?: ""), "pred" to (it.pred ?: "")) }),
            "days" to JSONArray(s.blocks.map { it.day }.distinct()),
            "blocks" to JSONArray(s.blocks.map { obj("d" to it.day, "s" to it.start, "e" to it.end) }))
        fun period(p: Period) = obj("id" to p.id, "name" to p.name,
            "subjects" to JSONArray(p.subjects.map(::subject)), "sem" to obj("start" to p.start, "end" to p.end, "pct" to (book.absencePct ?: "")),
            "absences" to JSONArray(p.absences.map { (date,ids) -> obj("id" to date, "date" to date, "ids" to JSONArray(ids.toList())) }))
        return period(book.active).apply {
            put("app","cuentas-claras"); put("version",2); put("semesters",JSONArray(book.periods.map(::period)))
            put("activeSemesterId",book.selected); put("gradeScale",obj("min" to book.min, "max" to book.max))
            put("absencePct",book.absencePct ?: ""); put("degreeCredits",book.totalCredits ?: JSONObject.NULL)
        }.toString()
    }

    private fun period(o: JSONObject, renew: Boolean = false): Period {
        val dates = o.optJSONObject("sem") ?: JSONObject()
        validateDates(dates.str("start"), dates.str("end"))
        val mapping = mutableMapOf<String,String>()
        val subjects = o.getJSONArray("subjects").objects().map { s ->
            val original = s.str("id")
            val sid = if (renew || original.isEmpty()) id() else original
            if (original.isNotEmpty()) require(mapping.put(original, sid) == null) { "Identificador de materia repetido." }
            val blocks = (s.optJSONArray("blocks") ?: JSONArray()).objects().map {
                val day = it.getInt("d"); require(day in 0..6)
                Block(day, normalizedTime(it.str("s")), normalizedTime(it.str("e")))
            }.toMutableList()
            s.optJSONArray("days")?.let { days -> for (i in 0 until days.length()) {
                val day = days.getInt(i); require(day in 0..6)
                if (blocks.none { it.day == day }) blocks.add(Block(day))
            } }
            Subject(s.str("name").ifEmpty { "Materia" },sid,s.number("credits"),
                s.getJSONArray("rows").objects().map { Grade(it.str("label"),it.number("p"),it.number("g"),it.number("pred")) },
                blocks.distinct(),s.optBoolean("archived"),s.optBoolean("cancelled"))
        }
        val absences = mutableMapOf<String,Set<String>>()
        (o.optJSONArray("absences") ?: JSONArray()).objects().forEach { a ->
            val date = LocalDate.parse(a.getString("date")).toString()
            val refs = a.getJSONArray("ids")
            val ids = (0 until refs.length()).mapNotNull { mapping[refs.getString(it)] }.toSet()
            if (ids.isNotEmpty()) absences[date] = absences[date].orEmpty() + ids
        }
        return Period(o.str("name").ifEmpty { "Semestre 1" },o.str("id").ifEmpty { id() },
            dates.str("start"),dates.str("end"),subjects,absences)
    }
    fun decode(text: String, current: Book = Book()): Book {
        require(text.length <= 8_000_000) { "La copia supera 8 MB." }
        val data = JSONTokener(text.trim()).nextValue()
        val o = if (data is JSONArray) obj("subjects" to data) else data as? JSONObject ?: error("Copia inválida.")
        if (!o.has("semesters")) {
            val incoming = period(o, true)
            val active = current.active
            return current.save(active.copy(subjects = active.subjects + incoming.subjects,
                start = active.start.ifEmpty { incoming.start }, end = active.end.ifEmpty { incoming.end },
                absences = (active.absences.keys + incoming.absences.keys).associateWith { active.absences[it].orEmpty() + incoming.absences[it].orEmpty() }))
        }
        val periods = o.getJSONArray("semesters").objects().map { period(it) }
        require(periods.isNotEmpty() && periods.distinctBy { it.id }.size == periods.size) { "Semestres inválidos." }
        val selected = periods.find { it.id == o.str("activeSemesterId") } ?: periods.first()
        val scale = o.optJSONObject("gradeScale") ?: o.optJSONArray("subjects")?.optJSONObject(0)
        val min = scale?.number("min") ?: 3.0; val max = scale?.number("max") ?: 5.0
        val pct = o.number("absencePct") ?: o.optJSONObject("sem")?.number("pct")
        require(max > 0 && min in 0.0..max && (pct == null || pct in 0.0..100.0)) { "Escala o asistencia inválida." }
        return Book(periods,selected.id,min,max,pct,o.optInt("degreeCredits",0).takeIf { it > 0 })
    }
}
