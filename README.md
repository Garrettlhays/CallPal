# CallPal

A spam call blocker for Android 11 and newer, from the makers of CleanPal. A paid app with no ads.
It has no internet access: calls and rules never leave the phone.

## What it stops

Android hands CallPal every incoming call from a number that is **not** in your contacts, once
CallPal is set as the phone's caller ID and spam app. Contacts always ring.

| Rule | What it catches | On at first |
|---|---|---|
| Faked caller ID | Calls whose number failed the carrier's STIR/SHAKEN check | Yes |
| Spam waves | The third different number from one area code + prefix (313-555-…) in a day | No |
| Look-alike numbers | Numbers that start like your own (neighbor spoofing) | No |
| Hidden numbers | Private or unknown caller ID | No |
| Other countries | Numbers outside the US and Canada | No |
| Everyone not in your contacts | Comes in without a ringtone; you can still answer | No |
| Your block list | Single numbers, or patterns like `313-555-*` | |
| Allowed | Numbers and patterns that always ring, whatever the rules say | |

Caught calls are either hung up on or let in without a ringtone; the person picks which.
Numbers saved in contacts can't be blocked by CallPal, because Android never shows those calls to it.
The home screen spots new spam waves in the call list and offers to block the whole prefix in one tap.

Android does not let other apps read the "Suspected spam" label from Google's Phone app, so CallPal
uses its own rules. Google's own filter can stay on as well.

## Make the APK

**With GitHub:** every push runs the "Build APK" action. Open the finished run and download
`CallPal`; the APK is inside.

**With Android Studio:** open this folder and press Run.

**With a terminal and the Android SDK:** `gradle assembleDebug` (Gradle 8.14). The APK lands in
`app/build/outputs/apk/debug/`.

Each GitHub build signs with a fresh test key, so uninstall the old version before installing a new one.

## First start

1. Open the APK on the phone and allow installing from that source.
2. Tap **Turn on protection** and choose CallPal as the caller ID & spam app.
3. Look through **Rules** and turn on the ones you want.

## Where things are

- `app/src/main/assets/index.html`: the interface. Open it in a browser to try it with sample calls.
- `app/src/main/java/com/techpal/callpal/core`: numbers, rules and spam waves. `./check.sh` tests them.
- `Screener.java`: Android's call screening service. `Store.java`: rules and call list.
  `MainActivity.java`: the window.

## Before publishing on Google Play

- Set a price in the Play Console. CallPal is a paid app with no ads.
- Sign it with your own private key.
- Add a privacy policy. CallPal asks for no permissions at all.
