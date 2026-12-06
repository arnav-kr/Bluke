package dev.arnv.bluke

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.i18n.AppLanguage
import dev.arnv.bluke.i18n.LanguagePreferences
import dev.arnv.bluke.i18n.LocalizedStrings
import dev.arnv.bluke.i18n.tr
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.MyApplicationTheme

class LanguageActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            MyApplicationTheme {
                val context = LocalContext.current
                var selected by remember { mutableStateOf(LanguagePreferences.get(context)) }
                val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior(rememberTopAppBarState())

                fun selectLanguage(language: AppLanguage) {
                    if (language == selected) return
                    selected = language
                    LanguagePreferences.set(context, language)
                    recreate()
                }

                Scaffold(
                    modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                    topBar = {
                        LargeTopAppBar(
                            title = { Text(tr("Language")) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = tr("Back"))
                                }
                            },
                            colors = TopAppBarDefaults.largeTopAppBarColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                titleContentColor = MaterialTheme.colorScheme.onSurface
                            ),
                            scrollBehavior = scrollBehavior
                        )
                    }
                ) { innerPadding ->
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                            .verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = tr("Choose the language used by the app."),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp)
                        )
                        SettingsCardGroup(
                            items = AppLanguage.entries.map { language ->
                                SettingsItemData(
                                    title = languageTitle(context, language),
                                    subtitle = languageSubtitle(context, language),
                                    action = {
                                        RadioButton(
                                            selected = selected == language,
                                            onClick = { selectLanguage(language) }
                                        )
                                    },
                                    onClick = { selectLanguage(language) }
                                )
                            }
                        )
                        Text(
                            text = tr("Changes apply immediately."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp)
                        )
                        Spacer(Modifier.height(32.dp))
                    }
                }
            }
        }
    }

    private fun languageTitle(context: android.content.Context, language: AppLanguage): String = when (language) {
        AppLanguage.SYSTEM -> LocalizedStrings.translate(context, "Follow system")
        AppLanguage.ENGLISH -> "English"
        AppLanguage.SIMPLIFIED_CHINESE -> "简体中文"
        AppLanguage.TRADITIONAL_CHINESE -> "繁體中文"
    }

    private fun languageSubtitle(context: android.content.Context, language: AppLanguage): String? = when (language) {
        AppLanguage.SYSTEM -> LocalizedStrings.format(
            context,
            "System language: %s",
            LanguagePreferences.systemLocale().getDisplayName(LanguagePreferences.systemLocale())
        )
        else -> null
    }
}
