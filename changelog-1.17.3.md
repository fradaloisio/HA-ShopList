## What's new

### Wear OS app
- Items ticked off while the watch was offline (e.g. in airplane mode) now reach Home Assistant and the phone reliably once the connection is back, also if the watch app is closed.
- A list switched on the watch while it was offline is now taken over by the phone as soon as both are connected again. If the list was switched on both, the latest choice counts.
- Every list keeps its own offline changes: switching lists on the watch no longer loses changes that were not sent yet.
- Completed items can be collapsed. They are collapsed at first, like on the phone.
- Login pages of public Wi-Fi networks or proxies are no longer mistaken for Home Assistant, so changes are not lost there.
- If a connection was dropped, the watch tries again right away.

### Home screen widgets
- **Live updates:** "Shopping list" and "List" have a new switch in the widget settings. While the phone is unlocked, changes from Home Assistant appear within seconds. It is off by default: when it is on, the app keeps running in the background, may use more battery and shows a permanent notification, which you can turn off in the notification settings of Android.
- **Refresh button:** while live updates are off, the widget has a button that loads the list again. From Android 12 on, it is made to work in battery saver as well.

### Home screen widgets (already in 1.17.2)
- Widgets keep showing the last known list without a connection. Items can still be ticked off; the changes are sent in the background.
- Every widget has its own settings for colors and opacity. They open when you add the widget and later from the widget menu, if your launcher supports it.
- Completed items can be collapsed, and the list widgets look more like the app.

### Help
- The help now covers live updates, the refresh button, the widget settings and collapsing completed items, in all 13 app languages.

### Fixes
- Widgets no longer get stuck on a white area with a loading circle after the phone was restarted. This happened when Android ended the app while the widget was being drawn.
- Changes from Home Assistant that arrive right after each other are no longer missed, so the list on the phone stays up to date.
- The phone app checks its connection to Home Assistant again when you return to it.
- The title and the channel name of the notifications about new items are now translated into every app language.
- The phone app no longer crashes when Google Play services are disabled. They are only needed to connect the phone and watch apps.

### Updating
- Please update both the phone and the watch app so that list switches made offline are synced.
