# Open GitHub Issues Design

## Scope

Resolve Folio GitHub issues 1 through 4 on one focused branch:

- Render images embedded at any depth in feed and reader-mode HTML.
- Preserve common article formatting such as headings, lists, quotes, emphasis, and links.
- Resolve relative image URLs and common lazy-loading attributes against the article URL.
- Show a plain tooltip when any icon-only button is long-pressed or hovered.
- Match the cold-launch splash screen to Folio's selected Light, Dark, or System default theme on Android 12 and newer, including the reported Android 16 environment. On Android 8 through 11, where the platform cannot persist an app-local night override for the pre-process starting window, match the device theme and apply Folio's explicit override as soon as the process starts.

The implementation must remain free of proprietary dependencies, support Android API 26 and newer, preserve the existing HorizontalPager reader navigation, and keep JavaScript disabled by avoiding WebView-based article rendering.

## Article Rendering

`ArticleHtmlParser` remains the pure Jsoup boundary between untrusted article HTML and UI blocks. It will recursively traverse wrapper elements instead of inspecting only the body's direct children. Text surrounding an image will remain in document order as text blocks, while each image becomes an `ArticleBlock.Image` with a resolved URL and optional alternative text. Image source selection will support `src`, common lazy-loading attributes, `srcset`, and `picture/source` candidates. Relative URLs will resolve against the article's canonical URL.

The Compose reader structure and Coil image loading remain in place. `HtmlText` will use an Android `TextView` hosted through `AndroidView` to display the text blocks produced by the parser. `HtmlCompat` already produces Android spans for headings, lists, quotes, emphasis, and links; allowing `TextView` to render those spans avoids the current lossy conversion into a restricted `AnnotatedString`. Links will remain tappable and open through the platform URI handler. Images stay outside `TextView` and continue to use the shared Coil loader, which preserves caching and width-aware scaling.

Unsupported executable content such as scripts and embedded frames will not run. Direct audio and video URLs may remain as links in article text, while the issue's image-media requirement is handled inline.

## Icon Tooltips

A reusable `TooltipIconButton` composable will wrap Material 3 `TooltipBox`, `PlainTooltip`, and `IconButton`. Its label will serve both as the visible tooltip and the icon content description. All icon-only buttons in the top bars, reader controls, article rows, feed and folder rows, account settings, search, and login navigation will use the wrapper. Controls that already have a visible text label, including bottom navigation and the extended add-feed button, will not receive redundant tooltips.

Dynamic actions will use the action that will occur, such as `Star` versus `Unstar`, `Mark read` versus `Mark unread`, and `Reader mode` versus `Show feed summary`.

## Splash Theme

Folio will use a dedicated `Theme.Folio.Starting` derived from `Theme.SplashScreen`, with `postSplashScreenTheme` pointing to the normal app theme. Light and night resource variants will define contrasting splash backgrounds and the launcher foreground icon.

The selected `ThemeMode` will also be applied to Android's resource configuration. On API 31 and newer, `UiModeManager.setApplicationNightMode` will persist the app-specific mode so the system can choose the correct splash before activity creation. On API 26 through 30, the starting window follows the device's `night` resource qualifier because Android does not provide a persistent app-local night override before the process launches; AppCompat applies Folio's explicit override before the first activity is created. Startup restores the persisted mode before the first activity, and changing the setting updates both DataStore and the platform mode.

## Testing

Parser regression tests will first demonstrate failures for nested images, images mixed with paragraph text, lazy-loaded sources, `picture` sources, relative URLs, and document order. Theme-mode mapping will have pure unit coverage. Compose instrumentation will long-press the reusable icon button and assert that its tooltip appears.

After focused tests pass, verification will include the complete debug unit suite, lint, debug APK assembly, unsigned minified release assembly, and Android instrumentation on the Wi-Fi-connected K60. Debug builds will use a `.debug` application ID suffix so device testing cannot replace or conflict with the production-signed installation. Device checks will cover a real FreshRSS article and reader-mode article, image loading, visible semantic formatting, tappable links, long-press tooltips, and cold launches in Light, Dark, and System default modes. Temporary diagnostic files and device artifacts will be removed after testing.

## GitHub Delivery

The verified branch will be pushed to `AlanHuang99/Folio`, and one pull request will link issues 1 through 4. CI status will be checked after publication. The issues will close through the pull request when the change is merged rather than through separate unsupported claims.
