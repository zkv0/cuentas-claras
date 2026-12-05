package co.cuentasclaras.app

import org.json.JSONObject
import org.json.JSONArray

val importKinds=listOf("Horario","Notas","Malla curricular")
fun promptFor(kind:String,book: Book):String {
    val shape=when(kind) {
        "Horario" -> """{"materias":[{"nombre":"…","bloques":[{"dia":1,"inicio":"08:00","fin":"10:00"}]}]}"""
        "Notas" -> """{"materias":[{"nombre":"…","creditos":null,"estado":"activa","evidenciaCancelacion":"","evaluaciones":[{"nombre":"…","porcentaje":20,"nota":null}]}]}"""
        else -> """{"semestres":[{"nombre":"…","materias":[{"nombre":"…","creditos":null}]}]}"""
    }
    return "Transcribe every visible subject from the image into this JSON structure: $shape. Return JSON only. Preserve Spanish names. " +
        "Use null for unknown grades or credits. Never invent values. Use 24-hour times. Sunday=0, Monday=1, Saturday=6. " +
        "Mark a course as cancelada only with an explicit cancellation in the image; copy the evidence. Grade range 0–${book.max}. " +
        (if(kind=="Malla curricular") "" else "Match these existing names when appropriate: "+book.active.subjects.joinToString { it.name })
}
data class ImportPlan(val book:Book,val lines:List<String>)
private fun JSONObject.name()=str("nombre").also {require(it.isNotBlank()){"Hay una materia o semestre sin nombre."}}
private fun List<JSONObject>.uniqueNames(): List<JSONObject> = also { items->
    require(items.distinctBy {it.name().key()}.size==items.size){"Hay nombres repetidos en la respuesta."}
    require(items.isNotEmpty()){"No se detectaron materias o semestres."}
}
private fun JSONObject.credits():Double? = number("creditos")?.also {require(it>=0){"Créditos inválidos."}}
fun planImport(source:String,kind:String,book:Book):ImportPlan {
    val cleaned=source.trim().removePrefix("\uFEFF").removePrefix("\u0060\u0060\u0060json").removePrefix("\u0060\u0060\u0060").removeSuffix("\u0060\u0060\u0060").trim()
    val data=JSONObject(cleaned)
    val lines=mutableListOf<String>()
    if(kind=="Malla curricular") {
        var periods=book.periods
        data.getJSONArray("semestres").objects().uniqueNames().forEach { o->
            val name=o.name();val matches=periods.filter {it.name.key()==name.key()}
            require(matches.size<=1){"Hay varios semestres llamados $name."}
            val current=matches.singleOrNull()
            val p=current ?: Period(name)
            val incoming=o.getJSONArray("materias").objects().uniqueNames().map { s->Subject(s.name(),credits=s.credits()) }
            val known=p.subjects.map {it.name.key()}.toSet()
            val added=incoming.filterNot {it.name.key() in known}
            lines += (if(current==null) "Crear " else "Combinar con ")+name+" · ${added.size} nuevas, ${incoming.size-added.size} existentes"
            val next=p.copy(subjects=p.subjects+added)
            periods=if(current==null) periods+next else periods.map {if(it.id==p.id) next else it}
        }
        return ImportPlan(book.copy(periods=periods),lines)
    }
    val period=book.active
    var result=period
    val seen=mutableSetOf<String>()
    data.getJSONArray("materias").objects().uniqueNames().forEach { o->
        val name=o.name();val k=name.key();seen+=k
        val matches=period.subjects.filter {it.name.key()==k}
        require(matches.size<=1){"Nombre ambiguo: $name."}
        val original=matches.singleOrNull() ?: Subject(name)
        val updated=if(kind=="Horario"){
            val blocks=(o.optJSONArray("bloques") ?: JSONArray()).objects().map { b->
                val day=b.getInt("dia");val start=normalizedTime(b.str("inicio"));val end=normalizedTime(b.str("fin"))
                require(day in 0..6 && start.isNotEmpty() && end>start){"Revisa el día o las horas de $name."};Block(day,start,end)
            }.distinct().toMutableList()
            o.optJSONArray("dias")?.let { days -> for(i in 0 until days.length()) {
                val d=days.getInt(i);require(d in 0..6);if(blocks.none {it.day==d}) blocks+=Block(d)
            } }
            require(blocks.isNotEmpty()){"Falta el horario de $name."}
            lines+="$name · "+blocks.joinToString { "${weekdays[it.day]} ${it.start}–${it.end}" }
            original.copy(blocks=blocks)
        } else {
            val credits=o.credits() ?: original.credits
            if(o.str("estado").key()=="cancelada"){
                require(Regex("\\b(cancelad[oa]s?|retirad[oa]s?)\\b").containsMatchIn(o.str("evidenciaCancelacion").key())){"Falta evidencia de cancelación en $name."}
                lines+="$name · Cancelada y archivada";original.copy(credits=credits,archived=true,cancelled=true,rows=emptyList())
            } else {
                require(!original.cancelled){"Restaura $name antes de actualizar sus notas."}
                val rows=o.getJSONArray("evaluaciones").objects().map { r->
                    val pct=r.number("porcentaje");val g=r.number("nota")
                    require(pct!=null && pct>0 && pct<=100 && (g==null || g in 0.0..book.max)){"Nota o porcentaje inválido en $name."}
                    Grade(r.str("nombre"),pct,g)
                }
                require(rows.sumOf { it.p!! }<=100.001){"Los porcentajes de $name superan 100 %."}
                val named=rows.map {it.label.key()}.filter {it.isNotBlank()};require(named.size==named.distinct().size){"Evaluación repetida en $name."}
                lines+="$name · ${rows.size} evaluaciones"+(credits?.let { " · ${it.display()} créditos" } ?: "")
                original.copy(rows=rows,credits=credits)
            }
        }
        result=result.save(updated)
    }
    if(kind=="Notas") period.subjects.filter { it.name.key() !in seen && it.rows.isNotEmpty() }.forEach { s->
        result=result.save(s.copy(rows=emptyList()));lines+="${s.name} · Se quitarán sus evaluaciones al faltar en la captura."
    }
    return ImportPlan(book.save(result),lines)
}
