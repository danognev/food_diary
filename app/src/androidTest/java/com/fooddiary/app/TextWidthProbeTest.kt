package com.fooddiary.app

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fooddiary.app.ui.theme.numStyle
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class TextWidthProbeTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun probe() {
        val instr = InstrumentationRegistry.getInstrumentation()
        val out = StringBuilder()
        instr.runOnMainSync {
            // measure via ComposeTextMeasurer isn't trivial outside composition; use android Paint
            // with our bundled font resource directly
            val words = listOf("Январь", "Февраль", "Декабрь", "Ноябрь", "Август", "2026")
            val sps = listOf(38f, 30f, 26f, 22f, 18f, 14f, 11f)
            val ctx = instr.targetContext
            val typeface = androidx.core.content.res.ResourcesCompat.getFont(ctx, com.fooddiary.app.R.font.unbounded)
            val density = ctx.resources.displayMetrics.density
            for (w in words) {
                for (s in sps) {
                    val paint = android.text.TextPaint().apply {
                        this.typeface = typeface
                        this.textSize = s * density
                    }
                    val px = paint.measureText(w)
                    out.append("$w ${s}sp ${ctx.resources.displayMetrics.densityDpi}dpi -> ${(px / density).toInt()}dp\n")
                }
            }
        }
        val f = File(instr.targetContext.cacheDir, "widths.txt")
        f.writeText(out.toString())
    }
}
