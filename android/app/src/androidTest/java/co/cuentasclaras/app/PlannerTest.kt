package co.cuentasclaras.app

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Rule
import org.junit.Test

class PlannerTest {
    @get:Rule val ui=createAndroidComposeRule<MainActivity>()
    @Test fun recordGradeAndReopenAfterRecreation() {
        ui.onNodeWithContentDescription("Añadir materia").performClick()
        ui.onNodeWithText("Nombre de la materia").performTextInput("Cálculo integral")
        ui.onNodeWithText("Créditos").performTextInput("4")
        ui.onNodeWithText("Guardar materia").performScrollTo().performClick()
        ui.onNodeWithText("Agregar nota").performScrollTo().performClick()
        ui.onNodeWithText("Porcentaje (%)").performTextInput("100")
        ui.onNodeWithText("Nota obtenida").performTextInput("4,2")
        ui.onNodeWithText("Guardar nota").performScrollTo().performClick()
        ui.onNodeWithText("Acumulado · 4,2").assertExists()
        ui.activityRule.scenario.recreate()
        ui.onNodeWithText("Acumulado · 4,2").assertExists()
        androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
            .sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_BACK)
        ui.onNodeWithText("Progreso").performClick()
        ui.onNodeWithText("Créditos aprobados").assertExists()
        ui.onNodeWithText("Promedio de carrera").assertExists()
    }
}
