# Open GitHub Issues Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Resolve Folio GitHub issues 1 through 4 with richer article rendering, complete icon-button tooltips, and an Android 12+ splash screen that follows the selected app theme while older Android versions follow the device theme until Folio starts.

**Architecture:** Keep the Compose reader and Coil image pipeline, but make the pure Jsoup parser recursively separate images from formatted HTML and let an Android `TextView` render the standard `HtmlCompat` spans without lossy conversion. Centralize icon-only actions behind a Material 3 tooltip wrapper. Apply `ThemeMode` to Android's app-local night configuration and use a dedicated day/night splash theme.

**Tech Stack:** Kotlin 2.0, Jetpack Compose Material 3, Android Views interoperability, Jsoup 1.17.2, Coil 2.7.0, AndroidX Core SplashScreen, AndroidX AppCompat, JUnit 4, Compose UI instrumentation, Gradle 8.9.

## Global Constraints

- Keep all runtime dependencies free and open source; do not add Play Services, Firebase, analytics, or tracking.
- Preserve minSdk 26, targetSdk 34, Java 17 bytecode, the existing HorizontalPager reader navigation, and unsigned from-source release builds.
- Do not execute article JavaScript or embed a WebView.
- Every behavior change begins with a focused failing test and is verified on the Wi-Fi-connected Android 16 K60 at `192.168.27.182:37713`.
- Do not expose account credentials, auth tokens, or private FreshRSS endpoints in logs, screenshots, commits, or GitHub text.

---

### Task 1: Recursive article image extraction and rich text rendering

**Files:**
- Modify: `app/src/test/java/com/folio/reader/data/repository/ArticleHtmlParserTest.kt`
- Modify: `app/src/main/java/com/folio/reader/data/repository/ArticleHtmlParser.kt`
- Modify: `app/src/main/java/com/folio/reader/ui/screens/reader/HtmlText.kt`
- Modify: `app/src/main/java/com/folio/reader/ui/screens/reader/ReaderScreen.kt`

**Interfaces:**
- Produces: `ArticleHtmlParser.parse(html: String?, baseUrl: String? = null): List<ArticleBlock>`.
- Produces: `ArticleBlock.Image(url: String, description: String?)`.
- Consumes: `Article.url` as the base URL for resolving relative media.

- [ ] **Step 1: Add parser regressions for the reported failures**

Add literal expected block sequences covering nested wrappers, mixed paragraph text and images, relative URLs, lazy-loading attributes, `picture/source` fallback, and alternative text:

```kotlin
@Test
fun `extracts nested images in document order`() {
    val blocks = ArticleHtmlParser.parse(
        "<article><p>Before</p><div><img src=\"/hero.jpg\" alt=\"Hero\"></div><p>After</p></article>",
        "https://example.com/posts/1",
    )
    assertEquals(3, blocks.size)
    assertTrue((blocks[0] as ArticleBlock.Text).html.contains("Before"))
    assertEquals("https://example.com/hero.jpg", (blocks[1] as ArticleBlock.Image).url)
    assertTrue((blocks[2] as ArticleBlock.Text).html.contains("After"))
}

@Test
fun `extracts an image embedded between paragraph text`() {
    val blocks = ArticleHtmlParser.parse("<p>Before <img src=\"image.jpg\"> after</p>", "https://example.com/a/")
    assertEquals(3, blocks.size)
    assertTrue((blocks[0] as ArticleBlock.Text).html.contains("Before"))
    assertEquals(ArticleBlock.Image("https://example.com/a/image.jpg"), blocks[1])
    assertTrue((blocks[2] as ArticleBlock.Text).html.contains("after"))
}

@Test
fun `prefers a lazy source over a placeholder`() {
    val blocks = ArticleHtmlParser.parse("<img src=\"data:image/gif;base64,placeholder\" data-src=\"https://cdn.example/real.jpg\">")
    assertEquals(ArticleBlock.Image("https://cdn.example/real.jpg"), blocks.single())
}

@Test
fun `uses picture source when img has no usable source`() {
    val blocks = ArticleHtmlParser.parse("<picture><source srcset=\"small.webp 1x, large.webp 2x\"><img alt=\"Cover\"></picture>", "https://example.com/")
    assertEquals(ArticleBlock.Image("https://example.com/large.webp"), blocks.single())
}
```

- [ ] **Step 2: Run the parser tests and verify the new cases fail for the expected reasons**

Run: `./gradlew testDebugUnitTest --tests com.folio.reader.data.repository.ArticleHtmlParserTest --no-daemon`

Expected: the nested image remains inside a `Text` block, the mixed paragraph returns one `Text` block, lazy source selection uses the placeholder, and the `picture` source is not extracted.

