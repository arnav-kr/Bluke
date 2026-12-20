@file:OptIn(androidx.compose.material3.ExperimentalMaterial3ExpressiveApi::class)

package dev.arnv.bluke

import androidx.core.content.edit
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
import androidx.compose.ui.input.nestedscroll.nestedScroll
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
private fun languageTitle(language: AppLanguage): String =
    language.nativeName ?: stringResource(R.string.ui_follow_system)


@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun LanguageSettingsScreen(onBack: () -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val selection = androidx.compose.runtime.remember(androidx.compose.ui.platform.LocalConfiguration.current) { androidx.compose.runtime.mutableStateOf(LanguagePreferences.get()) }
    fun choose(language: AppLanguage) {
        if (selection.value == language) return
        selection.value = language
        context.getSharedPreferences("app_prefs", android.content.Context.MODE_PRIVATE)
            .edit { remove("app_language") }
        LanguagePreferences.set(language)
    }
    val behavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    Scaffold(
        modifier = Modifier.nestedScroll(behavior.nestedScrollConnection),
        topBar = {
            androidx.compose.material3.LargeFlexibleTopAppBar(
                scrollBehavior = behavior,
                title = {
                    androidx.compose.animation.AnimatedContent(stringResource(R.string.ui_language),
                        label = "Language title") { Text(it) }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.ui_back))
                    }
                }
            )
        }
    ) { padding ->
        Column(Modifier.padding(padding).verticalScroll(rememberScrollState()).padding(vertical = 16.dp)) {
            SettingsCardGroup(items = AppLanguage.entries.map { language ->
                SettingsItemData(
                    title = languageTitle(language),
                    selected = selection.value == language,
                    action = {
                        RadioButton(
                            selected = selection.value == language,
                            onClick = null
                        )
                    },
                    onClick = { choose(language) }
                )
            })
        }
    }
}
