# Bluke release tracker

**1.2.0 (11) · Hold production.** Working branch `bluke-customization-lab` as of 2026-12-26. Last public baseline under review is 1.1.0 (10). Lab uses a separate package and cannot demonstrate an in-place upgrade. Record the candidate commit and artifact digest before sign-off.

## Standard passthrough scope

The default Home action opens standard passthrough. It sends no input until the user checks the sources and starts forwarding. USB and receiver dongles use the existing Bluetooth connection to the host. Wireless relay, automatic transport changes and controller canvas stay behind Experimental controls. Android can still expose a Bluetooth input on its own. That does not mean Bluke changed transports. Confirm capture, release and unplug on real accessories before public rollout. Prior artifact hashes and upgrade captures below predate this change.

## 1.2.0 decision record

**Aim for internal testing after release-owner approval. Public rollout remains on hold.** See the [20-minute test and reviewer instructions](Release-acceptance.md). Use a Lab build with the standard passthrough entry visible while experiments are off for hands-on control checks. A separate Play install is needed to test the actual store upgrade.

- **Scope** · 50 issues, 14 PRs and 78 Play rows reviewed. No unassigned items in the [inbox](Release-inbox.md). Included means the associated gate still needs proof. The [earlier findings](Finding-review.md) on stale sessions, lost releases and idle recovery remain covered by the BT and input gates. Count duplicate reports once per flow.
- **Candidate** · [6303abd](https://github.com/arnav-kr/Bluke/actions/runs/51933974200) passed unit, lint, screenshot and Android 9, 17 and 18 preview journeys. The Lab package installed with SHA-256 `8F23C9B866774329B8A754C121F66481A69CE9E42ADC0BA90BE6232133FAE541`. Follow-up [upgrade workflow](https://github.com/arnav-kr/Bluke/actions/runs/51936603637) changes QA only.
- **Build** · In a disposable checkout with signing disabled, both R8 builds passed. Unsigned default APK SHA-256 `EAD83DE4D2B5F4DFB5B27873AD04941324BEFD0E55EDCFD44579F7922636E7AF`, bundle `48FFBC59999FFCC6206D839DE0842E111A200F97B57FC7FC9A5E01DA56054018`. Verified package dev.arnv.bluke, code 11, min 28, target 37. The optional support URL is absent from the compiled default release resources and dex. These files cannot serve as signed distribution artifacts.
- **Package review** · The default optimized manifest has no INTERNET permission. Nearby scanning declares neverForLocation. Fine and coarse location are capped at API 30. Review the connected-device foreground service use in Play Console. Archive the mapping from the final signed build with that build, not the local QA mapping.
- **Main blocker** · Earlier raw Bluetooth mouse traces include stalls even with the receiver disconnected. Do not infer a fix, or a regression in the built-in pad, from those samples. Check direct touchpad and wired accessory timing independently before widening availability. Keep experimental controls off by default.
- **Owner actions** · Confirm console version availability and signing, run internal upgrade and hardware checks, review store previews and approve the rollout. No automated publication or issue closures.

Run `node tools/release-check.mjs` locally. Add `--github` for read-only state reconciliation and `--strict` to fail on pending gates and decisions. Run both before tagging. A green script cannot approve a release. No command here publishes.

Use **Blocked** for a known failure, **Partial** for some evidence, **Pending** for no current proof and **Verified** only with a linked passing record. Maintainer owns scope and publishing. Engineering owns fixes and tests. Design and QA sign off on the rendered experience and device runs. Record who reviewed each pass.

| Gate | State | Required evidence before marking Verified |
|---|---|---|
| BT | Partial | Fresh bond, pre-paired without HID, stale descriptor, Classic and LE, accessory arrival and return. Prove delivery, neutral release and destination isolation on the receiver. Test timeout, cancel, late callbacks, app switch, sleep, radio loss, competing apps and multiple receivers. |
| PERF | Blocked | Reproduce pointer gaps. Run three matched 30 s traces per input path and a 60 min soak. Compare p50/95/99, gaps >30 ms, dropped releases, queue peak, idle wake, battery and frame times with 1.1.0 or a known good Lab build. Investigate regressions before acceptance. |
| RELAY | Partial | USB and Bluetooth mouse, keyboard, controller and simultaneous sources. Test composite endpoints, check inputs, unplug mid-drag, capture loss, rotation, screenshot, dim, background, kill and Stop. Verify no hidden capture or stuck inputs. |
| KEY | Partial | Check ISO Enter hit regions, ANSI and international legends against actual host output. Test RTL, split, zoom, sticky modifiers, repeat, IME live/draft, voice, autocorrect, clipboard, unsupported characters and cancellation. Check tile and temporary touchpad entry without losing keys. |
| PAD | Partial | Verify real keypad usages on AZERTY, pointer while keypad visible, pinch, scroll edges, shortcuts, disabled icons, drag, cancel and two-finger transitions across embedded and full layouts. Require host proof before claiming native precision gestures. |
| GAME | Partial | Compare HID bytes and receiver behavior in Native, Android and Web. Test all layouts, hats, diagonals, triggers, stick center, L3/R3, combos, held remaps, game detection and controller editor recovery. Keep experimental canvas out of stable defaults until reviewed. |
| MEDIA | Partial | Both landscape directions and portrait, auto/manual rotation, slide navigation, volume routing, haptics, pointer axes, button spacing and compact labels. |
| UX | Partial | Complete the design review below. Check localized resource fallback, TalkBack, large type, switch access, reduced motion, contrast and touch targets. Include first use, troubleshoot, settings search, theme preview, sound import and reset. |
| BUILD | Partial | Clean checkout, verify JDK and SDK, dependency pins, wrapper, licenses, CI, lint, [replay and screenshot commands](Verification.md), emulator journeys on 28, 37 and 38 preview. Confirm exact production ID, signing, version bump above 10, mapping files, APK and Play bundle. |
| UPGRADE | Partial | [Test-signed migration passed](#optimized-upgrade). On disposable devices update the signed 1.1.0 installation in place. Retain preferences, layouts, themes, sound packs and bonds. Test denied permissions, older host cache, fresh install and data restore. Exclude Lab-only migrations unless needed. |
| SCOPE | Verified | [Decisions](Release-inbox.md) and [review evidence](#play-feedback-review). Reconcile all [issues and PRs](Release-inbox.md), review 2026 Jul–Dec Play feedback by version, deduplicate against [prior review](Finding-review.md), decide what ships, and give deferred work a reason and owner. |
| STORE | Partial | Complete metadata, screenshots, help, disclosures, artifacts and reviewer instructions below. |
| ROLLOUT | Pending | Internal test, limited external beta, staged release, monitoring and recovery plan. No publication until explicit sign-off. |

## Cross-checks by issue

- #57, #55, #52 and #62 · reproduce a link without input reports, TV reconnect loops, tablet disconnects and Apple setup. Use [session tests](../app/src/test/java/dev/arnv/bluke/bluetooth/BluetoothManagerSessionTest.kt) for app behavior. Keep host compatibility unverified until hardware evidence exists.
- #59 bundles #40, #44 and #38. Review actual keypad usages, tile unlock and routing, and Nintendo labeling independently. Run NumpadInputTest, KeyboardTileIntentTest and GamepadBindingsTest before physical checks. Avoid wholesale merging duplicate work.
- #63, #43 and #14 · compare the temporary touchpad with the requested overlay. Verify accidental activation and release during typing. A gesture shortcut cannot establish Windows Precision support.
- #64, #65 and #66 · distinguish the published build from Lab. Check install channel, language picker, missing translations and visibility of Phone keyboard. The presence of Chinese resources in this branch does not prove availability on Play.
- #42, #46 and #24 · compare native controller reports with the Android and browser mappings. Separate app detection from button numbering and user remapping.
- #6, #8, #12 and #48 · proposed deferral of network, USB networking and motion-pointer features unless explicitly selected for this candidate. Preserve Bluetooth reliability as the immediate goal.

## Device and design sign-off

Record each combination tested. An emulator pass covers UI only. Keep unsupported or unavailable hosts visible in the compatibility notes.

- **Sender screens** · small 320 dp phone, modern 400–430 dp phone, tall landscape with cutout, 600 and 840 dp windows, tablet, foldable closed/open/tabletop, split screen and live resize. Test both navigation styles, keyboard shown/hidden and rotation during input.
- **Receiver matrix** · Windows, macOS including keyboard identification, iPhone, iPad, Android, Google TV, Linux, Steam Deck and ChromeOS. Record pairing, reconnect, keyboard, pointer, media and controller separately. Test at least two Android vendors as senders and a phone without usable HID.
- **Visual review** · inspect onboarding, Home cards, permission/offline/visibility timers, scanning, pending, cancellation, reconnection, empty device lists, Help and Passthrough. Then all control surfaces and editors. Compare spacing, selected pills, icon state, label fit, active feedback, motion and back behavior. Verify light, dark, black, dynamic colors and palette variants with long translations, RTL and 160–200% text. Review diffs before replacing goldens.
- **Usability** · observe a first-time user pairing from either end and recovering from an already paired PC. Have a returning user switch controls and forward a mouse. Record dead ends, unnecessary prompts and whether setup needs Bluetooth jargon.
- **Performance** · compare cold launch, first input after 60 s idle, sustained typing, audio press/release, pointer direction changes, simultaneous inputs and controller sweeps. Distinguish Android arrival, GATT completion, receiver movement and click-to-pixel measurements. Never infer one from another.

## Write release notes once

1. Collect user-visible fixes, behavior changes, removals, migration steps, additions and limitations in `CHANGELOG.md` under `## [Unreleased]`. Leave commit messages and internal cleanup out of the summary.
2. At release time move that section to `## [versionName] - date` above older releases. Begin with `### Highlights` and short bullet points totaling at most 500 characters with bullets and line breaks. Follow with one or more `###` sections using one Markdown bullet per line. Include upgrade instructions and known issues when applicable. Avoid complex Markdown.
3. Run `node tools/release-notes.mjs`. Commit the Android resources and English fastlane changelog with the source. Optional trailing HTML comments such as `<!-- sound -->` give highlights stable translation keys. Translate the generated resource names in locale-specific strings files. Full details use the repository language.
4. Review `node tools/release-notes.mjs --check --github-body` and verify the offline sheet, localized highlights and store preview. CI checks for drift. The release job uses the same version section for the GitHub body. Future and unreleased notes stay out of installed builds.

## Store preparation

Eight [phone](../fastlane/metadata/android/en-US/images/phoneScreenshots), four [tablet](../fastlane/metadata/android/en-US/images/tenInchScreenshots) and four [foldable](foldableScreenshots) captures use the candidate Compose controls rendered with Roborazzi, fictional input and no real receiver. The keyboard shows a simulated connection. The foldable images cover square, 4:3 inner and 10:16 cover configurations. Upload these separately if accepted in Console. These are listing drafts, not physical-device checks. Confirm artwork and preview crops against the [store guidelines](https://support.google.com/googleplay/android-developer/answer/9866151) before publishing.

To regenerate, use a disposable checkout. Copy [StoreCaptureTest.kt](../tools/StoreCaptureTest.kt) into `app/src/test/java/dev/arnv/bluke/ui/` and run `./gradlew :app:recordRoborazziDebug --tests '*StoreCaptureTest'`. Inspect the original RGB files in `app/build/store/` before copying. Use this order for the 1.2.0 draft:

- Phone · phone-0, ime-live, phone-1, phone-4, phone-2, shortcuts, ime-draft, alternate-0
- Tablet · tablet-0, tablet-2, tablet-1, tablet-4
- Foldable · square-0, inner-0, cover-live, inner-1

After editing translated highlights run `python tools/store-notes.py`, then `python tools/store-notes.py --check`. The English source remains CHANGELOG.md. The translated files are drafts and need native review. Check [F-Droid](https://f-droid.org/packages/dev.arnv.bluke/) for build availability after tagging. Do not transfer the 1.1.0 re-pairing message to every 1.2.0 upgrade.

## Release operations

- [ ] Revise README, website, usage guide, troubleshooting, privacy, changelog and translated Play and fastlane descriptions. Match tested claims. Explain host limitations, BLE setup, permissions, background operation, input handling and how to stop forwarding.
- [ ] Capture clean production screenshots on phone and tablets in supported orientations with fictional device names. Update icon, feature graphic, localized assets and versioned changelog under `fastlane/metadata/android`. Check store previews, links and accessibility.
- [ ] Check Play policy forms, Data safety, app access, content rating, supported devices and pre-launch results. Provide two-device testing instructions. Verify F-Droid metadata, reproducible source tag and signatures for each distribution channel. Test real store upgrades.
- [ ] Build signed APK and AAB from the approved commit. Verify certificates and checksums. Archive symbols, test reports and store listing copy. Review the workflow before tagging. A v tag currently creates a public GitHub release.
- [ ] Proposed rollout after approval: internal → closed test → 5% → 25% → 100%. At each step compare crashes, ANRs, connection failures, input loss and recent support reports with baseline. Pause for stuck input, unintended forwarding, data loss or severe regression. Prepare a higher-code corrective build and keep the previous source and artifacts.

## Distribution checklist for 1.2.0

- Keep Experimental controls off on fresh installs and public upgrades. Confirm that toggling off hides custom layouts without deleting them. Standard passthrough is visible on Home and requires an input check and Start. Wireless relay, automatic handoff and controller canvas require opt-in. Include timing caveats in beta notes.
- Google Play builds use the default configuration. Run `:app:bundleRelease` with the upload key and no Lab or direct properties. Inspect the bundle manifest and certificate, and confirm About and release notes omit external tipping. Verify code 11 is unused across all Play tracks.
- GitHub direct APK builds set `-PblukeDirect=true`. Lab debug builds use `-PblukeLab=true`. These show the optional support link. Re-evaluate the [Play tipping exception](https://support.google.com/googleplay/android-developer/answer/10281818) and [platform fees](https://help.buymeacoffee.com/en/articles/8105744-how-to-calculate-charges-on-your-payment) before enabling it elsewhere. No feature is unlocked by payment.
- Verify that the approved tag and Gradle version match. Check CI on the candidate SHA before tagging. The tag workflow now waits for emulator tests too. A release tag publishes publicly. Do not use a tag to test the workflow.

## Play feedback review

The six July–December 2026 exports contained 78 rows. 23 reported code 8, 28 reported code 10 and 27 had no version code. Do not treat an unknown version as the current release or include private review links in the repo.

- Code 8 reports included stick and trigger mappings, pairing, drag, RTL keyboard order, local layouts and simultaneous pad access. Re-test via GAME, BT, KEY and PAD.
- Code 10 reports included discovery and pairing failures, unsupported-device guidance and switching keyboard languages. Keep connection and typing recovery in the default experience.
- Unknown-version reports included TV and tablet compatibility, portrait multimedia, volume routing and customization. Verify on the relevant hardware before closing. Separate support chat raised ringer-dependent typing sounds. See audio evidence below.

## Optimized upgrade

[Run 51936603637, Android 9](https://github.com/arnav-kr/Bluke/actions/runs/51936603637/job/160577471493) passed 14 journeys and the in-place upgrade on a disposable AVD. The Android 17 and 18 preview jobs and build job also passed. The release job stayed skipped.

Engineering verified SHA-256 `8c34f683315c7ccacdc5f3cf78bf6e8d7b8546bfb83f7275d112dd8ae58b5487` for the published v1.1.0 APK. Both versions used the same temporary QA key. The optimized app retained seeded Balanced 65%, Olivia, key sound mute and onboarding completion. The changelog opened once, dismissal survived restart and experiments stayed off. The emulator had no Bluetooth adapter. Reviewed the unsupported state, Help, Settings, Themes and Sounds. The wide window appeared letterboxed on the phone AVD. Treat it as a resized window only.

Outstanding evidence includes a Play-delivered update, saved bonds, imported sound packs, custom themes, permission denial, restore and receiver input. A local debug install with the same version name is not a Play baseline. Retain user data and use a separate test device.

## Evidence log

Append date, commit or artifact digest, gate, tester, phone/OS, receiver/OS, connection, steps, expected and observed result, metrics, evidence link and next action. Redact personal data. Reopen the affected gate when code changes.

- 2026-12-26 · Lab APK SHA-256 `9D473E9A90D1F63B6FCE0F0C2F1AD615C7AED013531DCE40E310E94FAC5DF928` · 590 local tests passed, lint 0 errors, 2 dependency warnings, 1 hint. Site check and controller checker test passed locally. No production sign-off.
- 2026-12-26 · Same build · Android phone to Windows via saved LE, Bluetooth mouse. Reconnected without PC setup. User reported stutter. Passive cursor sampling over approximately 12 s returned 960 intervals, median 14.15 ms, p95 29.60 ms, p99 44.74 ms and 29 gaps over 30 ms. Sampling cannot distinguish other mice or pauses. No Classic handoff demonstrated.

### Mouse investigation · 2026-12-26

Timing build SHA-256 `91B5D7FC3A39A5453481112C8915FA20F58634AE6BA6B971FBB539AE72374EA8`. 591 tests passed, lint 0 errors, 2 warnings and 1 hint. Installed with data retained. Android phone, BLE mouse and Windows laptop. Saved LE reconnected without Windows setup. Pointer delivery worked, but visible stutter persisted. Stopping forwarding and returning Home retained the receiver. Disconnect and reconnect from Lab also worked.

Raw Android SYN_REPORT interarrival data, five consecutive 3-second windows per run. User moved the mouse in circles. No coordinates recorded. Discarded disconnected attempts with pauses. Different runs are observations, not a controlled estimate of relay overhead.

| State | Intervals | Count over 30 ms by window | p95 ms by window | Largest gap |
|---|---:|---|---|---:|
| Receiver linked, forwarding off | 1,574 | 8 / 8 / 8 / 13 / 8 | 18.59 / 18.56 / 18.53 / 18.89 / 18.71 | 206.29 ms |
| Receiver disconnected, forwarding off | 1,847 | 9 / 1 / 0 / 30 / 40 | 19.54 / 18.54 / 18.34 / 48.89 / 51.71 | 94.95 ms |

With forwarding on, some 200-event batches had 40–50 gaps over 30 ms at Android input while concurrent GATT callbacks completed in a few milliseconds. Earlier callbacks reached 112 ms. The Windows sample included a pause. Do not claim a latency improvement. Compare another Bluetooth mouse, the same mouse over USB receiver and a second phone. Repeat synchronized runs without pauses before tuning buffering. GATT completion is not receiver delivery.

### Recovery run · 2026-12-26

The explicit Classic selection failed twice and showed guidance. After restarting Lab to clear the manual override, the same receiver was selected from the phone. No Windows Bluetooth action, helper or re-pairing. Local clock below.

| Time | Observed event |
|---|---|
| 15:05:24.047 | Classic connecting |
| 15:05:40.010 | Disconnected, duplicate callback followed |
| 15:05:41.070 | Retry |
| 15:05:52.446 | Classic registration released |
| 15:05:54.127 | Saved LE reconnect queued |
| 15:05:59.721 | Receiver GATT link |
| 15:06:02.400–02.495 | Repeated advertising stop warnings during subscriptions |
| 15:06:18 | Home confirmed the intended receiver was ready |

Recovery succeeded but took roughly 38 s to reach subscriptions. Review the retry budget for known working alternate routes, repeated stopAdvertising calls and the Ready to scan interim UI. The explicit choice must remain respected. Repeat with a receiver that accepts Classic before claiming live Classic accessory handoff. The current laptop never reached Classic input.

### Candidate audio and regression run · 2026-12-26

Lab 1.2.0 (11), pre-sheet SHA-256 `127FB5CBAA1D101087833D3FF4476EF4F3216B9B36EB473AFBCBCE27C7D0B962`. 593 unit tests passed. Lint reported no errors, two update warnings and one hint. On the phone, the selected sound bank accepted five presses and rejected the muted control in both normal and vibrate modes. Android reported STREAM_MUSIC and media activity in both runs. The ringer returned to NORMAL and Zen stayed off. No acoustic measurement, full silent-mode check or external audio routing proof. Use KeyAudioRoutingTest only on Lab with explicit audition consent.
