package md.alexlab.finpulse.presentation.more

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.AccountBalance
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Category
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Savings
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subscriptions
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TrendingUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import md.alexlab.finpulse.R
import md.alexlab.finpulse.core.designsystem.AmberWarning
import md.alexlab.finpulse.core.designsystem.DebtOrange
import md.alexlab.finpulse.core.designsystem.EmeraldPrimary
import md.alexlab.finpulse.core.designsystem.FinPulseRadius
import md.alexlab.finpulse.core.designsystem.InvestmentPurple
import md.alexlab.finpulse.core.designsystem.PurpleAccent
import md.alexlab.finpulse.core.designsystem.SapphireAccent
import md.alexlab.finpulse.core.designsystem.TealSavings
import md.alexlab.finpulse.core.designsystem.bounceClick
import md.alexlab.finpulse.core.designsystem.AnimationPreference
import md.alexlab.finpulse.core.locale.AppLanguage
import md.alexlab.finpulse.core.locale.AppLocaleManager
import md.alexlab.finpulse.presentation.navigation.Screen

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoreHubScreen(
    baseCurrency: String,
    selectedLanguageCode: String,
    animationPreference: String = "SYSTEM",
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    useDynamicColor: Boolean = false,
    onLanguageSelected: (AppLanguage) -> Unit,
    onAnimationPreferenceSelected: (String) -> Unit = {},
    onThemeModeSelected: (ThemeMode) -> Unit = {},
    onDynamicColorChanged: (Boolean) -> Unit = {},
    onNavigate: (Screen) -> Unit,
    errorReporter: md.alexlab.finpulse.core.reporting.ErrorReporter = md.alexlab.finpulse.core.reporting.NoOpErrorReporter(),
    syncAction: @Composable () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showAnimationDialog by remember { mutableStateOf(false) }
    var showAppearanceDialog by remember { mutableStateOf(false) }
    val currentAppLanguage = remember(selectedLanguageCode) {
        AppLanguage.fromCode(selectedLanguageCode)
    }

    if (showLanguageDialog) {
        LanguageSelectionDialog(
            currentLanguage = currentAppLanguage,
            onLanguageSelected = { lang ->
                onLanguageSelected(lang)
                showLanguageDialog = false
            },
            onDismiss = { showLanguageDialog = false }
        )
    }

    if (showAppearanceDialog) {
        AppearanceDialog(
            themeMode = themeMode,
            useDynamicColor = useDynamicColor,
            onThemeModeSelected = onThemeModeSelected,
            onDynamicColorChanged = onDynamicColorChanged,
            onDismiss = { showAppearanceDialog = false }
        )
    }

    if (showAnimationDialog) {
        AnimationPreferenceSelectionDialog(
            currentPreference = animationPreference,
            onPreferenceSelected = { pref ->
                onAnimationPreferenceSelected(pref)
                showAnimationDialog = false
            },
            onDismiss = { showAnimationDialog = false }
        )
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = stringResource(R.string.more_title),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold
                    )
                },
                actions = {
                    syncAction()
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // FinPulse Brand Header
            item {
                md.alexlab.finpulse.core.ui.FinPulseCard(
                    shape = RoundedCornerShape(md.alexlab.finpulse.core.designsystem.FinPulseRadius.xl),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Image(
                            painter = painterResource(R.drawable.ic_app_logo),
                            contentDescription = stringResource(R.string.app_name),
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )

                        Spacer(modifier = Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.app_name),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = stringResource(R.string.more_hub_tagline),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Profile & Currency Banner
            item {
                md.alexlab.finpulse.core.ui.FinPulseCard(
                    shape = RoundedCornerShape(md.alexlab.finpulse.core.designsystem.FinPulseRadius.lg),
                    onClick = { onNavigate(Screen.Currencies) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = EmeraldPrimary.copy(alpha = 0.15f),
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = baseCurrency,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = EmeraldPrimary
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.more_currency_title),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = baseCurrency,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            // Preferences Group (Language, etc.)
            item {
                Text(
                    text = stringResource(R.string.more_section_preferences).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HubItem(
                        title = stringResource(R.string.currencies_screen_title),
                        subtitle = stringResource(R.string.currencies_more_desc, baseCurrency),
                        icon = Icons.Default.SwapHoriz,
                        tint = EmeraldPrimary,
                        onClick = { onNavigate(Screen.Currencies) }
                    )
                    HubItem(
                        title = stringResource(R.string.more_account_sync_title),
                        subtitle = stringResource(R.string.more_account_sync_desc),
                        icon = Icons.Default.CloudSync,
                        tint = EmeraldPrimary,
                        onClick = { onNavigate(Screen.Account) }
                    )
                    HubItem(
                        title = stringResource(R.string.more_language_title),
                        subtitle = currentAppLanguage.title().let { title ->
                            val localized = currentAppLanguage.nameInUiLanguage()
                            if (localized == null || localized.equals(title, ignoreCase = true)) title else "$title ($localized)"
                        },
                        icon = Icons.Default.Language,
                        tint = EmeraldPrimary,
                        onClick = { showLanguageDialog = true }
                    )
                    HubItem(
                        title = stringResource(R.string.appearance_title),
                        subtitle = buildString {
                            append(themeModeLabel(themeMode))
                            if (useDynamicColor && md.alexlab.finpulse.core.designsystem.isDynamicColorSupported) {
                                append(" · ")
                                append(stringResource(R.string.appearance_dynamic_color_title))
                            }
                        },
                        icon = Icons.Default.Palette,
                        tint = EmeraldPrimary,
                        onClick = { showAppearanceDialog = true }
                    )
                    HubItem(
                        title = stringResource(R.string.animation_preference_title),
                        subtitle = when (AnimationPreference.fromKey(animationPreference)) {
                            AnimationPreference.FULL -> stringResource(R.string.animation_pref_full)
                            AnimationPreference.BALANCED -> stringResource(R.string.animation_pref_balanced)
                            AnimationPreference.MINIMAL -> stringResource(R.string.animation_pref_minimal)
                            AnimationPreference.SYSTEM_DEFAULT -> stringResource(R.string.animation_pref_system)
                        },
                        icon = Icons.Default.AutoAwesome,
                        tint = PurpleAccent,
                        onClick = { showAnimationDialog = true }
                    )
                }
            }

            // Portfolio & Tools Group
            item {
                Text(
                    text = stringResource(R.string.more_section_financial_tools).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HubItem(
                        title = stringResource(R.string.digest_screen_title),
                        subtitle = stringResource(R.string.digest_more_desc),
                        icon = Icons.Default.AutoAwesome,
                        tint = SapphireAccent,
                        onClick = { onNavigate(Screen.Digest) }
                    )
                    HubItem(
                        title = stringResource(R.string.more_calendar_title),
                        subtitle = stringResource(R.string.more_calendar_desc),
                        icon = Icons.Default.CalendarMonth,
                        tint = EmeraldPrimary,
                        onClick = { onNavigate(Screen.Calendar) }
                    )
                    HubItem(
                        title = stringResource(R.string.accounts_title),
                        subtitle = stringResource(R.string.account_empty_desc),
                        icon = Icons.Default.AccountBalance,
                        tint = SapphireAccent,
                        onClick = { onNavigate(Screen.Accounts) }
                    )
                    HubItem(
                        title = stringResource(R.string.recurring_title),
                        subtitle = stringResource(R.string.recurring_empty_desc),
                        icon = Icons.Default.Subscriptions,
                        tint = PurpleAccent,
                        onClick = { onNavigate(Screen.Recurring) }
                    )
                    HubItem(
                        title = stringResource(R.string.goals_title),
                        subtitle = stringResource(R.string.goal_empty_desc),
                        icon = Icons.Default.Savings,
                        tint = TealSavings,
                        onClick = { onNavigate(Screen.Goals) }
                    )
                    HubItem(
                        title = stringResource(R.string.investments_title),
                        subtitle = stringResource(R.string.asset_empty_desc),
                        icon = Icons.AutoMirrored.Filled.TrendingUp,
                        tint = InvestmentPurple,
                        onClick = { onNavigate(Screen.Investments) }
                    )
                    HubItem(
                        title = stringResource(R.string.debt_title),
                        subtitle = stringResource(R.string.debt_empty_desc),
                        icon = Icons.Default.CreditCard,
                        tint = DebtOrange,
                        onClick = { onNavigate(Screen.Debt) }
                    )
                }
            }

            // Insights & System Group
            item {
                Text(
                    text = stringResource(R.string.more_section_data_security).uppercase(),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HubItem(
                        title = stringResource(R.string.insights_title),
                        subtitle = stringResource(R.string.more_insights_desc),
                        icon = Icons.Default.Lightbulb,
                        tint = AmberWarning,
                        onClick = { onNavigate(Screen.Insights) }
                    )
                    HubItem(
                        title = stringResource(R.string.more_review_inbox_title),
                        subtitle = stringResource(R.string.more_review_inbox_desc),
                        icon = Icons.Default.AutoAwesome,
                        tint = AmberWarning,
                        onClick = { onNavigate(Screen.ReviewInbox) }
                    )
                    HubItem(
                        title = stringResource(R.string.categories_title),
                        subtitle = stringResource(R.string.more_categories_desc),
                        icon = Icons.Default.Category,
                        tint = EmeraldPrimary,
                        onClick = { onNavigate(Screen.Categories) }
                    )
                    HubItem(
                        title = stringResource(R.string.more_rules_title),
                        subtitle = stringResource(R.string.more_rules_desc),
                        icon = Icons.Default.Settings,
                        tint = PurpleAccent,
                        onClick = { onNavigate(Screen.CategorizationRules) }
                    )
                    HubItem(
                        title = stringResource(R.string.more_csv_title),
                        subtitle = stringResource(R.string.more_csv_desc),
                        icon = Icons.Default.CloudUpload,
                        tint = EmeraldPrimary,
                        onClick = { onNavigate(Screen.CsvImport) }
                    )
                    HubItem(
                        title = stringResource(R.string.capture_title),
                        subtitle = stringResource(R.string.capture_more_desc),
                        icon = Icons.Default.NotificationsActive,
                        tint = SapphireAccent,
                        onClick = { onNavigate(Screen.BankNotifications) }
                    )
                    HubItem(
                        title = stringResource(R.string.more_export_title),
                        subtitle = stringResource(R.string.export_format_csv),
                        icon = Icons.Default.Download,
                        tint = SapphireAccent,
                        onClick = { onNavigate(Screen.Export) }
                    )
                    HubItem(
                        title = stringResource(R.string.more_security_title),
                        subtitle = stringResource(R.string.more_security_desc),
                        icon = Icons.Default.Lock,
                        tint = EmeraldPrimary,
                        onClick = { onNavigate(Screen.Security) }
                    )
                }
            }

            item {
                Spacer(modifier = Modifier.height(80.dp))
            }
        }
    }
}

@Composable
fun LanguageSelectionDialog(
    currentLanguage: AppLanguage,
    onLanguageSelected: (AppLanguage) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.select_language),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                AppLanguage.entries.forEach { lang ->
                    val isSelected = lang == currentLanguage
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) EmeraldPrimary.copy(alpha = 0.12f) else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.5.dp, EmeraldPrimary) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onLanguageSelected(lang) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                val title = lang.title()
                                val subtitle = lang.nameInUiLanguage()
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) EmeraldPrimary else MaterialTheme.colorScheme.onSurface
                                )
                                if (subtitle != null && !subtitle.equals(title, ignoreCase = true)) {
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = EmeraldPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_done), color = EmeraldPrimary)
            }
        }
    )
}

