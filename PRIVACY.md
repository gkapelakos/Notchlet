# Notchlet privacy notice · Alpha 2

**Lite** runs in its own window. It declares no Android permissions and contains no notification listener or overlay service. Android supplies screen cutout geometry, system time, next alarm time, torch state and available battery readings. The app does not open a camera or capture images.

**Full** adds optional display over other apps and notification access. Android can deliver all accessible notifications to an authorised listener. To prioritise activities, Notchlet processes notification keys, app identifiers, categories, session tokens, progress and timing in memory. An expanded media pill queries playback state and duration. Display switches control what appears. They do not narrow the notification permission granted by Android.

**Message previews** are off by default. When enabled, the most recent eligible alert can hold the source app, truncated title and message and a reply action. Previews expire after 12 seconds or when dismissed by the source or the screen turns off. An open reply can keep the action for up to two minutes. Text can remain visible in the reply window until closed. Other people can read the unlocked screen. Sending requires tapping Send and passes the typed reply to the source app via Android RemoteInput. That app handles delivery under its own privacy policy.

**Storage and controls** · Neither edition requests internet access or includes analytics or adverts. Preferences and calibration are local. Notification content and drafts are not written to app storage. Revoke notification access and display-over-other-apps access in Android Settings to disconnect Full. Clear app storage to reset preferences.

For questions, use the [project issue tracker](https://github.com/gkapelakos/Notchlet/issues). Never include private notifications, contact details or message screenshots in public reports.
