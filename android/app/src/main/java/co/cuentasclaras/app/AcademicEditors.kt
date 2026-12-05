package co.cuentasclaras.app

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable fun PeriodsSheet(repo: Repository, close: ()->Unit) {
    val book = repo.book
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf("") }
    val selected = book.periods.find { it.id == editing }
    if(editing != null) {
        var name by rememberSaveable(editing) { mutableStateOf(selected?.name ?: "Semestre ${book.periods.size+1}") }
        var start by rememberSaveable(editing) { mutableStateOf(selected?.start.orEmpty()) }
        var end by rememberSaveable(editing) { mutableStateOf(selected?.end.orEmpty()) }
        var error by rememberSaveable { mutableStateOf("") }
        Sheet(if(selected==null) "Nuevo semestre" else "Editar semestre",{editing=null}) {
            Field("Nombre",name,{name=it}); DateField("Inicio",start){start=it}; DateField("Fin",end){end=it}
            ErrorLine(error)
            Action("Guardar semestre") {
                runCatching {
                    require(name.isNotBlank()) { "Escribe un nombre." }; validateDates(start,end)
                    val p=(selected ?: Period()).copy(name=name.trim(),start=start,end=end)
                    val updated=if(selected==null) book.copy(periods=book.periods+p) else book.save(p)
                    repo.save(updated.copy(selected=p.id)); close()
                }.onFailure { error=it.message ?: "Revisa los datos." }
            }
            if(selected!=null) TextButton({deleting=selected.id}) { Text("Eliminar semestre") }
        }
    } else Sheet("Semestres",close) {
        book.periods.forEachIndexed { i,p ->
            Column {
                Entry(p.name,if(p.id==book.selected) "Semestre activo" else "${p.subjects.size} materias",icon=Icons.Outlined.School) { repo.save(book.copy(selected=p.id));close() }
                Row {
                    TextButton({editing=p.id}) { Text("Editar") }
                    TextButton({repo.save(book.copy(periods=book.periods.move(i,-1)))},enabled=i>0){Text("Subir")}
                    TextButton({repo.save(book.copy(periods=book.periods.move(i,1)))},enabled=i<book.periods.lastIndex){Text("Bajar")}
                }
            }
        }
        Action("Crear semestre",icon=Icons.Outlined.Add){editing=""}
    }
    book.periods.find { it.id==deleting }?.let { p ->
        Confirm("Eliminar ${p.name}","Se eliminarán sus materias, notas, horario y faltas.",{deleting=""}) {
            repo.save(book.remove(p)); deleting=""; editing=null
        }
    }
}

@Composable fun SubjectEditor(original: Subject?, book: Book, close:()->Unit, save:(Subject)->Unit) {
    var name by rememberSaveable { mutableStateOf(original?.name.orEmpty()) }
    var credits by rememberSaveable { mutableStateOf(original?.credits?.display().orEmpty()) }
    // Save the draft across activity recreation using primitive strings.
    var encoded by rememberSaveable { mutableStateOf(original?.blocks.orEmpty().joinToString(";") { "${it.day}|${it.start}|${it.end}" }) }
    val blocks = if(encoded.isBlank()) emptyList() else encoded.split(';').map { val v=it.split('|'); Block(v[0].toInt(),v[1],v[2]) }
    var error by rememberSaveable { mutableStateOf("") }
    var edit by rememberSaveable { mutableIntStateOf(-1) }
    fun replace(items: List<Block>) { encoded=items.joinToString(";") { "${it.day}|${it.start}|${it.end}" } }
    if(edit>=0) {
        BlockEditor(blocks.getOrNull(edit),{edit=-1}) { b ->
            val next=blocks.toMutableList(); if(edit==next.size) next.add(b) else next[edit]=b
            replace(next.distinct()); edit=-1
        }
        return
    }
    Sheet(if(original==null) "Añadir materia" else "Editar materia",close) {
        Field("Nombre de la materia",name,{name=it}); Field("Créditos",credits,{credits=it},numeric=true)
        Heading("Horario",Icons.Outlined.Schedule)
        blocks.forEachIndexed { index,b ->
            Row(verticalAlignment=Alignment.CenterVertically) {
                TextButton({edit=index},Modifier.weight(1f)) {Text("${weekdays[b.day]} · ${b.start.ifEmpty { "Sin hora" }} ${b.end}") }
                TextButton({replace(blocks.filterIndexed { i,_ -> i!=index })}) {Text("Quitar")}
            }
        }
        OutlinedButton({edit=blocks.size}) { Text("Añadir bloque de clase") }
        ErrorLine(error)
        Action("Guardar materia") {
            runCatching {
                require(name.isNotBlank()) { "Escribe el nombre de la materia." }
                require(book.active.subjects.none { it.id!=original?.id && it.name.key()==name.key() }) { "Ya existe una materia con ese nombre en este semestre." }
                save((original ?: Subject(name.trim())).copy(name=name.trim(),credits=numeric(credits,"los créditos",0.0..100000.0),blocks=blocks))
            }.onFailure { error=it.message ?: "Revisa la materia." }
        }
    }
}

