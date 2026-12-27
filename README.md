# Date Timer
Native Android home screen countdown widget, Android 8+. Offline; each widget has its own settings. Tap a widget to edit. The system Chronometer displays total hours, minutes and seconds; Android may delay the annual rollover while asleep. Add the widget from the home screen widget picker.

Build: GitHub Actions → Build APK. Set repository Actions secrets TIMER_KEY_BASE64 (base64 of the private signing keystore) and TIMER_STORE_PASSWORD (keystore and key password). Never commit the signing key. Keep a private backup. For updates retain the same signing key and applicationId and increase versionCode in app/build.gradle. Install the new APK over the old one.
