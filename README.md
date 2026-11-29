# Home ShopList (Android)

## Important note for updates

- Starting with version `1.8`, the app uses a new app ID.
- If you currently use a version older than `1.8`, you cannot update directly to `1.8` via in-app update.
- In that case, please uninstall the old app first and then install version `1.8` or newer manually.
- After that, future updates can be installed in-app again as usual.

---

Standalone Android app for **Home Assistant Todo Lists** with live updates via the Home Assistant WebSocket API.

---

## Table of Contents

- [Installation](#installation)
- [Create a Long-Lived Access Token in Home Assistant](#create-a-long-lived-access-token-in-home-assistant)
- [Configuration](#configuration)
- [Categorize Items](#categorize-items)
- [Rename Items](#rename-items)
- [Sort Items](#sort-items)
- [Settings](#settings)
- [Delete Completed Items](#delete-completed-items)
- [Wear OS Companion App](#wear-os-companion-app)
- [Screenshots](#screenshots)
- [Support](#support)

---

## Installation

<a href="https://play.google.com/store/apps/details?id=de.robnice.homeshoplist"><img alt="Get it on Google Play" src="https://play.google.com/intl/en_us/badges/static/images/badges/en_badge_web_generic.png" height="80"></a>

Get the app on **[Google Play](https://play.google.com/store/apps/details?id=de.robnice.homeshoplist)**.

Alternatively, download the latest APK from **[Releases](https://github.com/robNice/HA-ShopList/releases)**.

---

## Create a Long-Lived Access Token in Home Assistant

The app requires a **Long-Lived Access Token** to connect to Home Assistant.

To create one:

1. Open your **Home Assistant interface**
2. Click your **user profile** in the bottom left
3. Scroll to the **Long-Lived Access Tokens** section
4. Click **Create Token**
5. Enter a name (e.g. `HA Shopping List`)
6. Copy the generated token

⚠️ The token is **only shown once**, so make sure to save it immediately.

---

## Configuration

When the app is started for the first time, the **Settings screen** opens automatically.

The following settings must be configured:

### Home Assistant URL
The URL of your Home Assistant instance (including port if necessary).  
The app automatically normalizes the URL.

### Token
Enter the previously created **Long-Lived Access Token** here.

### List

After entering the URL and token, the app automatically loads all available **Home Assistant Todo Lists (`todo.*`)**.

These appear as a **dropdown selection**.

The selected list is saved and automatically reused the next time the app starts.

---

## Categorize Items

Items can be assigned to categories in multiple ways.

### When adding a new item

Choose the desired category next to the input field before adding the item.

### In the list

Open items can be categorized directly in the list:

1. Drag an item into another category to reorder and reassign it at the same time
2. Change the category with the category button on the item row

---

## Rename Items

An existing item can be renamed directly in the list.

Steps:

1. Tap the **item text**
2. The input field appears
3. Enter the new name
4. Confirm with **Enter / Done**

The change is immediately sent to Home Assistant.

---

## Sort Items

Open items can be reordered using **drag & drop**.

Steps:

1. **Press and hold** an item
2. Drag the item to the desired position
3. Release it

The new order is automatically saved in Home Assistant.

---

## Settings

The Settings screen also contains list-specific display and area options.

### List display

You can choose whether the list is shown as:

- **Simple**
- **Categorized**

### Area editor

The area editor lets you:

- enable or disable areas
- change the area order

---

## Delete Completed Items

Completed items can be removed in bulk.

Steps:

1. Scroll to the bottom area of the list
2. Select **“Delete completed items”**
3. Confirm the deletion in the dialog

All completed items will then be removed from the list.


## Wear OS Companion App

The app includes a **Wear OS companion app** for quick access to your shopping list directly from your watch.

### Features

- Check and uncheck items; completed items can be collapsed
- Add items, with your most used products as suggestions
- Switch lists – the phone switches too
- Works offline with the last loaded list: changes are sent as soon as the connection is back
- Categorized view with area icons (mirrors the display mode set in the phone app)
- Delete all completed items (with confirmation dialog)
- Settings (URL, token, list, display mode) are synced automatically from the phone app — no manual setup required on the watch

### Installation

The watch app is a separate app and is **not** included in the phone APK. Phone and watch app must come from the same source (both from Google Play or both from GitHub), otherwise they cannot exchange data.

- **Google Play:** install HomeShopList on the watch from the Play Store on the watch.
- **GitHub:** install `homeShopList-wear-<version>.apk` on the watch, e.g. with `adb install`. A release only includes it if the watch app has changed; otherwise use the one from the latest release that has it.

> The phone app does **not** need to be open for the watch app to work. Settings are transferred to the watch in the background.

### Tile

In addition to the app, a **tile** is available for the watch face carousel.

- Shows the list name, the number of open items and a progress ring
- Tap it to open the list in the watch app
- Updates when the list changes in the phone or watch app, and regularly in the background

**To add the tile:**

1. Long-press the watch face
2. Swipe left to the tile carousel
3. Tap the **+** button
4. Select **Home ShopList**

---

## Screenshots
<img src="docs/hsl_dark_categories.png" alt="Dark mode categories" width="250">
<img src="docs/hsl_dark_categorized.png" alt="Dark mode categorized list" width="250">
<img src="docs/hsl_dark_categorized_completed.png" alt="Dark mode categorized completed items" width="250">
<img src="docs/hsl_dark_simple.png" alt="Dark mode simple list" width="250">
<img src="docs/hsl_dark_simple_completed.png" alt="Dark mode simple completed items" width="250">
<img src="docs/hsl_light_categories.png" alt="Light mode categories" width="250">
<img src="docs/hsl_light_categorized.png" alt="Light mode categorized list" width="250">
<img src="docs/hsl_light_categorized_completed.png" alt="Light mode categorized completed items" width="250">
<img src="docs/hsl_light_simple.png" alt="Light mode simple list" width="250">
<img src="docs/hsl_light_simple_completed.png" alt="Light mode simple completed items" width="250">

---

## Support

If you like the app and want to support its development, you can buy me a coffee on Ko-fi:

[![Support me on Ko-fi](https://img.shields.io/badge/Ko--fi-Support%20me-FF5E5B?logo=ko-fi&logoColor=white)](https://ko-fi.com/robnice)
