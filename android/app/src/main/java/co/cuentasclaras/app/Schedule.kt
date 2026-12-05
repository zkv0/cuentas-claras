package co.cuentasclaras.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material.icons.Icons
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.time.LocalDate

private fun Period.schedule() = subjects.filterNot { it.archived || it.cancelled }.flatMap { s -> s.blocks.map { s to it } }
@Composable fun ScheduleScreen(period: Period, edit:(String)->Unit, save:(Subject,List<Block>)->Unit) {
    val classes=period.schedule()
    val slots=classes.map { it.second.start to it.second.end }.distinct().sortedWith(compareBy({it.first},{it.second}))
    var day by rememberSaveable { mutableIntStateOf(1) }
    var cell by rememberSaveable { mutableIntStateOf(-1) }
    var target by rememberSaveable { mutableIntStateOf(1) }
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        SectionPanel {
        Heading("Horario semanal",Icons.Outlined.CalendarMonth)
        if(slots.isEmpty()) Muted("Añade un bloque de clase desde una materia.") else {
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1.3f))
                weekOrder.forEach { Text(weekdays[it].take(2),Modifier.weight(1f),style=MaterialTheme.typography.labelMedium) }
            }
            slots.forEachIndexed { i,(start,end) ->
                Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.spacedBy(2.dp)) {
                    Text(start.ifBlank { "—" }+"\n"+end,Modifier.weight(1.3f),style=MaterialTheme.typography.labelSmall)
                    weekOrder.forEach { d ->
                        val here=classes.filter { (_,b)->b.day==d && b.start==start && b.end==end }
                        Box(Modifier.weight(1f).heightIn(min=42.dp).background(if(here.isEmpty()) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.primaryContainer,MaterialTheme.shapes.small)
                            .clickable { day=d;target=d;cell=i }.padding(2.dp),contentAlignment=Alignment.Center) {
                            Text(here.joinToString(" / ") { it.first.name },maxLines=3,overflow=TextOverflow.Ellipsis,
                                color=if(here.isEmpty()) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onPrimaryContainer,style=MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }
        }
        Choice("Agenda",weekdays[day],weekOrder.map {weekdays[it]}) {day=weekdays.indexOf(it)}
        val today=classes.filter { it.second.day==day }.sortedBy { it.second.start }
        if(today.isEmpty()) Muted("Sin clases este día.")
        today.forEach { (s,b)->Entry(s.name,if(b.start.isBlank()) "Sin hora definida" else "${b.start} – ${b.end}"){edit(s.id)} }
        if(classes.isEmpty()) period.subjects.filterNot { it.archived }.forEach { s->Entry(s.name,"Editar horario"){edit(s.id)} }
    }
    slots.getOrNull(cell)?.let { (start,end)->
        val block=Block(target,start,end)
        Sheet("${weekdays[target]} · ${start.ifBlank { "Sin hora" }} $end",{cell=-1}) {
            period.subjects.filterNot {it.archived}.forEach { s->
                val checked=block in s.blocks
                Entry(s.name,if(checked) "Quitar de esta casilla" else "Asignar a esta casilla") {
                    save(s,if(checked) s.blocks-block else s.blocks+block);cell=-1
                }
            }
        }
    }
}

