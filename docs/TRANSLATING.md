# Contributing translations

Bluke uses Android string resources. English lives in `app/src/main/res/values/strings.xml`. Russian uses `values-ru/strings.xml`. Spanish uses `values-es/strings.xml` and Portuguese uses `values-pt/strings.xml`. Simplified Chinese uses `values-b+zh+Hans/strings.xml` and Traditional Chinese uses `values-b+zh+Hant/strings.xml`. The Chinese translations were adapted from shui-tiao’s PR #56.

French, German, Hindi, Italian and Japanese have initial machine-assisted translations with manual revisions. Native-speaker review is welcome, especially for Bluetooth diagnostics and keyboard terminology. Resource tests check regional selection and formatting, and the screenshot suite covers the landscape gamepad guide.

## Improve an existing language

Edit its XML file and keep each string name identical to the English name. Translate the text between the tags. Preserve format placeholders such as `%1$s` and `%2$d`, including their numbers and types. Their positions in the sentence can change. Android XML requires escaped apostrophes and quotes, XML entities for ampersands, and backslash n for line breaks.

Use the same terminology throughout the app. Preserve product names and keyboard legends where users need to recognize a physical key. Device names, custom theme names, host input, saved preference values and diagnostic data remain user or protocol data.

English is the fallback for a missing translation. A partial contribution can omit untranslated entries. Test the screens it changes and describe the coverage in the pull request.

## Add a language

1. Create the appropriate resource directory under `app/src/main/res`. For Spanish, use `values-es/strings.xml`. For script variants, use a BCP 47 directory such as `values-b+zh+Hant`.
2. Copy the string names you can translate from the English file. Preserve placeholders. Keep resources marked `translatable="false"` in the default file.
3. Add a language tag and its native name to the `AppLanguage` enum in `app/src/main/java/dev/arnv/bluke/i18n/AppLanguage.kt`. For Spanish, the entry is `SPANISH("es", "Español")`. Both settings screens use this registry.
4. Android generates the system app-language list from the resource folders. The existing `generateLocaleConfig` and `unqualifiedResLocale=en` configuration supports this automatically.
5. For region or script variants, add a locale resolution test. Verify that selecting the language through Android Settings selects the same entry inside Bluke.

Application language controls interface text. Host keyboard layout remains a separate user setting.

## Add or change interface text

Create a stable, descriptive resource name and load it with `stringResource` in Compose or `context.getString` elsewhere. Translate before inserting variable arguments. Use plural resources for new quantity-dependent sentences. Keep the normal Material Text composable and pass user-owned strings directly.

When changing the meaning of a message, review all translations. A new message can initially rely on the English fallback. For accessibility labels and errors shown in the interface, use resources at their point of presentation. Raw diagnostic logs retain their source wording.

## Verify a contribution

Run `./gradlew :app:assembleDebug :app:testDebugUnitTest :app:lintDebug`. On Windows, use `gradlew.bat`. If lint hits the Kotlin UAST internal service error, rerun lint separately with `--max-workers=1 -Dlint.use.fir.uast=false`.

Test Follow system, explicit language selection, returning through the settings back stack, and restarting the app. On Android 13 or later, also change the app language through system Settings. Check Android 9 to 12 compatibility when changing locale handling. Check long labels at narrow widths and larger font sizes.

For right-to-left languages, check the settings layout and preserve the keyboard’s physical key positions and output. Verify toolbar cycling and its hold-to-configure gestures.

A translation pull request should state the language and script or region, list the screens checked, and include screenshots when the text affects layout. Mention whether a fluent speaker reviewed the wording.
