# Google Play submission packet

Start with the [recorded Play milestones and remaining checks](status.md#google-play-evidence).
The last documented closed-test draft was **1.0.9 (code 13)** on November 13,
2026. Check the actual build and review state in Play Console before reusing
any listing or declaration.

Package `dev.burooj.speedbreaker`, minimum API 26, target API 36.
Check the [build configuration](../../app/build.gradle.kts) and
[target policy](https://support.google.com/googleplay/android-developer/answer/11926878?hl=en)
at submission. Hosted CI produces an unsigned Play Android App Bundle and APK.

## Listing

Uploadable English metadata is in `fastlane/metadata/android/en-US/`. It states
actual behavior, Accessibility use, the eight-second navigation hold, Settings
escape, Phone permission and call-detection limits. The saved category is
**Productivity**. The app is free, with no ads, in-app purchases or subscriptions.
The external direct-tip route stays inactive until the destination and policy
eligibility are verified.

- Privacy: https://beejsbj.github.io/speedbreaker/privacy.html
- Website/help: https://beejsbj.github.io/speedbreaker/support.html
- Source and issue tracker: https://github.com/beejsbj/speedbreaker

The policy/help URLs are deployed and HTTP 200 was verified. Settings (the gear on Home) links to Help
and the privacy policy; the disclosure page links to the policy before consent. The public developer/support email is
`burooj.bj+playsupport@gmail.com` (owner decision, October 12, recorded in
[status.md](status.md)). Confirm verification of that address in Play Console
for [#60](https://github.com/beejsbj/speedbreaker/issues/60). Entering it in
the listing does not establish verification.

The [saved listing](https://github.com/beejsbj/speedbreaker/issues/61#issuecomment-6860028842)
used four 1.0.7 screenshots. The [metadata check](../../scripts/check_store_metadata.py)
can pass without local phone screenshots. Compare the images saved in Console
with the intended Play build, especially the [disclosure changes](../../CHANGELOG.md).
Capture any replacements from the running app. Keep personal device content
out of screenshots and the Accessibility video.

## App access

No account, login, subscription, paywall or server credentials are required.
All free features are available offline. To review:

1. Open the app. Read the full Accessibility disclosure. Decline closes the app
   without accepting consent; reopening shows it again. Accepting opens Home.
2. Open Accessibility settings through Home and enable **Speedbreaker**.
   Phone permission is optional (Settings → Reliability); breaths run without it.
3. Pick a harmless app such as Calculator; no targets or detours are preselected.
4. Check that the current time falls within your chosen schedule, then open the
   target. Observe the breath and navigation hold. After eight seconds Leave,
   configured detours and Pause become available; Continue waits for the full
   configured breath. Pause also requires notification access.
5. Android Settings and supported system/call safety surfaces interrupt. Disable
   the service or uninstall through Android Settings to stop it.

Sideload restrictions may require Android's Allow restricted settings option;
that is a test-install limitation, not a consent step to hide in a demo.

## AccessibilityService declaration draft

**Not an accessibility tool:** do not set `isAccessibilityTool=true` or claim a
disability exemption. It is a general attention aid; no medical claims.

**Purpose:** identify the app the user is opening and present a breathing pause
for targets selected by the user. Optional check-ins repeat during continuous
visible use. The user decides whether to continue, leave, pause or open a chosen
alternative. Settings, lock-screen and detected calls yield immediately.

**Data accessed:** visible-window package names and Accessibility event/window
metadata, including relevant non-target and system app identities. No screen
text traversal, typed-input reading, message reading, screenshots or usage log.
Window ids and types (application, system, keyboard) are read to tell apps from
system surfaces; window positions and sizes are not. The overlay is a full-screen
surface, and the notification shade is not reachable over it during the
eight-second hold.
Package names and timers are processed locally. Selected targets, schedules and
pause state remain in a local database and are never uploaded.

**Actions:** show an Accessibility overlay and perform the user's navigation
choices. For the first eight seconds it intentionally consumes ordinary Back,
Home and Recents; it releases choices as described above. It does not prevent
Settings access, disablement or uninstall, and is not parental or enterprise
control. Actual native Settings reachability during the hold must be demonstrated;
a shell command launching Settings is insufficient evidence.

**Consent:** separate prominent first-run disclosure explaining what is observed,
why and local processing; accept and decline actions precede service enablement.
Runtime Phone/notification consent is separate and optional. Existing privacy acknowledgment
is not a substitute for the visible disclosure in the new-install video.

**Video:** show first launch, all disclosure text (scroll visibly), decline and
reopen, accept, native service grant, target selection, actual breathing/choices,
and Settings escape/disablement. The [1.0.9 declaration record](https://github.com/beejsbj/speedbreaker/issues/62#issuecomment-6862504834)
supersedes the earlier recordings. Confirm the video matches the candidate
and demonstrates native Settings access during the hold. The record alone
does not establish this. The navigation hold remains a policy review risk.

If the candidate includes the [revised call disclosure in #104](https://github.com/beejsbj/speedbreaker/pull/104),
check the declaration and record the new disclosure before submission.
Record manually on a phone or emulator, review the recording and update
the URL. The hosted `First-run walk` supplies still screenshots only.

Policy sources:
[declaration/disclosure/video](https://support.google.com/googleplay/android-developer/answer/10964491?hl=en),
[Accessibility API restrictions](https://support.google.com/googleplay/android-developer/answer/16558241?hl=en).

## Data safety draft

The direct-tip candidate has no payment/analytics SDK, Internet permission or
backend. The [official Data safety guide](https://support.google.com/googleplay/android-developer/answer/10787469?hl=en)
excludes data processed only on the device. Compare the saved form with
the final dependency and manifest inventory before submission.

| Data / field | Draft answer and evidence |
| --- | --- |
| Data collected off-device | No. App identities, local settings, active timers and aggregate call state stay on the phone. |
| Data shared | No. No data payload is attached to browser links or redirect intents. External websites operate under their own policies. |
| Card/payment information, purchase history | Not accessed by the app. No native billing SDK, receipts, payment status or purchase history. Current Play support action is inactive. |
| Location, contacts, messages, media, health, identifiers/analytics/crash logs | No code or resolved runtime SDK collecting these off-device. |
| Data deletion | Clear app storage/uninstall deletes local settings, pause records and the breathing total (also resettable in Settings); there is no Speedbreaker account or cloud record. External website/payment records are separate. |
| Encryption in transit | No app data transmitted; follow the form's no-collection branch rather than imply a backend. |
| Independent security review badge | No: code/model reviews are not a certified MASA review. |

The prior native Billing prototype added Google DataTransport and network
permissions through transitive dependencies; it has been removed from this
candidate. Do not reuse its financial-data declarations or claim an enabled
external tip is approved. See [direct-tip eligibility](play-tips.md).

## Content rating and audience

[The saved questionnaire](https://github.com/beejsbj/speedbreaker/issues/61#issuecomment-6860028842)
records IARC ratings of Everyone / PEGI 3 / 3+, a target age of 18+ and the
health category “Stress management, relaxation, mental acuity”. The content
rating and intended audience are different fields. Check the owner's actual
audience, countries, trader status and health declaration for the candidate.
Avoid medical, Families or disability-tool claims.

Questionnaire facts to verify include no user-generated content, chat, social
interaction, ads, location sharing, gambling, loot boxes, violence, sexual
content, substances or medical diagnosis or treatment. The app has no in-app
purchase. Disclose any future external contribution link in applicable
monetary-purchase questions.

## Signing and tracks

The [November 9 decision](https://github.com/beejsbj/speedbreaker/issues/63#issuecomment-6735852709)
keeps Google's [Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756?hl=en)
key and manual publishing. The [internal release](https://github.com/beejsbj/speedbreaker/issues/63#issuecomment-6745056118)
registered the separate upload key. The upload key authenticates the bundle.
Google signs installed APKs with the app signing key. Verify each certificate
against its own recorded public fingerprint. Keep private keys and passwords
out of source, CI artifacts and public evidence.

**Switching channels clears local data.** The Play and GitHub APKs have
different signing identities. Neither can update the other in place.
Uninstalling clears settings and totals. Use another device to keep them.
Leave the [GitHub signing lineage](../release.md) unchanged.

Use internal testing to check installation, consent, optional Phone permission,
target selection, safety escapes, local retention and updates within Play.
Verify any external tip checkout separately before enabling its link.

## Closed testing and production access

1. Check whether the closed track is active and confirm the release code,
   review state and account requirements in Play Console.
   [#95](https://github.com/beejsbj/speedbreaker/pull/95) explains group
   access and Play opt-in. Group membership, page visits and internal installs
   do not establish participation.
2. [#64](https://github.com/beejsbj/speedbreaker/issues/64#issuecomment-8199504831)
   distinguishes a recruitment goal of 20+ from the recorded minimum of
   **12 opted-in testers for 14 continuous days**. Confirm the applicable
   threshold against [Google's rules](https://support.google.com/googleplay/android-developer/answer/14151465?hl=en)
   and verify the eligible count and uninterrupted dates in Console.
3. Summarize feedback, fixes and remaining limitations such as
   [#94](https://github.com/beejsbj/speedbreaker/issues/94#issuecomment-8199502085)
   without identifying testers. Keep the owner's production-access application
   and production submission decisions separate. Record any application,
   approval and rollout in [status.md](status.md) only with Play evidence.
   Keep private account details and screenshots out of the repository.
