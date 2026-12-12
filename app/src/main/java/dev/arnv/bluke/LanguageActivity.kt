package dev.arnv.bluke

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.arnv.bluke.i18n.AppLanguage
import dev.arnv.bluke.i18n.LanguagePreferences
import dev.arnv.bluke.ui.SettingsCardGroup
import dev.arnv.bluke.ui.SettingsItemData
import dev.arnv.bluke.ui.theme.MyApplicationTheme

class LanguageActivity : BlukeActivity() {
    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MyApplicationTheme {
                LanguageSettingsScreen(onBack = { finish() })
            }
        }
    }
}

@Composable
private fun languageTitle(language: AppLanguage): String = when (language) {
    AppLanguage.SYSTEM -> stringResource(R.string.ui_follow_system)
    AppLanguage.ENGLISH -> "English"
    AppLanguage.SIMPLIFIED_CHINESE -> "简体中文"
    AppLanguage.TRADITIONAL_CHINESE -> "繁體中文"
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanguageSettingsScreen(onBack: () -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.ui_language)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState())) {
            Text(
                stringResource(R.string.ui_choose_the_language_used_by_the_app),
                modifier = Modifier.padding(24.dp)
            )
            SettingsCardGroup(items = AppLanguage.entries.map { language ->
                SettingsItemData(
                    title = languageTitle(language),
                    action = {
                        RadioButton(
                            selected = LanguagePreferences.get() == language,
                            onClick = { LanguagePreferences.set(language) }
                        )
                    },
                    onClick = { LanguagePreferences.set(language) }
                )
            })
        }
    }
}
