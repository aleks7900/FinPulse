package md.alexlab.finpulse.domain.model

import md.alexlab.finpulse.R
import md.alexlab.finpulse.core.ui.getCategoryDisplayName
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import kotlinx.serialization.Serializable

enum class InsightType {
    INFO,
    WARNING,
    SUCCESS,
    DANGER
}

enum class InsightAction {
    VIEW_BUDGET,
    VIEW_SUBSCRIPTIONS,
    VIEW_TRANSACTIONS,
    VIEW_SAVINGS,
    NONE
}

@Serializable
data class FinancialInsight(
    val id: String,
    val type: InsightType,
    val title: String,
    val description: String,
    val actionType: InsightAction = InsightAction.NONE,
    val timestamp: Long = System.currentTimeMillis(),
    val titleRes: Int? = null,
    val titleArgs: List<String> = emptyList(),
    val descriptionRes: Int? = null,
    val descriptionArgs: List<String> = emptyList(),
    val categoryId: String? = null
)

@Composable
fun FinancialInsight.getLocalizedTitle(): String {
    if (titleRes != null) {
        val resolvedArgs = if (categoryId != null && titleArgs.isNotEmpty()) {
            val localizedCat = getCategoryDisplayName(categoryId, titleArgs[0])
            listOf(localizedCat) + titleArgs.drop(1)
        } else {
            titleArgs
        }
        return localizedString(titleRes, resolvedArgs)
    }
    return title
}

@Composable
fun FinancialInsight.getLocalizedDescription(): String {
    if (descriptionRes != null) {
        val resolvedArgs = if (categoryId != null && descriptionArgs.isNotEmpty()) {
            val localizedCat = getCategoryDisplayName(categoryId, descriptionArgs[0])
            listOf(localizedCat) + descriptionArgs.drop(1)
        } else {
            descriptionArgs
        }
        return localizedString(descriptionRes, resolvedArgs)
    }
    return description
}

/**
 * Resources without arguments must not go through the formatter: texts such as "(>20%)" contain a
 * bare `%`, which `String.format` rejects with UnknownFormatConversionException.
 */
@Composable
private fun localizedString(res: Int, args: List<String>): String =
    if (args.isEmpty()) stringResource(res) else stringResource(res, *args.toFormatArgs())

/**
 * Args are stored as strings (the model is serializable), but several translations use `%d`
 * for counts/percentages. Passing a String to `%d` throws IllegalFormatConversionException,
 * so whole-number args are handed to the formatter as Long; `%s` still formats them unchanged.
 */
private fun List<String>.toFormatArgs(): Array<Any> =
    map { arg -> arg.toLongOrNull() ?: arg }.toTypedArray()