- [ ] **Step 3: Implement recursive, ordered media extraction**

Change the public models and parser boundary to:

```kotlin
sealed interface ArticleBlock {
    data class Text(val html: String) : ArticleBlock
    data class Image(val url: String, val description: String? = null) : ArticleBlock
}

object ArticleHtmlParser {
    fun parse(html: String?, baseUrl: String? = null): List<ArticleBlock>
}
```

Parse with `Jsoup.parseBodyFragment(html, baseUrl.orEmpty())`, discard `script`, `style`, `noscript`, and `iframe` elements, recurse through generic wrappers, and split inline containers around image-bearing descendants. Select image sources in this order: nonblank `data-src`, `data-original`, `data-lazy-src`, non-placeholder `src`, `srcset`, then a containing `picture source[srcset]`. Select the last nonblank `srcset` candidate and strip its density or width descriptor. Resolve non-data and non-absolute candidates through the Jsoup element base URI. Flush text before every image so output order remains literal. Add `description` to `ArticleBlock.Image` with a default value of null, but leave extracted descriptions null in this minimal implementation.

- [ ] **Step 4: Run the parser tests and verify all cases pass**

Run: `./gradlew testDebugUnitTest --tests com.folio.reader.data.repository.ArticleHtmlParserTest --no-daemon`

Expected: `BUILD SUCCESSFUL` with zero failed parser tests.

- [ ] **Step 5: Add and satisfy the image-description regression**

Add a test that parses `<img src="hero.jpg" alt="Hero">`, casts the result to `ArticleBlock.Image`, and asserts the literal description `Hero`. Run the focused parser test to observe `expected:<Hero> but was:<null>`, then set descriptions from trimmed, nonblank `alt` attributes and rerun the suite to green.

- [ ] **Step 6: Replace the lossy Compose span conversion with themed TextView interoperability**

Keep the public `HtmlText(html: String, modifier: Modifier = Modifier)` signature. Replace `ClickableText` and `spannedToAnnotatedString` with `AndroidView` hosting a transparent `TextView`. In `update`, assign `HtmlCompat.fromHtml(html, HtmlCompat.FROM_HTML_MODE_COMPACT)`, `LinkMovementMethod.getInstance()`, `MaterialTheme.colorScheme.onSurface`, `MaterialTheme.colorScheme.primary`, and the Material body-large text size. Set `includeFontPadding` to false and line spacing to match readable article prose.

In `ReaderScreen`, call `ArticleHtmlParser.parse(html, article.url)` and pass `block.description` to `AsyncImage.contentDescription`.

- [ ] **Step 7: Run focused unit tests and compile the debug app**

Run: `./gradlew testDebugUnitTest --tests 'com.folio.reader.data.repository.*' assembleDebug --no-daemon`

Expected: all repository tests pass and `app/build/outputs/apk/debug/app-debug.apk` is produced.

- [ ] **Step 8: Commit the independently verified article fix**

```bash
git add app/src/main/java/com/folio/reader/data/repository/ArticleHtmlParser.kt app/src/main/java/com/folio/reader/ui/screens/reader/HtmlText.kt app/src/main/java/com/folio/reader/ui/screens/reader/ReaderScreen.kt app/src/test/java/com/folio/reader/data/repository/ArticleHtmlParserTest.kt
git commit -m "fix: render formatted article images"
```

---

### Task 2: Long-press tooltips for icon-only actions

**Files:**
- Create: `app/src/main/java/com/folio/reader/ui/components/TooltipIconButton.kt`
- Create: `app/src/androidTest/java/com/folio/reader/ui/components/TooltipIconButtonTest.kt`
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/java/com/folio/reader/ui/navigation/FolioScaffold.kt`
- Modify: `app/src/main/java/com/folio/reader/ui/screens/articles/ArticleListScreen.kt`
- Modify: `app/src/main/java/com/folio/reader/ui/screens/feeds/FeedsScreen.kt`
- Modify: `app/src/main/java/com/folio/reader/ui/screens/login/LoginScreen.kt`
- Modify: `app/src/main/java/com/folio/reader/ui/screens/reader/ReaderScreen.kt`
- Modify: `app/src/main/java/com/folio/reader/ui/screens/search/SearchScreen.kt`
- Modify: `app/src/main/java/com/folio/reader/ui/screens/settings/SettingsScreen.kt`

**Interfaces:**
- Produces: `TooltipIconButton(label: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true, content: @Composable () -> Unit)`.
- Consumes: Material 3 `TooltipBox`, `PlainTooltip`, `TooltipDefaults`, and `rememberTooltipState`.

- [ ] **Step 1: Add Compose UI test dependencies and a failing long-press test**

Add BOM-aligned aliases for `androidx.compose.ui:ui-test-junit4` and `androidx.compose.ui:ui-test-manifest`, wire them as `androidTestImplementation` and `debugImplementation`, and configure the debug build with `applicationIdSuffix = ".debug"` plus `versionNameSuffix = "-debug"`. Then create:

```kotlin
@get:Rule
val compose = createComposeRule()