// Draw the complete week at export resolution, independent of device width and scrolling.
fun scheduleImage(p: Period, background: Int, surface: Int, ink: Int, accent: Int): Bitmap {
    val classes=p.schedule()
    val slots=classes.map { it.second.start to it.second.end }.distinct().sortedWith(compareBy({it.first},{it.second}))
    val w=1800; val margin=40; val timeWidth=150; val cell=(w-margin*2-timeWidth)/7
    val paint=Paint(Paint.ANTI_ALIAS_FLAG)
    fun lines(name: String): List<String> {
        paint.textSize=23f
        val words=name.split(Regex("\\s+"));val out=mutableListOf<String>();var line=""
        words.forEach { word ->
            if(line.isNotEmpty() && paint.measureText("$line $word")>cell-20) {out+=line;line=""}
            var rest=word
            while(paint.measureText(rest)>cell-20) {
                val n=paint.breakText(rest,true,(cell-20).toFloat(),null).coerceAtLeast(1)
                if(line.isNotEmpty()){out+=line;line=""};out+=rest.take(n);rest=rest.drop(n)
            }
            line=listOf(line,rest).filter { it.isNotEmpty() }.joinToString(" ")
        }
        if(line.isNotEmpty())out+=line
        return out
    }
    val rows=slots.map { slot -> weekOrder.map { day -> classes.filter { (_,b)->b.day==day && b.start==slot.first && b.end==slot.second }.flatMap { lines(it.first.name) } } }
    val heights=rows.map { row->maxOf(80,24+31*row.maxOf { it.size }) }
    val height=210+heights.sum()
    require(height<=14000) { "El horario es demasiado grande para una sola imagen." }
    val bitmap=Bitmap.createBitmap(w,height,Bitmap.Config.ARGB_8888)
    val c=Canvas(bitmap);c.drawColor(background)
    fun label(value:String,x:Int,y:Int,size:Int,color:Int,bold:Boolean=false) {
        paint.color=color;paint.textSize=size.toFloat();paint.typeface=if(bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        c.drawText(value,x.toFloat(),y.toFloat(),paint)
    }
    label(p.name,margin,68,44,ink,true);label("Cuentas Claras · Horario semanal",margin,112,26,accent)
    weekOrder.forEachIndexed { i,d->label(weekdays[d],margin+timeWidth+i*cell+8,166,25,ink,true) }
    var top=184
    rows.forEachIndexed { i,row ->
        label(slots[i].first,margin,top+30,23,ink);label(slots[i].second,margin,top+60,23,ink)
        row.forEachIndexed { col,names->
            val x=margin+timeWidth+col*cell;paint.color=surface
            c.drawRoundRect(x.toFloat(),top.toFloat(),(x+cell-4).toFloat(),(top+heights[i]-4).toFloat(),10f,10f,paint)
            names.forEachIndexed { j,name->label(name,x+8,top+29+31*j,23,ink) }
        }
        top+=heights[i]
    }
    return bitmap
}

@Composable fun AttendanceScreen(book: Book, edit:(String)->Unit) {
    val p=book.active
    Column(verticalArrangement=Arrangement.spacedBy(10.dp)) {
        Heading("Faltas de asistencia",Icons.Outlined.EventBusy)
        p.subjects.filter { !it.archived && it.blocks.isNotEmpty() }.forEach { s ->
            val count=p.absences.count { s.id in it.value };val limit=p.allowed(s,book.absencePct)
            Text(s.name,style=MaterialTheme.typography.titleMedium)
            Muted("$count faltas" + (limit?.let { " · $it permitidas" } ?: ""))
        }
        Action("Registrar por fecha",icon=Icons.Outlined.EventBusy){edit(LocalDate.now().toString())}
        if(p.absences.isEmpty()) Muted("Sin faltas registradas.")
        p.absences.toSortedMap(reverseOrder()).forEach { (date,ids) ->
            Entry(date,p.subjects.filter { it.id in ids }.joinToString { it.name },icon=Icons.Outlined.EventBusy){edit(date)}
        }
    }
}
@Composable fun AbsenceSheet(repo: Repository, initial: String, close:()->Unit) {
    val book=repo.book; val p=book.active
    var date by rememberSaveable { mutableStateOf(initial) }
    var ids by rememberSaveable(date) { mutableStateOf(ArrayList(p.absences[date].orEmpty())) }
    val day=LocalDate.parse(date).dayOfWeek.value%7
    val options=p.subjects.filter { it.id in p.absences[date].orEmpty() || (!it.archived && it.blocks.any { b->b.day==day }) }
    Sheet("Registrar faltas",close) {
        DateField("Fecha",date,false){date=it}
        if(options.isEmpty()) Muted("No tienes clases programadas para esta fecha.")
        options.forEach { s->
            Row(Modifier.fillMaxWidth().clickable { ids=ArrayList(if(s.id in ids) ids-s.id else ids+s.id) },verticalAlignment=Alignment.CenterVertically) {
                Checkbox(s.id in ids,null);Spacer(Modifier.width(8.dp));Text(s.name)
            }
        }
        Action("Guardar faltas",options.isNotEmpty()){
            val next=if(ids.isEmpty()) p.absences-date else p.absences+(date to ids.toSet())
            repo.save(book.save(p.copy(absences=next)));close()
        }
    }
}
