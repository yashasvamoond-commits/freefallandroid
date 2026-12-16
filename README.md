# Freefall Android — experimental native port

Based on [Freefall v0.2.0](https://github.com/walidboulanouar/freefall/tree/v0.2.0). Instead of the desktop Python planner loop and OS input executor, this uses Android speech recognition, a fixed English command grammar, and an AccessibilityService. No model key, root, PC companion or screenshot stream. Not equivalent to the multi-step AI agent.

## Build and install

Use JDK 17, Android SDK 35 and Gradle 8.9: `gradle assembleDebug lintDebug`. Install with `adb install -r build/outputs/apk/debug/*.apk` or download and unzip Freefall-Android from a successful GitHub Actions run and open the APK on Android 8+. Debug signing keys can change between CI runs; uninstall the old debug build if signatures conflict.

## Device smoke test

1. Open Freefall, allow microphone and read the disclosure. Enable Freefall under Settings → Accessibility → Installed apps. This grants powerful screen access; enable only for a build you trust. Android or device policy may restrict sideloaded services.
2. Open Settings, tap the floating button, say “tap Display” (use an exact visible English label). Cancel first and verify nothing opens. Repeat and confirm Run. Try “back”, “scroll down”, “scroll up”, “home” and “recents”. Confirmations expire 20 seconds after starting recognition.
3. Try a missing label and a duplicate label; neither should click. Disable the service and check the overlay disappears.

Requires an installed speech provider that supports recognition from an accessibility service. Some phones restrict background microphone use. Speech may be processed online by that provider. Matching uses accessible text or descriptions, not pixels; custom canvases, complex lists and multiple scroll panes may fail. Window checks cannot detect every content change within an app. Avoid sensitive screens and transactions.