@Composable fun BlockEditor(block: Block?, close:()->Unit, save:(Block)->Unit) {
    var day by rememberSaveable { mutableIntStateOf(block?.day ?: 1) }
    var start by rememberSaveable { mutableStateOf(block?.start?.ifBlank { "08:00" } ?: "08:00") }
    var end by rememberSaveable { mutableStateOf(block?.end?.ifBlank { "10:00" } ?: "10:00") }
    Sheet("Bloque de clase",close) {
        Choice("Día",weekdays[day],weekOrder.map { weekdays[it] }) {day=weekdays.indexOf(it)}
        TimeField("Inicio",start){start=it}; TimeField("Fin",end){end=it}
        if(end<=start) ErrorLine("La clase debe terminar después de la hora de inicio.")
        Action("Guardar bloque",end>start){save(Block(day,start,end))}
    }
}

@Composable fun SubjectSheet(repo: Repository, s: Subject, close:()->Unit, edit:()->Unit) {
    val book=repo.book; val p=book.active
    var gradeIndex by rememberSaveable(s.id) { mutableIntStateOf(-1) }
    var deleting by rememberSaveable { mutableStateOf(false) }
    fun update(next: Subject) = repo.save(book.save(p.save(next)))
    if(gradeIndex>=0) {
        GradeEditor(s.rows.getOrNull(gradeIndex),book,{gradeIndex=-1},{ if(gradeIndex in s.rows.indices) update(s.copy(rows=s.rows.filterIndexed { i,_->i!=gradeIndex }));gradeIndex=-1 }) { grade ->
            val rows=s.rows.toMutableList()
            if(gradeIndex==rows.size) rows.add(grade) else rows[gradeIndex]=grade
            update(s.copy(rows=rows));gradeIndex=-1
        }
        return
    }
    Sheet(s.name,close) {
        val r=s.result(book.min)
        Heading("Acumulado · ${r.earned.display()}",Icons.Outlined.Calculate)
        Text(r.status(book)); Muted("${r.graded.display()} % calificado · ${r.assigned.display()} % asignado")
        if(s.blocks.isNotEmpty()) {
            val n=p.absences.count { s.id in it.value }
            val limit=p.allowed(s,book.absencePct)
            Muted("$n faltas" + (limit?.let { " · Máximo permitido: $it" } ?: ""))
        }
        s.rows.forEachIndexed { i,g ->
            Entry(g.label.ifBlank { "Evaluación ${i+1}" },
                "${g.p?.display() ?: "—"} %  ·  ${g.g?.display() ?: "Pendiente"}" + (g.pred?.let { "  ·  Predicción ${it.display()}" } ?: ""),icon=Icons.Outlined.Assignment) { gradeIndex=i }
        }
        Action("Agregar nota",icon=Icons.Outlined.NoteAdd){gradeIndex=s.rows.size}
        OutlinedButton(edit) { Text("Editar materia y horario") }
        Row {
            val index=p.subjects.indexOf(s)
            TextButton({repo.save(book.save(p.copy(subjects=p.subjects.move(index,-1))))},enabled=index>0){Text("Subir")}
            TextButton({repo.save(book.save(p.copy(subjects=p.subjects.move(index,1))))},enabled=index<p.subjects.lastIndex){Text("Bajar")}
            TextButton({update(s.copy(archived=!s.archived,cancelled=false));close()}){Text(if(s.archived) "Restaurar" else "Archivar")}
        }
        TextButton({deleting=true}){Text("Eliminar materia",color=MaterialTheme.colorScheme.error)}
    }
    if(deleting) Confirm("Eliminar materia","Se eliminarán las notas, el horario y las faltas de ${s.name}.",{deleting=false}) {
        repo.save(book.save(p.remove(s)));close()
    }
}

@Composable fun GradeEditor(original: Grade?, book: Book, close:()->Unit, remove:()->Unit, save:(Grade)->Unit) {
    var name by rememberSaveable { mutableStateOf(original?.label.orEmpty()) }
    var p by rememberSaveable { mutableStateOf(original?.p?.display().orEmpty()) }
    var g by rememberSaveable { mutableStateOf(original?.g?.display().orEmpty()) }
    var pred by rememberSaveable { mutableStateOf(original?.pred?.display().orEmpty()) }
    var error by rememberSaveable { mutableStateOf("") }
    var confirm by rememberSaveable { mutableStateOf(false) }
    Sheet(if(original==null) "Agregar nota" else "Editar evaluación",close) {
        Field("Nombre de la evaluación",name,{name=it})
        Field("Porcentaje (%)",p,{p=it},true); Field("Nota obtenida",g,{g=it},true)
        if(g.isBlank()) Field("Predicción opcional",pred,{pred=it},true)
        ErrorLine(error)
        Action("Guardar nota"){
            runCatching {
                val pct=numeric(p,"el porcentaje",0.0..100.0,true)
                require(pct!!>0) { "El porcentaje debe ser mayor que cero." }
                save(Grade(name.trim(),pct,numeric(g,"la nota",0.0..book.max),if(g.isBlank()) numeric(pred,"la predicción",0.0..book.max) else null))
            }.onFailure {error=it.message ?: "Revisa la evaluación."}
        }
        if(original!=null) TextButton({confirm=true}) { Text("Eliminar evaluación") }
    }
    if(confirm) Confirm("Eliminar evaluación","Se quitará esta evaluación de la materia.",{confirm=false},okay=remove)
}
