package md.alexlab.finpulse.core.model

import android.content.Context
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

/**
 * User-visible text produced outside the UI layer (engines, use cases, ViewModels),
 * resolved against the current locale only when displayed.
 *
 * Args may themselves be [UiText]; they are resolved recursively, so localized
 * fragments (e.g. a fallback account name) can be nested inside a sentence.
 */
sealed interface UiText {
    data class Res(@param:StringRes val id: Int, val args: List<Any> = emptyList()) : UiText
    data class Plural(@param:PluralsRes val id: Int, val quantity: Int, val args: List<Any> = listOf(quantity)) : UiText
    data class Raw(val value: String) : UiText

    fun asString(context: Context): String = when (this) {
        is Raw -> value
        is Res -> context.getString(id, *resolveArgs(context))
        is Plural -> context.resources.getQuantityString(id, quantity, *resolveArgs(context))
    }

    private fun resolveArgs(context: Context): Array<Any> {
        val raw = when (this) {
            is Res -> args
            is Plural -> args
            is Raw -> emptyList()
        }
        return raw.map { if (it is UiText) it.asString(context) else it }.toTypedArray()
    }

    companion object {
        fun res(@StringRes id: Int, vararg args: Any): UiText = Res(id, args.toList())
        fun plural(@PluralsRes id: Int, quantity: Int, vararg args: Any): UiText =
            Plural(id, quantity, if (args.isEmpty()) listOf(quantity) else args.toList())
    }
}

@Composable
fun UiText.asString(): String = asString(LocalContext.current)
