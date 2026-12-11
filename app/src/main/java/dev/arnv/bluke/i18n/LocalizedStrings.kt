package dev.arnv.bluke.i18n

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * Simple in-app string catalog. English source text doubles as the lookup key,
 * so any string that has no translation yet falls back to its English form.
 */
object LocalizedStrings {

    private data class PatternTranslation(
        val regex: Regex,
        val simplified: String,
        val traditional: String,
    )

    private val messagePatterns = listOf(
        PatternTranslation(
            Regex("""Pairing with '(.+)'\.\.\. Please accept the pairing prompt\."""),
            "正在与“%s”配对…请在设备上确认配对请求。",
            "正在與「%s」配對…請在裝置上確認配對請求。",
        ),
        PatternTranslation(
            Regex("""Pairing with '(.+)' refused or failed\."""),
            "与“%s”配对被拒绝或失败。",
            "與「%s」配對被拒絕或失敗。",
        ),
        PatternTranslation(
            Regex("""Unpaired from '(.+)'\."""),
            "已与“%s”取消配对。",
            "已與「%s」取消配對。",
        ),
        PatternTranslation(
            Regex("""Requesting Bluetooth Pairing with '(.+)'\.\.\."""),
            "正在请求与“%s”进行蓝牙配对…",
            "正在請求與「%s」進行藍牙配對…",
        ),
        PatternTranslation(
            Regex("""Pairing requested\. Approve prompt on '(.+)'\."""),
            "已发起配对请求，请在“%s”上确认。",
            "已發起配對請求，請在「%s」上確認。",
        ),
        PatternTranslation(
            Regex("""Failed to start pairing request for '(.+)'\."""),
            "无法向“%s”发起配对请求。",
            "無法向「%s」發起配對請求。",
        ),
        PatternTranslation(
            Regex("""Pairing failed: (.+)"""),
            "配对失败：%s",
            "配對失敗：%s",
        ),
        PatternTranslation(
            Regex("""Credentials required\. Swapping to pairing mode with '(.+)'\.\.\."""),
            "需要凭据，正在与“%s”切换到配对模式…",
            "需要憑證，正在與「%s」切換到配對模式…",
        ),
        PatternTranslation(
            Regex("""Connecting to '(.+)'\.\.\."""),
            "正在连接“%s”…",
            "正在連線「%s」…",
        ),
        PatternTranslation(
            Regex("""Connecting to '(.+)' \(attempt (\d+)\)\.\.\."""),
            "正在连接“%s”（第 %s 次尝试）…",
            "正在連線「%s」（第 %s 次嘗試）…",
        ),
        PatternTranslation(
            Regex("""Failed to register scanner: (.+)"""),
            "无法注册扫描器：%s",
            "無法註冊掃描器：%s",
        ),
        PatternTranslation(
            Regex("""Scanning error: (.+)"""),
            "扫描出错：%s",
            "掃描出錯：%s",
        ),
        PatternTranslation(
            Regex("""Failed to initiate link: (.+)"""),
            "无法发起连接：%s",
            "無法發起連線：%s",
        ),
    )

    fun translate(context: Context, text: String): String {
        if (text.isBlank()) return text
        val language = LanguagePreferences.translationLanguage(context)
        val exact = when (language) {
            AppLanguage.SIMPLIFIED_CHINESE -> zhCnTranslations
            AppLanguage.TRADITIONAL_CHINESE -> zhTwTranslations
            else -> return text
        }
        exact[text]?.let { return it }
        for (pattern in messagePatterns) {
            val match = pattern.regex.matchEntire(text) ?: continue
            val template = when (language) {
                AppLanguage.TRADITIONAL_CHINESE -> pattern.traditional
                else -> pattern.simplified
            }
            return try {
                String.format(Locale.getDefault(), template, *match.groupValues.drop(1).toTypedArray())
            } catch (_: Exception) {
                text
            }
        }
        return text
    }

    fun format(context: Context, template: String, vararg args: Any?): String =
        try {
            String.format(Locale.getDefault(), translate(context, template), *args)
        } catch (_: Exception) {
            translate(context, template)
        }
}

/** Translates [text] for the current language. Falls back to English. */
@Composable
fun tr(text: String): String = LocalizedStrings.translate(LocalContext.current, text)

/** Translates a template that contains [String.format] placeholders. */
@Composable
fun trf(template: String, vararg args: Any?): String =
    LocalizedStrings.format(LocalContext.current, template, *args)
