# Help

ShopList shows a shopping list from Home Assistant – or an offline list that is stored only on this device. Changes are synced live with Home Assistant and all other devices. Without a connection the app keeps them and sends them later.

[toc] Contents

## The main screen

![Main screen](main.webp)

- Type new items into the field “New item”. Suggestions come from your product history. The “?” next to the field chooses the section of the store, “+” adds the item.
- Tap the checkbox to tick an item off. Tap the name to edit it, including its section.
- Press and hold an item, then drag it to sort the list. Done items are collected below and removed with “Clear completed”.

### Switching the list

![List menu](list_menu.webp)

Tap the list name at the top left. All to-do lists from Home Assistant are offered; the current one is ticked.

## Stores: one order per shop

Every shop is laid out differently. A store remembers in which order you walk through the sections and which sections it has.

- In the shop the list follows your route – no walking back and forth.
- Sections a shop doesn’t have (e.g. a deli counter at the discount store) can be hidden. They are then no longer offered for new items.
- Example: “Supermarket” with the bakery at the entrance, “Discount store” with drinks first, “Farmers market” with only fresh food.

## Linking lists and stores

Every list has its store. Which store belongs to which list is set in the “Lists” tab; lists without a store use the first store. When you switch the list – in the app or on the watch – its items are sorted along its store right away.

- Example: list “Drugstore” with store “Discount store”, list “Farmers market” with store “Farmers market”. Tapping the list is enough and the order is right.

## The settings

The settings have five tabs. Tap an icon or swipe sideways to switch. Changes to the connection, the list display and the stores are applied with “Save”; switches take effect right away. The (i) next to many settings explains them in detail.

### Connection

![Connection tab](settings_connection.webp)

- Offline list: the list is kept only on this device, without Home Assistant.
- Home Assistant URL and long-lived access token: the connection to your server. You create the token in Home Assistant in your profile under “Security”.

### Lists

![Lists tab](settings_lists.webp)

- List display: “Simple” shows one flat list, “Categorized” groups the items by section in the order of the active store.
- Your lists: all to-do lists from Home Assistant, each with its store.
- Creating and deleting lists needs the token of an administrator. Only lists of the “Local To-do” integration can be deleted – for other integrations Home Assistant would remove the whole integration.

### Stores

![Stores tab](settings_markets.webp)

- The selection field chooses which store you edit. The pencil renames it, the bin deletes it – the last store is always kept.
- Drag sections by the handle into the order of your route; the switch hides a section.

![Add store](market_add.webp)

“+” adds a store: empty with the default order, or as a copy of an existing store, which you then only adjust.

### Data

![Data tab](settings_data.webp)

- Notifications: the app reacts to changes from Home Assistant in the background as well.
- Product history: the basis for suggestions; it can be cleared here.
- Backup and restore: an encrypted file with connection, stores and product history.

## Home screen widgets

Four widgets bring the list to your home screen: long-press the home screen → Widgets → HomeShopList. All of them show the current list of the app, and you can resize them.

- “Shopping list”: list with input field, category choice and list switch.
- “List”: just the shopping list.
- “Quick add”: just the input field with category choice.
- “List switch”: shows the current list with the number of open items and switches it.

### Using the widgets

- A tap on the box ticks an item off, or back on. “Clear completed” below the completed items removes them after a confirmation.
- A tap on the input field opens the input right over the widget, with suggestions from your product history. It stays open, so you can add several items in a row.
- The symbol next to the field chooses the category for new items.
- A tap on the list name switches the list. The switch applies to the app and all widgets.
- The house and the arrow at the top right open the app.
- A tap on “Completed” expands the completed items and collapses them again.
- Set the colors and opacity of each widget when adding it, or later from the widget menu if your launcher supports it.
- While the app is running, the widgets update right away. Otherwise they update when you use them and about every 30 minutes.
- For faster changes, “Shopping list” and “List” have the switch “Live updates” in the widget settings: while the phone is unlocked, changes appear within seconds. When it is off, the refresh button at the top of the widget loads the list again.

## Offline

- Without a connection you can keep ticking off and adding items. Changes stay assigned to their list and are sent as soon as the connection is back.

## The watch (Wear OS)

![Watch](wear.webp)

- The watch takes the connection, lists and stores from the phone automatically.
- At the top left you switch the list – the phone switches too. In the middle you see the number of open items; “+” adds an item.
- Tap an item to tick it off. “Delete completed” at the end of the list removes the completed items. Completed items are collapsed. Tap “Completed” to show them.
- Without a connection the watch keeps working with the last loaded list; the circle around the number turns orange. Changes are sent as soon as the connection is back.
- The tile shows the number of open items of the current list.

### Adding items

- “+” opens the watch’s text input – keyboard or voice, depending on the watch – with your most used products as suggestions.
- Known products get their category automatically.
- For new products you pick the category by its icon. You see the categories that are active in the store of the current list, in its order. ✕ adds the item without a category, “Back” cancels.