@Test
fun longPressShowsTheButtonLabel() {
    compose.setContent {
        MaterialTheme {
            TooltipIconButton(label = "Search", onClick = {}) {
                Icon(Icons.Default.Search, contentDescription = null)
            }
        }
    }
    compose.onNodeWithContentDescription("Search").performTouchInput { longClick() }
    compose.onNodeWithText("Search").assertIsDisplayed()
}
```

- [ ] **Step 2: Run the instrumentation compilation and verify it fails because the wrapper is missing**

Run: `./gradlew compileDebugAndroidTestKotlin --no-daemon`

Expected: unresolved reference errors for `TooltipIconButton`.

- [ ] **Step 3: Implement the tooltip wrapper**

Create a Material 3 plain tooltip with a remembered state and an `IconButton` anchor. Apply `Modifier.semantics { contentDescription = label }` to the button so the same label serves accessibility and tooltip text. Keep icons inside the wrapper at `contentDescription = null` to avoid duplicate semantics.

- [ ] **Step 4: Convert every icon-only IconButton call site**

Replace the direct `IconButton` calls in the seven listed screens and navigation file. Preserve all existing click handlers, enabled states, tints, loading indicators, and dynamic labels. Do not wrap navigation items, radio buttons, switches, text buttons, or the labeled extended floating action button.

- [ ] **Step 5: Compile and run the tooltip instrumentation test on the K60**

Run: `ANDROID_SERIAL=192.168.27.182:37713 ./gradlew connectedDebugAndroidTest --no-daemon`

Expected: the long-press test passes on Android 16 and no other instrumentation test fails.

- [ ] **Step 6: Commit the independently verified tooltip change**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/java/com/folio/reader/ui app/src/androidTest/java/com/folio/reader/ui/components/TooltipIconButtonTest.kt
git commit -m "feat: add icon button tooltips"
```

---

### Task 3: Day/night splash screen and app-local night mode

**Files:**
- Create: `app/src/main/java/com/folio/reader/ui/theme/NightModeController.kt`
- Create: `app/src/test/java/com/folio/reader/ui/theme/NightModeControllerTest.kt`
- Create: `app/src/main/res/values-night/colors.xml`
- Modify: `gradle/libs.versions.toml`
- Modify: `app/build.gradle.kts`
- Modify: `app/src/main/res/values/colors.xml`
- Modify: `app/src/main/res/values/themes.xml`
- Modify: `app/src/main/AndroidManifest.xml`
- Modify: `app/src/main/java/com/folio/reader/FolioApp.kt`
- Modify: `app/src/main/java/com/folio/reader/ui/theme/ThemeViewModel.kt`

**Interfaces:**
- Produces: `NightModeController.apply(mode: ThemeMode): Unit`.
- Produces: `ThemeMode.toPlatformNightMode(): Int` and `ThemeMode.toCompatNightMode(): Int` for deterministic mapping tests.
- Consumes: `SettingsStore.themeMode` at process startup and after settings changes.

- [ ] **Step 1: Add AppCompat and failing night-mode mapping tests**

Add stable `androidx.appcompat:appcompat:1.7.1`. Create tests asserting `LIGHT` maps to `MODE_NIGHT_NO`, `DARK` maps to `MODE_NIGHT_YES`, and `SYSTEM` maps to `UiModeManager.MODE_NIGHT_AUTO` for API 31 plus `AppCompatDelegate.MODE_NIGHT_FOLLOW_SYSTEM` for older APIs. `MODE_NIGHT_AUTO` clears the package-specific yes/no override by producing an undefined package night configuration. On API 26 through 30, document that the pre-process starting window follows the device theme because AppCompat state is process-local.

- [ ] **Step 2: Run the focused tests and verify they fail because the controller and mappings are absent**

Run: `./gradlew testDebugUnitTest --tests com.folio.reader.ui.theme.NightModeControllerTest --no-daemon`

Expected: unresolved references for the new mapping functions.

- [ ] **Step 3: Implement the controller and startup restoration**

Implement `NightModeController` with application-context injection. On API 31 and newer, call `context.getSystemService(UiModeManager::class.java).setApplicationNightMode(mode.toPlatformNightMode())`; otherwise call `AppCompatDelegate.setDefaultNightMode(mode.toCompatNightMode())`.

