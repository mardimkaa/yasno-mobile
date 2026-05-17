package app.yasno.core.common

import android.content.Context
import androidx.annotation.StringRes

/**
 * Wrapper for string resources that works in both ViewModel (no Context)
 * and Composable (has Context) layers.
 */
sealed interface UiText {
    data class Resource(@StringRes val resId: Int, val args: List<Any> = emptyList()) : UiText
    data class Literal(val text: String) : UiText

    fun asString(context: Context): String = when (this) {
        is Resource -> context.getString(resId, *args.toTypedArray())
        is Literal -> text
    }

    companion object {
        fun literal(text: String): UiText = Literal(text)
        fun resource(@StringRes resId: Int, vararg args: Any): UiText = Resource(resId, args.toList())
    }
}
