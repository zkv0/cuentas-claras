package co.cuentasclaras.app

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Planner(repo: Repository) {
    val book = repo.book
    val period = book.active
    val tabs = listOf("Materias","Horario","Faltas","Progreso")
    val icons = listOf(Icons.Outlined.MenuBook,Icons.Outlined.CalendarMonth,Icons.Outlined.EventBusy,Icons.Outlined.BarChart)
    var page by rememberSaveable { mutableStateOf("Materias") }
    var dialog by rememberSaveable { mutableStateOf("") }
    var subjectId by rememberSaveable { mutableStateOf("") }
    var editDate by rememberSaveable { mutableStateOf("") }
    var query by rememberSaveable { mutableStateOf("") }
    val subject = period.subjects.find { it.id == subjectId }
    val close = { dialog = "" }
    val snacks = remember { SnackbarHostState() }
    LaunchedEffect(repo.message) { if(repo.message.isNotBlank()) { snacks.showSnackbar(repo.message); repo.message="" } }
    BackHandler(dialog.isEmpty() && page != "Materias") { page="Materias" }
    Scaffold(snackbarHost={SnackbarHost(snacks)},topBar={
        TopAppBar(title={Text(if(page in tabs) "Cuentas Claras" else page,style=MaterialTheme.typography.titleLarge)},
            navigationIcon={if(page !in tabs) IconButton({page="Materias"}){ Icon(Icons.Default.ArrowBack,"Volver") }},
            actions={if(page in tabs) {
                Surface(shape=MaterialTheme.shapes.medium,color=MaterialTheme.colorScheme.surfaceContainer){ Row {
                IconButton({query="";dialog="search"}){Icon(Icons.Default.Search,"Buscar materias")}
                IconButton({page="Ajustes generales"}){Icon(Icons.Default.Settings,"Ajustes generales")} } }
            }})
    },bottomBar={ if(page in tabs) NavigationBar {
        tabs.forEachIndexed { i,t -> NavigationBarItem(page==t,{page=t},icon={Icon(icons[i],null)},label={Text(t)},alwaysShowLabel=true) }
    }},floatingActionButton={
        if(page in tabs.take(3)) FloatingActionButton(onClick={
            subjectId=""
            when(page) { "Faltas" -> { editDate=java.time.LocalDate.now().toString(); dialog="absence" }; else -> dialog="subject" }
        }) { Icon(Icons.Default.Add,if(page=="Faltas") "Registrar falta" else "Añadir materia") }
    }) { insets ->
        key(page,period.id) {
            LazyColumn(Modifier.fillMaxSize().padding(insets),contentPadding=PaddingValues(start=16.dp,end=16.dp,top=12.dp,bottom=88.dp),
                verticalArrangement=Arrangement.spacedBy(10.dp)) {
                if(page in tabs.take(3)) item { SectionPanel {
                    Row(Modifier.fillMaxWidth(),verticalAlignment=Alignment.CenterVertically) {
                        IconTile(Icons.Outlined.School)
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(period.name,style=MaterialTheme.typography.headlineMedium,fontWeight=FontWeight.Bold)
                            Muted("Promedio · ${period.average(book).averageText()}")
                        }
                        TextButton({dialog="periods"}) { Text("Semestres ▾") }
                    }
                } }
                when(page) {
                    "Materias" -> {
                        item { Row { FilledTonalButton({page="Importar con IA"},shape=MaterialTheme.shapes.medium) { Icon(Icons.Outlined.AutoAwesome,null,Modifier.size(18.dp));Spacer(Modifier.width(8.dp));Text("Importar con IA") }
                            if(repo.canUndo) TextButton({repo.undo()}) { Text("Deshacer importación") } } }
                        if(period.subjects.isEmpty()) item { Entry("Añadir tu primera materia","Registra notas, créditos y horarios.",icon=Icons.Outlined.LibraryAdd) { subjectId="";dialog="subject" } }
                        for(archived in listOf(false,true)) {
                            val list=period.subjects.filter { it.archived==archived }
                            if(archived && list.isNotEmpty()) item { Heading("Archivadas",Icons.Outlined.Archive) }
                            items(list.size,key={list[it].id}) { i ->
                                val s=list[i]; val r=s.result(book.min)
                                ElevatedCard(onClick={subjectId=s.id;dialog="detail"},modifier=Modifier.fillMaxWidth()) {
                                    Column(Modifier.padding(16.dp),verticalArrangement=Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)) { IconTile(Icons.Outlined.MenuBook); Text(s.name,style=MaterialTheme.typography.titleMedium,fontWeight=FontWeight.SemiBold) }
                                        Text(if(s.cancelled) "Cancelada" else r.status(book),color=MaterialTheme.colorScheme.primary)
                                        val attendance = if(s.blocks.isEmpty()) "" else "    ·    ${period.absences.count { s.id in it.value }} faltas"
                                        Muted("Acumulado ${r.earned.display()} / ${book.max.display()}$attendance")
                                        LinearProgressIndicator(progress={ (r.graded/100).toFloat().coerceIn(0f,1f) },modifier=Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    }
                    "Horario" -> item { ScheduleScreen(period,{subjectId=it;dialog="subject"},{s,blocks->repo.save(book.save(period.save(s.copy(blocks=blocks))))}) }
                    "Faltas" -> item { AttendanceScreen(book) { editDate=it;dialog="absence" } }
                    "Progreso" -> item { StatisticsScreen(book) }
                    "Ajustes generales" -> item { SettingsScreen(repo,{page="Importar con IA"},{page="Apariencia"}) }
                    "Apariencia" -> item { AppearanceScreen(repo) }
                    "Importar con IA" -> item { ImportScreen(repo) }
                }
            }
        }
    }
    when(dialog) {
        "periods" -> PeriodsSheet(repo,close)
        "subject" -> SubjectEditor(subject,book,close) { s -> repo.save(book.save(period.save(s))); subjectId=s.id;dialog="detail" }
        "detail" -> if(subject!=null) SubjectSheet(repo,subject,close,{dialog="subject"})
        "absence" -> AbsenceSheet(repo,editDate,close)
        "search" -> Sheet("Buscar materias",close) {
            Field("Nombre de la materia",query,{query=it})
            if(query.isNotBlank()) {
                val terms=query.key().split(' ')
                val matches=book.periods.flatMap { p -> p.subjects.filter { s -> terms.all { it in s.name.key() } }.map { p to it } }
                if(matches.isEmpty()) Muted("Ninguna materia coincide.")
                matches.forEach { (p,s)->Entry(s.name,p.name){repo.save(book.copy(selected=p.id));subjectId=s.id;page="Materias";dialog="detail"} }
            }
        }
    }
}
