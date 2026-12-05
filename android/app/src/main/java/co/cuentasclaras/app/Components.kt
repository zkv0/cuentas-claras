package co.cuentasclaras.app

import android.app.DatePickerDialog
import android.app.TimePickerDialog
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable fun Sheet(title: String, close: () -> Unit, body: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(onDismissRequest=close,sheetState=rememberModalBottomSheetState(skipPartiallyExpanded=true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(start=20.dp,end=20.dp,bottom=24.dp),
            verticalArrangement=Arrangement.spacedBy(12.dp)) {
            Text(title,style=MaterialTheme.typography.headlineSmall,fontWeight=FontWeight.SemiBold)
            body()
        }
    }
}
@Composable fun Field(label: String, value: String, change: (String)->Unit, numeric: Boolean = false, multi: Boolean = false, secret: Boolean = false) {
    OutlinedTextField(value,change,Modifier.fillMaxWidth(),label={ Text(label) },singleLine=!multi,
        minLines=if (multi) 3 else 1,maxLines=if (multi) 10 else 1,
        visualTransformation=if(secret) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions=KeyboardOptions(keyboardType=when { secret -> KeyboardType.Password; numeric -> KeyboardType.Decimal; else -> KeyboardType.Text }))
}
@Composable fun IconTile(icon:ImageVector, danger:Boolean=false) {
    val colors=MaterialTheme.colorScheme
    val fill=if(danger) colors.errorContainer else colors.surfaceContainerHighest
    val preferred=if(danger) colors.onErrorContainer else colors.primary
    val light= maxOf(preferred.luminance(),fill.luminance())
    val dark= minOf(preferred.luminance(),fill.luminance())
    val tint=if((light+.05f)/(dark+.05f)>=3f) preferred else if(fill.luminance()>.179f) Color.Black else Color.White
    Surface(shape=MaterialTheme.shapes.small,color=fill) {
        Box(Modifier.size(36.dp),contentAlignment=Alignment.Center){ Icon(icon,null,Modifier.size(21.dp),tint=tint) }
    }
}
@Composable fun SectionPanel(content:@Composable ColumnScope.()->Unit) {
    Surface(modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.large,color=MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(12.dp),verticalArrangement=Arrangement.spacedBy(8.dp),content=content)
    }
}
@Composable fun Action(label: String, enabled: Boolean = true, icon:ImageVector=Icons.Outlined.Save, click: ()->Unit) {
    Button(onClick=click,modifier=Modifier.fillMaxWidth(),enabled=enabled,shape=MaterialTheme.shapes.medium) {
        Icon(icon,null,Modifier.size(20.dp)); Spacer(Modifier.width(8.dp)); Text(label)
    }
}
@Composable fun Entry(title: String, detail: String = "", icon:ImageVector=Icons.Outlined.MenuBook, danger:Boolean=false, click: ()->Unit) {
    Surface(onClick=click,modifier=Modifier.fillMaxWidth(),shape=MaterialTheme.shapes.medium) {
        Row(Modifier.padding(12.dp),verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        IconTile(icon,danger)
        Column(Modifier.weight(1f),verticalArrangement=Arrangement.spacedBy(3.dp)) {
            Text(title,style=MaterialTheme.typography.titleMedium)
            if(detail.isNotBlank()) Muted(detail)
        }
        }
    }
}
@Composable fun Muted(text: String) { Text(text,color=MaterialTheme.colorScheme.onSurfaceVariant,style=MaterialTheme.typography.bodyMedium) }
@Composable fun Heading(text: String,icon:ImageVector?=null) {
    Row(verticalAlignment=Alignment.CenterVertically,horizontalArrangement=Arrangement.spacedBy(10.dp)){
        if(icon!=null) IconTile(icon)
        Text(text,style=MaterialTheme.typography.titleLarge,fontWeight=FontWeight.SemiBold)
    }
}
@Composable fun ErrorLine(error: String) { if(error.isNotBlank()) Text(error,color=MaterialTheme.colorScheme.error) }
@Composable fun Confirm(title: String, detail: String, close: ()->Unit, label: String = "Eliminar", okay: ()->Unit) {
    AlertDialog(onDismissRequest=close,title={Text(title)},text={Text(detail)},dismissButton={TextButton(close){ Text("Volver") }},
        confirmButton={TextButton(okay){ Text(label) }})
}
@Composable fun DateField(title: String, value: String, optional: Boolean = true, onDate:(String)->Unit) {
    val context = LocalContext.current
    Row(verticalAlignment=Alignment.CenterVertically) {
        OutlinedButton({
            val d = runCatching { LocalDate.parse(value) }.getOrDefault(LocalDate.now())
            DatePickerDialog(context,{ _,y,m,day -> onDate(LocalDate.of(y,m+1,day).toString()) },d.year,d.monthValue-1,d.dayOfMonth).show()
        },Modifier.weight(1f)) { Text("$title · ${value.ifBlank { "Elegir fecha" }}") }
        if(optional && value.isNotBlank()) TextButton({onDate("")}) { Text("Quitar") }
    }
}
@Composable fun TimeField(label: String, value: String, onTime:(String)->Unit) {
    val context = LocalContext.current
    OutlinedButton({
        val t = runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.of(8,0))
        TimePickerDialog(context,{_,h,m -> onTime(String.format(Locale.ROOT,"%02d:%02d",h,m))},t.hour,t.minute,true).show()
    }) { Text("$label · ${value.ifBlank { "Hora" }}") }
}
@Composable fun Choice(label: String, value: String, options: List<String>, select:(String)->Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton({open=true}) { Text("$label · $value ▾") }
        DropdownMenu(open,{open=false}) { options.forEach { opt -> DropdownMenuItem(text={Text(opt)},onClick={open=false; select(opt)}) } }
    }
}
fun numeric(text: String, label: String, range: ClosedFloatingPointRange<Double>, required: Boolean = false): Double? {
    if(text.isBlank() && !required) return null
    return requireNotNull(text.decimal()?.takeIf { it in range }) { "Revisa $label." }
}
