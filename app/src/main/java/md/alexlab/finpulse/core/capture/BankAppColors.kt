package md.alexlab.finpulse.core.capture

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import md.alexlab.finpulse.domain.engine.BrandColorExtractor
import java.util.concurrent.ConcurrentHashMap

/** Brand colours of bank apps, read from their launcher icons and cached for the process. */
object BankAppColors {

    private const val ICON_SIZE = 48
    private val cache = ConcurrentHashMap<String, Int>()
    private const val NO_COLOR = 0

    /** Reads the icon; call off the main thread. Null when the app is not installed or its icon is neutral. */
    fun colorFor(context: Context, packageName: String): Int? {
        cache[packageName]?.let { return it.takeIf { c -> c != NO_COLOR } }
        val color = try {
            val icon = context.packageManager.getApplicationIcon(packageName)
            val bitmap = icon.toBitmap(ICON_SIZE, ICON_SIZE)
            val pixels = IntArray(ICON_SIZE * ICON_SIZE)
            bitmap.getPixels(pixels, 0, ICON_SIZE, 0, 0, ICON_SIZE, ICON_SIZE)
            BrandColorExtractor.dominantColor(pixels)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
        cache[packageName] = color ?: NO_COLOR
        return color
    }
}

/** The bank app's brand colour, or null while loading, when unknown, or for a null package. */
@Composable
fun rememberBankAppColor(packageName: String?): Color? {
    val context = LocalContext.current
    val state = produceState<Color?>(initialValue = null, packageName) {
        value = packageName?.let { pkg ->
            withContext(Dispatchers.Default) { BankAppColors.colorFor(context.applicationContext, pkg) }
        }?.let { Color(it) }
    }
    return state.value
}
