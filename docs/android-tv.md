# Android TV

The update screen is built for a remote: large text, one highlighted button at a time,
Up and Down scroll the release notes, and Back means **Later**.

## Allowing installs

Android needs the user's OK once for your app to install updates. The update screen opens
the right settings screen when it can. Many TVs have none, so give users the adb command,
which `AppUpdater.adbGrantCommand(context)` also returns:

```
adb shell appops set <your.package> REQUEST_INSTALL_PACKAGES allow
```

## Showing over other apps

`BackgroundPrompt.BANNER` and `SCREEN` show over other apps only if your app may "display over
other apps" (`SYSTEM_ALERT_WINDOW`). TVs usually have no screen for that either:

```
adb shell appops set <your.package> SYSTEM_ALERT_WINDOW allow
```

Without it, the banner falls back to a toast and `SCREEN` waits until the app is opened.

## Not getting in the way

Use `promptGate` so nothing appears at the wrong moment. For example, a doorbell app holds
updates back while its camera pop-up is showing:

```kotlin
AppUpdater.promptGate = PromptGate { !popup.isShowing && !quietHours() }
```

Messages also wait while the screen is off.
