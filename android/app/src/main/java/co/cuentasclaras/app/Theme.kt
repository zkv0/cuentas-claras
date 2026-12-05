package co.cuentasclaras.app

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp

val palettes = linkedMapOf(
    "Grafito" to listOf("121815","1C2520","A6DBB9","E8F1E9","B6C5BB"),
    "Rosa" to listOf("FCEAF2","FFF6FA","A12D65","452539","6B485E"),
    "Carmesí" to listOf("050505","181617","FF475E","FFF0F1","C4B2B5"),
    "Porcelana" to listOf("F7F8FA","FFFFFF","303A49","20252D","535D6B"),
    "Cielo" to listOf("C5E2FF","E3F1FF","164BB0","102D53","2B496E"),
    "Eclipse" to listOf("000000","101015","C4BBFF","F3F2FF","A6A4B7"),
    "Jade" to listOf("071A14","102B22","85E3B4","E4F7ED","B1D2C1"),
    "Ámbar" to listOf("211911","302419","F5BB78","F9EFDD","CAB8A6")
)
fun hex(s: String) = Color(android.graphics.Color.parseColor("#" + s.removePrefix("#")))
private fun onColor(c: Color) = if (c.luminance() > .179f) Color.Black else Color.White
val fonts = listOf("Atkinson Hyperlegible Next","Sistema","Serif","Monoespaciada","Condensada","Redondeada","Ligera","Media","Fina","Negra","Manuscrita")
@Composable fun AppTheme(a: Appearance, fileName:String?=null, content: @Composable () -> Unit) {
    val palette = palettes[a.theme] ?: listOf(a.background,a.surface,a.accent,a.ink,a.muted)
    val (bg, surface, accent, text, muted) = palette.map(::hex)
    val base = if (bg.luminance() < .3f) darkColorScheme() else lightColorScheme()
    val ink = if (a.contrast) onColor(surface) else text
    val panel = androidx.compose.ui.graphics.lerp(surface,ink,if(a.contrast) .16f else .055f)
    val tile = androidx.compose.ui.graphics.lerp(surface,accent,if(a.contrast) .36f else .20f)
    val scheme = base.copy(primary=accent,onPrimary=onColor(accent),secondary=accent,background=bg,onBackground=if (a.contrast) onColor(bg) else text,
        surface=surface,onSurface=ink,surfaceContainer=panel,surfaceContainerLow=surface,surfaceContainerHigh=panel,surfaceContainerHighest=tile,
        surfaceVariant=surface,onSurfaceVariant=if (a.contrast) ink else muted,outline=if (a.contrast) ink else muted.copy(alpha=.7f),
        secondaryContainer=accent,onSecondaryContainer=onColor(accent),primaryContainer=accent,onPrimaryContainer=onColor(accent))
    fun systemFont(name:String) = FontFamily(android.graphics.Typeface.create(name,android.graphics.Typeface.NORMAL))
    val context=androidx.compose.ui.platform.LocalContext.current
    val family = remember(a.font,fileName) { when {
        fileName!=null -> runCatching { FontFamily(android.graphics.Typeface.createFromFile(java.io.File(context.filesDir,"fonts/"+fileName))) }.getOrDefault(FontFamily.SansSerif)
        a.font=="Atkinson Hyperlegible Next" -> FontFamily(androidx.compose.ui.text.font.Font(R.font.atkinson))
        else -> when(a.font) {
        "Serif" -> FontFamily.Serif; "Monoespaciada" -> FontFamily.Monospace; "Manuscrita" -> FontFamily.Cursive
        "Condensada" -> systemFont("sans-serif-condensed"); "Redondeada" -> systemFont("sans-serif-rounded")
        "Ligera" -> systemFont("sans-serif-light"); "Media" -> systemFont("sans-serif-medium")
        "Fina" -> systemFont("sans-serif-thin"); "Negra" -> systemFont("sans-serif-black"); else -> FontFamily.SansSerif
    } } }
    val type = Typography()
    fun TextStyle.font() = copy(fontFamily=family)
    val shape = RoundedCornerShape(a.radius.dp)
    MaterialTheme(scheme, Shapes(shape,shape,shape,shape,shape),type.copy(
        bodyLarge=type.bodyLarge.font(),bodyMedium=type.bodyMedium.font(),bodySmall=type.bodySmall.font(),
        titleLarge=type.titleLarge.font(),titleMedium=type.titleMedium.font(),titleSmall=type.titleSmall.font(),
        headlineSmall=type.headlineSmall.font(),headlineMedium=type.headlineMedium.font(),
        labelLarge=type.labelLarge.font(),labelMedium=type.labelMedium.font(),labelSmall=type.labelSmall.font()),content)
}