@Composable
fun AnimationPreferenceSelectionDialog(
    currentPreference: String,
    onPreferenceSelected: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val options = listOf(
        Triple(AnimationPreference.SYSTEM_DEFAULT, R.string.animation_pref_system, R.string.animation_pref_system_desc),
        Triple(AnimationPreference.FULL, R.string.animation_pref_full, R.string.animation_pref_full_desc),
        Triple(AnimationPreference.BALANCED, R.string.animation_pref_balanced, R.string.animation_pref_balanced_desc),
        Triple(AnimationPreference.MINIMAL, R.string.animation_pref_minimal, R.string.animation_pref_minimal_desc)
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = stringResource(R.string.animation_preference_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                options.forEach { (pref, titleRes, descRes) ->
                    val isSelected = pref.key.equals(currentPreference, ignoreCase = true)
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (isSelected) PurpleAccent.copy(alpha = 0.12f) else Color.Transparent,
                        border = if (isSelected) BorderStroke(1.5.dp, PurpleAccent) else null,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onPreferenceSelected(pref.key) }
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(titleRes),
                                    style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) PurpleAccent else MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = stringResource(descRes),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = null,
                                    tint = PurpleAccent,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.action_done), color = EmeraldPrimary)
            }
        }
    )
}

@Composable
fun HubItem(
    title: String,
    subtitle: String,
    icon: ImageVector,
    tint: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val itemShape = RoundedCornerShape(FinPulseRadius.lg)
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .border(
                0.75.dp,
                MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f),
                itemShape
            )
            .bounceClick(scaleDown = 0.98f, onClick = onClick),
        shape = itemShape,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        tonalElevation = 2.dp
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(tint.copy(alpha = 0.16f))
                    .border(0.75.dp, tint.copy(alpha = 0.30f), RoundedCornerShape(13.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp)
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

/** Native name of the language, or "System default" in the UI language. */
@Composable
private fun AppLanguage.title(): String =
    if (this == AppLanguage.SYSTEM) stringResource(R.string.lang_system) else displayName

/**
 * The language's name in the current UI language (e.g. "английский" in a Russian UI);
 * for [AppLanguage.SYSTEM], the name of the device language it resolves to.
 */
@Composable
private fun AppLanguage.nameInUiLanguage(): String? {
    val uiLocale = LocalConfiguration.current.locales[0] ?: java.util.Locale.getDefault()
    val target = when (this) {
        AppLanguage.SYSTEM -> AppLocaleManager.getTargetLocale(this)
        AppLanguage.SIMPLIFIED_CHINESE -> java.util.Locale.forLanguageTag("zh-Hans")
        else -> java.util.Locale.forLanguageTag(code)
    }
    return target.getDisplayName(uiLocale)
        .takeIf { it.isNotBlank() }
        ?.replaceFirstChar { it.titlecase(uiLocale) }
}