Inject `SettingsStore` and `NightModeController` into `FolioApp`. Immediately after `super.onCreate()`, read the persisted theme mode once with `runBlocking { settingsStore.themeMode.first() }`, parse it with the same safe fallback used by `ThemeViewModel`, and apply it before scheduling work. Inject the controller into `ThemeViewModel` and apply the selected mode after persistence.

- [ ] **Step 4: Define proper day/night splash resources**

Change `Theme.Folio` to inherit from `Theme.AppCompat.DayNight.NoActionBar`. Add `Theme.Folio.Starting` with `Theme.SplashScreen`, `windowSplashScreenBackground`, `windowSplashScreenAnimatedIcon`, and `postSplashScreenTheme`. Define `splash_background` as a light neutral in `values/colors.xml` and a dark neutral in `values-night/colors.xml`. Point `MainActivity` at `Theme.Folio.Starting`; launcher aliases inherit that target activity theme.

- [ ] **Step 5: Run focused unit tests, resource processing, and debug assembly**

Run: `./gradlew testDebugUnitTest --tests com.folio.reader.ui.theme.NightModeControllerTest processDebugResources assembleDebug --no-daemon`

Expected: mapping tests pass, resources link, and the debug APK assembles.

- [ ] **Step 6: Commit the independently verified splash change**

```bash
git add gradle/libs.versions.toml app/build.gradle.kts app/src/main/AndroidManifest.xml app/src/main/java/com/folio/reader/FolioApp.kt app/src/main/java/com/folio/reader/ui/theme app/src/main/res/values app/src/main/res/values-night
git commit -m "fix: match splash screen to app theme"
```

---

### Task 4: Documentation, full verification, and GitHub delivery

**Files:**
- Modify: `CHANGELOG.md`
- Modify only if behavior wording becomes stale: `README.md`

**Interfaces:**
- Consumes: all verified changes from Tasks 1 through 3.
- Produces: one reviewable GitHub pull request linking issues 1, 2, 3, and 4.

- [ ] **Step 1: Document the user-visible fixes**

Under `CHANGELOG.md` `Unreleased`, add an `Added` entry for icon-button tooltips and `Fixed` entries for formatted article images/media and the theme-aware splash screen. Keep each entry factual and confined to tested behavior.

- [ ] **Step 2: Run the complete local verification suite**

Run: `./gradlew testDebugUnitTest lintDebug assembleDebug assembleRelease --no-daemon`

Expected: all unit tests and lint checks pass; debug and unsigned minified release APKs are built.

- [ ] **Step 3: Install the debug APK on the K60 without replacing the production-signed app**

Install the `.debug` package with `ANDROID_SERIAL=192.168.27.182:37713 ./gradlew installDebug --no-daemon`, then force-stop and launch the resolved debug launcher alias. Confirm the production `com.folio.reader` package and its data remain installed and untouched.

- [ ] **Step 4: Run real-device acceptance checks**

Use UI Automator bounds rather than screenshot coordinates. Verify that a real FreshRSS full-content article and reader-mode article show at least one image block where source HTML contains an image, headings/lists are visually distinct from body prose, links open externally, and the reader remains swipeable. Long-press representative top-bar, row-action, and reader-action icons and verify their exact tooltip text. Switch Folio among Light, Dark, and System default, force-stop between launches, and capture the starting window to confirm the splash background matches each mode. Confirm no crash or relevant exception in `adb logcat`.

- [ ] **Step 5: Remove device and local diagnostic artifacts**

Delete temporary screenshots, screen recordings, UI dumps, and any debug-key-signed copy that uses the production application ID. Leave the user's production Folio data and credentials untouched.

- [ ] **Step 6: Review the final diff and commit documentation**

Run: `git diff --check && git status --short && git diff origin/main...HEAD --stat`

Then stage only `CHANGELOG.md` and any intentionally updated `README.md`, and commit with `git commit -m "docs: record open issue fixes"`.

- [ ] **Step 7: Push the branch and create the pull request**

Push `codex/fix-open-issues` to `origin`. Create a ready pull request against `main` with a neutral summary, the exact verification commands and device environment, and `Closes #1`, `Closes #2`, `Closes #3`, and `Closes #4` in the body.

- [ ] **Step 8: Check CI and address any new failure before handoff**

Wait for GitHub Actions associated with the pull request head SHA. If a check fails, inspect its logs, reproduce locally when possible, add a focused regression, fix the root cause, rerun local verification, and push the additional commit. Finish only when the pull request checks are green or an external GitHub service failure is clearly identified.
