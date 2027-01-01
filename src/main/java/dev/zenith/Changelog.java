package dev.zenith;

import java.util.List;
import java.util.Set;

public final class Changelog {
   public static final String VERSION = "7.1.0";
   public static final List<Changelog.Release> RELEASES = List.of(
      new Changelog.Release(
         "7.1.0",
         "Wolf Slayer, new dragon loot and a Dragons recipe tab",
         List.of(
            "Wolf Slayer support: Sven Packmaster and Fenrir count in Slayer Profit, kill times, drop alerts, the drop gamble and Hide Drops@@slayers",
            "Wolf Slayer Glow: lights up the wolves, mini bosses and bosses in colors you pick, as an outline or a box. The Revenant one has the same two styles@@slayers",
            "Mute Wolf Sounds, and a switch to hide Wolf Slayer chat spam@@sounds",
            "Dragons tab in the recipe menu: armor, fragments, accessories and drops sorted by dragon (/z recipes dragons)@@recipes",
            "All the recipes from the New Year's update@@recipes",
            "Glacial and Astral Dragons and all the new dragon loot, with the server's own odds, in the trackers, drop alerts and gamble@@trackers",
            "Hand & Item Animations replaces Model & Hand Scaling: presets and simple sliders for the size, place, swing and sway of what you hold@@vgeneral",
            "Make your own animated dye in the Item Customizer@@items/Item Customizer",
            "A key that opens the Item Customizer anywhere, for the item you hold or your armor with an empty hand@@items/Item Customizer",
            "Auto Sprint: sprints whenever you walk forward@@utilities",
            "Kill ding volume: turn down or mute the ding the server plays for your kills@@sounds",
            "Crosshair: a live preview while you edit it, thinner lines, and it can replace the game's crosshair in first person@@vgeneral",
            "Recipes count what's in your pets and wardrobe toward what you need@@recipes",
            "Dragon Profit counts loot at NPC prices, with a switch to go back to market prices@@trackers",
            "Armor runes look smoother, and you can hide your own in first person@@items/Item Customizer",
            "Hide Drops is tidier: Orion drops have their own group, and things that aren't drops are gone@@hidedrops",
            "The drop gamble only shows drops from the exact boss you killed@@gamble",
            "Better FPS@@fix",
            "Animated skins no longer flicker in the customizer, and customized pets no longer flicker in the pet menu@@fix",
            "Helmet skins no longer show a bit of your own head at the bottom@@fix",
            "Community Upgrades no longer counts fire sale items@@fix",
            "Close Misses Only no longer shows drops the boss can't give you@@fix",
            "Scythe hiding covers the rest of the Glacial Scythe's trail@@fix",
            "The Orion burrow tracer is steadier@@fix"
         )
      ),
      new Changelog.Release(
         "7.0.0",
         "Runes, pet skins, loadouts and wormhole trackers",
         List.of(
            "Credit to StylerWKeys, maker of Eclipse: the new Item Customizer, runes, pet skins, powder and wormhole trackers, stash, powder chest and Goop pet alerts, Community Upgrades, Armor Display, moving HUDs in chat and hiding block particles come from Eclipse@@general",
            "The Item Customizer has a new menu that shows the real item or armor piece as you change it, with dyes, armor trims and animated skins. Change several armor pieces together or one at a time@@items/Item Customizer",
            "Runes in the Item Customizer: armor, bow and kill runes that only you see, each with a preview on you@@items/Item Customizer",
            "Pet skins: pick another look for one of your pets. It shows in the pet menu, on your HUD and on the pet floating next to you. Open /pet once on every page so Zenith knows your pets@@items/Item Customizer",
            "Loadouts: save sets of item looks and switch with a key or /z loadout <name>@@items/Item Customizer",
            "Ophion Tracker: shows where Ophion is through blocks, with an arrow pointing to it@@orion",
            "Powder Tracker: Ender, Void and Rift Powder earned, and how much an hour@@mining/Powder Tracker",
            "Wormhole Runs: runs this session and in total, average time inside and runs an hour@@mining/Wormhole Runs",
            "Satchel Loot and Wormhole Core Loot: everything you got in wormholes and what it's worth@@trackers",
            "Powder Chest Alert: tells you when you uncover a Rift Powder Chest@@mining/Powder Chest Alert",
            "Full Stash Alert keeps reminding you while your material stash is full, and Stash Value shows what it's worth beside its menu@@inventory",
            "Community Upgrades: counts down your running upgrade and tells you when it's ready, even after a restart@@general",
            "Armor Display: the armor you're wearing on your HUD, with its dyes and skins@@general",
            "Goop Pet Alert: a reminder a minute into the Rift when your Goop pet isn't out@@rift",
            "Hide Block Break Particles: hides the bits that fly off blocks you mine@@general",
            "Drag any HUD while chat is open to move it. Hold Shift to place it freely@@general",
            "AFK mode: a performance mode while the /afk menu is open, a list of the dragon credits you earned (/z afk credits), and /afk can start it@@general",
            "Auto reconnect covers every kind of disconnect, keeps trying if you like, and uses DragSim's other addresses when yours doesn't answer@@general",
            "Recipes count what's in your accessory bag and find more of what's in your sacks@@inventory",
            "The Mystery emote plays its whole song and loops on the beat@@cosmetics/Emotes",
            "Popped-out name tags no longer swing across the screen while you walk@@fix"
         )
      ),
      new Changelog.Release(
         "6.9.1",
         "Smoother FPS and a Ghost Whistle fix",
         List.of(
            "Better FPS in busy places like the End: HUD panels, name tags and Starfall labels do much less work every frame@@fix",
            "Ghost Whistle, and items worded like it, now show on Ability Cooldowns@@fix"
         )
      ),
      new Changelog.Release(
         "6.9.0",
         "Orion's Starfall and a bigger recipe menu",
         List.of(
            "Orion has its own tab in /z, with a constellation panel, star tags, waypoints and a journal of creatures, loot and runs (/z starfall)@@orion",
            "Star Direction: a movable arrow pointing to your next star@@orion",
            "Health cards for Orion creatures and for Ophion, and spawn and ability banners that clear the moment the boss dies@@orion",
            "Drop alerts and a profit tracker for Orion, and a switch to hide Starfall chat spam@@orion",
            "Recipes show the materials each craft takes and how much you have, counting your inventory, seen storage pages and sacks, with the full breakdown under Base items@@inventory",
            "Pin recipes to see them in your inventory, the auction house and the bazaar, with what you have and still need. Open one from the pin with its arrow@@inventory",
            "A DragSim button opens the item's recipe on the server so you can craft it there@@inventory",
            "Every Ladon rarity is listed, items are ordered from lowest to highest rarity, and holding Shift prices a whole stack@@inventory",
            "Updated recipes for the Orion items, with their own filter (/z recipes orion) and item type filters@@inventory",
            "An Orion tab with roles, goals and Ladon requirement tags, and a ready Ophion setup@@social",
            "/z popups lets you rename, resize or hide the server's big titles@@general",
            "Sack Value has a new sack picker that shows full names, and stays off a sack's recipe page@@general",
            "The active pet panel shows the skin of the pet you clicked when you own two of a kind@@general",
            "Prices far above what an item usually sells for fall back to a safer value, and Ender Dragon pets are priced by rarity@@general",
            "Other players' drop announcements no longer set off your rare drop alert@@general",
            "Server tooltips and slot highlights use the item's real rarity color, including Supreme@@general"
         )
      ),
      new Changelog.Release(
         "6.8.2",
         "Join a dance, smoother emotes and Rift trackers",
         List.of(
            "Look at a dancer and press your emote wheel key (G by default) to join in sync. Hold it elsewhere to open the wheel@@cosmetics/Emotes",
            "Share emotes and Show others turn on by default, including once when you update. Turn either off in the Sharing tab@@cosmetics/Emotes",
            "Audio follows moving players. Fixed missing audio when watching Cry For Me and low pitch on Scenario, True Love and other dances@@cosmetics/Emotes",
            "Loops play without the restart pause. Six Seven repeats right after “highway”@@cosmetics/Emotes",
            "Mystery has smoother arm movements, glowing hand trails, waist and leg rings, and a spiral that bursts into sparks@@cosmetics/Emotes",
            "Endstone Protector and Warden profit trackers now appear in the Rift after a kill or drop@@trackers"
         )
      ),
      new Changelog.Release(
         "6.8.1",
         "Chat trigger fixes",
         List.of(
            "Golden Dragon Math only answers the dragon itself, so players copying its question can't set it off@@combat",
            "Players repeating the game's messages in chat can no longer set off other alerts, timers, solvers or trackers@@combat"
         )
      ),
      new Changelog.Release(
         "6.8.0",
         "Collection Log, Clip That, Kill Effects, Achievements and Emotes",
         List.of(
            "Collection Log: every notable drop, by source, with found/missing/value/newest filters, search, completion bars and item history@@trackers/Collection Log",
            "Dry Streaks: a movable panel showing kills since your last drop, your own average and longest drought, with a toast on a first-ever find@@trackers/Dry Streaks",
            "Your existing drop totals are carried into the Collection Log, marked \"counted before the log\"@@trackers/Collection Log",
            "/z recap summarizes a play session: time played, profit per hour, best drops, kills by boss, fastest kill, closest miss and new Collection Log entries@@trackers/Session Recap",
            "Copy your Session Recap as an image or save it to a file, with your name and coin amounts optional@@trackers/Session Recap",
            "Zenith Clip That instantly saves the last stretch of play as a video when something good happens, or on demand. Off by default@@media/Clip That",
            "Trim, play, multi-select and share clips from the gallery, with your microphone optional and a Discord-sized export@@media/Clip That",
            "Kill Effects: pick a look for your slayer, dragon, mini-boss and regular mob kills from 14 original styles@@cosmetics/Kill Effects",
            "/z achievements: goals across your tracked stats, with secret hints and a point shop for a few cosmetics@@trackers/Achievements",
            "Emotes: hold your emote key, aim at a dance and release to play it, with live sound and a full 3D animation. Turn on Share emotes to let other Zenith users see it@@cosmetics/Emotes",
            "Party Finder: /z party finds, lists and joins parties with other Zenith users@@social",
            "Items missing from the auction house now show their last sold price, or \"0 on auction\" when there's no record at all@@auction",
            "Wither blades are priced from their crafting cost when nobody's selling one@@auction",
            "Large coin amounts over a trillion now show as, for example, 1.2T@@general",
            "Missing Accessories shows your Magical Power, accessory count and multiplier at the top@@inventory",
            "Net worth is more accurate, and NPC prices are learned when you sell. Sharing them with other Zenith users is optional@@auction",
            "Sacks have tabs, style and layout choices, and item highlighting@@storage",
            "A Dragon Info panel shows dragon health and your damage during the fight@@combat",
            "New Glass menu themes, color emojis and draggable scrollbars@@menutheme",
            "Support for the Hoardfall mayor event@@dsgeneral",
            "Set how close a missed roll has to be to count as a close miss@@drops",
            "The dragon timer now holds up after a disconnect@@combat"
         )
      ),
      new Changelog.Release(
         "6.7.0",
         "The Hoard",
         List.of(
            "DragSim has a Gambler profile, and Zenith draws all of it: the slot machine, eleven scratch tickets, five side tables, the Coin Shop, the Dark Auction and ten vaults. Make one in /profiles.",
            "You start with nothing, you owe a dragon money, and it goes on for about a hundred hours. It costs nothing, and nothing goes in or comes out."
         )
      ),
      new Changelog.Release(
         "6.6.1",
         "Fresh menus, accessories and Dopamine",
         List.of(
            "Friends list has refreshed List, Grid and Side Panel layouts, frosted glass and custom gradient colors.@@social",
            "Zenith Friends chat adds smoother animations, an emoji picker, emoji shortcuts, reactions and message copying.@@social",
            "Every incoming Zenith Friends message gets its own notification and sound, and long text wraps cleanly.@@social",
            "Status and Profile Viewer have new layouts and appearance settings. Open a profile with /zv <player>.@@social",
            "Screenshot Gallery has a simpler viewer and settings for images per row, spacing, thumbnails and captions.@@general",
            "The /gradient editor has hex colors, static and animated previews, five saved gradients and your current server colors.@@general",
            "You can turn off your shared rainbow name from Cosmetics.@@cosmetics",
            "Missing Accessories has clearer filters, resizable layouts, prices, sources, recipes and Auction House search.@@inventory",
            "Accessory Bag highlights and counts recombobulated and Magic Find enriched accessories, including Divine enrichments.@@inventory",
            "Inventory Buttons has a live inventory preview, usable empty slots, drag-to-move controls and more presets.@@inventory",
            "Loot & Drops settings can be exported and imported as one shareable setup.@@drops",
            "Nihil drops now appear in drop alerts, Drop Gamble and profit tracking.@@drops",
            "Profile Viewer shows improved item icons, skulls and dyed armor.@@social",
            "Health and Mana Bars have a new style and color-matched animated gain and loss numbers.@@appearance",
            "Animated Inventory adds dim and frosted glass controls. Menu tooltips match the menu theme.@@inventory",
            "Hide Players at Spawn can hide the Hub crowd and name tags to help FPS.@@vgeneral",
            "Animated RGB Filter adds adjustable color, speed and bass response across the screen.@@vgeneral",
            "Dopamine adds separate saved Regular and Max mixes for boxes, effects, bass and audio.@@general",
            "Max Dopamine starts with 128 rainbow boxes, trails, sparks, edge waves, shuffled sounds and layered bass.@@general",
            "Dopamine adds 25 sound choices and an original sub-bass hit, with a live bass meter and sensitivity controls.@@general",
            "Fixed: drop text no longer reveals a selected Drop Gamble result before its animation.@@drops",
            "Fixed: the /gradient editor no longer closes when the server menu opens.@@general",
            "Fixed: drill cooldown tracks more Mining Speed Boost and active ability messages.@@mining",
            "Fixed: inventory buttons stay behind item tooltips.@@inventory",
            "Fixed: upgraded item prices are folded until you hold the configurable Show upgrades key.@@items",
            "Fixed: recombobulated items are labeled more clearly in designed tooltips.@@items"
         )
      ),
      new Changelog.Release(
         "6.6.0",
         "DragSim data, drops and customization",
         List.of(
            "DragSim data supplies drops, kills, sacks, slayers, areas, Advent and dungeon updates when /zenith on is enabled.@@general",
            "Profit trackers use server drop data, so bought, traded and crafted items do not count as boss drops.@@trackers",
            "Drop Gamble adds configurable animations for selected drops and bosses.@@gamble",
            "Orion Star Waypoints and Orion Profit track fallen stars and their rewards.@@mining/Orion Star Waypoints",
            "Dungeon Score, improved Dungeon Map indicators and Blaze Puzzle guidance.@@dungeons",
            "Sack Value and improved prices for cosmetics and applied skins.@@inventory",
            "Loot & Drops puts per-item chat, debug, alert and Gamble choices on one page.@@drops",
            "Inventory Buttons adds commands with item icons beside your inventory.@@inventory",
            "Twelve downloadable animated inventory designs by Seolwoni.@@inventory",
            "Animated resource pack textures and an option to keep your own HUD textures.@@appearance",
            "Polaris branding and cape, redesigned badges, and Staff and Owner badge choices.@@cosmetics",
            "Staff badges appear before ranks in chat.@@cosmetics",
            "Redesigned particle cosmetics and an interactive preview.@@cosmetics",
            "Favorites lets you pin frequently used settings.@@general",
            "Fixed: hidden debug rolls follow Loot & Drops choices during Drop Gamble.@@drops",
            "Fixed: debug messages for drops without a Gamble animation appear with the popup.@@drops",
            "Fixed: the server popup appears when Zenith does not show one.@@drops",
            "Fixed: Necron's Aegis no longer triggers the Necron's Handle scene.@@drops",
            "Fixed: profit trackers no longer count unrelated inventory changes as boss drops.@@trackers",
            "Fixed: Stack Messages no longer slows down with a long chat history.@@chattools/Stack Messages",
            "Fixed: Dragon Timer switches to the egg respawn after a dragon dies.@@combat/Dragon Timer",
            "Fixed: capes hide when wings are equipped.@@cosmetics",
            "Fixed: custom HUD textures remain visible over DragSim's resource pack.@@appearance"
         )
      ),
      new Changelog.Release(
         "6.5.0",
         "DragSim data, Orion, dungeon score and drop gambling",
         List.of(
            "Zenith now reads DragSim's own data. It types /zenith on when you join dragsim.co or any of its addresses, and /zenith off keeps it off until you turn it on again.@@trackers",
            "Profit trackers count only what a boss dropped. Items you trade, buy, craft or take from a sack no longer count. Old all-time totals keep what they already had: reset a tracker to clear it.@@trackers",
            "Fixed: Stack Messages slowed the game down more the longer you played, worst with mods that keep a long chat history.@@chattools/Stack Messages",
            "Golden Egg and Frozen Core start their drop scene the moment they are on the ground or your RNG meter gives them, and nothing on screen says which one it is until the scene does.@@drops/Drop scenes",
            "Drop Gamble: opening a Wormhole Core spins a prize wheel. Bosses can spin too: pick a wheel, reel, slots or cards for each on its page or with /z gamble; every boss starts off. Hold Backspace to skip.@@gamble",
            "The Warden Heart has a new drop scene: a stone heart that cracks open beat by beat.@@drops",
            "Orion Star Waypoints: a mark, a line and a path to your next fallen star.@@mining/Orion Star Waypoints",
            "Orion Profit: stars cracked, monsters slain, drops and profit.@@trackers/Orion Profit",
            "The Disturbed has its own slime boss bar that follows every phase. Like the dragon bars, it needs the Top Bar on.@@appearance",
            "Dungeon Score: a panel with your score and the rooms left, a message at 300 score, and a switch to send it to party chat.@@dungeons/Dungeon Score",
            "Dungeon Map: a cleared room's tick is green.@@dungeons/Dungeon Map",
            "Puzzle Solvers shows which blaze to hit next.@@dungeons/Puzzle Solvers",
            "Sack Value: beside your sacks, what everything in them sells for to an NPC, on the Bazaar or in the Auction House.@@inventory/Sack Value",
            "Item Prices and networth use real sales for skins, dyes, runes and pet skins, also when they are applied to an item.@@items/Item Prices",
            "Your Discord activity shows your AFK credits and time while you are AFK.@@general",
            "Fixed: Dragon Timer kept counting a dead dragon instead of the egg's respawn.@@combat/Dragon Timer",
            "Fixed: away from dragsim.co, the game got slower the longer you played with \"Only on DragSim\" on.",
            "Fixed: the Endstone Protector alert and some help lines ran off a small window.",
            "Removed Auto GG and its celebrations."
         )
      ),
      new Changelog.Release(
         "6.4.0",
         "New drop scenes, gold prices and faster friends chat",
         List.of(
            "Golden Egg, Necron's Handle and Phoenix have new drop scenes and sound effects.@@drops",
            "Show price controls the glowing gold price in both alerts and scenes. Both alert styles now match the scene price size and position, with a clearer B for billions.@@drops",
            "Open Zenith friends with /zf or /z friends. This update turns on Zenith friends and the /f list menu once. You can switch either off in Social.@@social",
            "Sent messages appear immediately in friends chat. The chat and add-friend fields support selection and clipboard shortcuts.@@social"
         )
      ),
      new Changelog.Release(
         "6.3.0",
         "Hand scaling, chat fixes and profit trackers",
         List.of(
            "Model & Hand Scaling adds separate controls for each hand and held item, an Advanced tab, and saved presets. Small Items moves both items farther out. Extended Hands shows the arms while holding items.@@vgeneral",
            "Use Punchy hands uses the hands and animations from your installed copy of Punchy. Credit to Punchy Guys Studios and the Punchy! contributors.@@vgeneral",
            "Finish swing before restarting lets a slowed swing complete when you click again. F5 Crosshair has separate switches for front and rear views.@@vgeneral",
            "Hide Useless Drops, Close Misses Only, and Item Debug Messages have per-item show, hide, and default choices. Close Misses accepts decimal thresholds. Item Debug Messages can filter mob rolls while keeping actual drop announcements visible.@@hidedrops",
            "Drop Alerts has a Show price option. Profit trackers autosave and can show kills, fights, or cache opens per hour.@@trackers",
            "Item Prices shows base item values and falls back to raw crafting estimates when market data is unavailable. Ironman Pricing uses raw ingredients and NPC prices.@@items",
            "Stack Messages combines repeats across intervening chat within a configurable window, including with Chat Patches installed.@@chattools/Stack Messages",
            "Loot Debug filters recognize custom layouts, odds shown on hover, and multi-line presets, including Watcher messages. Hide Useless Drops filters individual Disturbed rewards while leaving server drop sounds alone.@@hidedrops",
            "Anti Rift restores normal mob sizes and names. Nametag Pop-out keeps labels readable around mobs and slime. The Protector waypoint works in the Rift, and Disturbed Profit appears during the fight.@@combat",
            "Shiny End Node outlines disappear as soon as the mined block turns to bedrock. Pet selectors use level-one names and list the correct drop sources.@@combat",
            "Dragon Profit counts Golden Dragon rewards and Golden Eye costs. Cache Profit subtracts the cost of Crypt Caches and Porier’s Presents.@@trackers",
            "Removed the Wynntils and Dryo health and mana bar styles.@@appearance"
         )
      ),
      new Changelog.Release(
         "6.2.0",
         "Recipes, voidbound slayers and sounds",
         List.of(
            "Recipe viewer: see how any item is made and what it goes into. Press R or U over an item, or open /z recipes for every item in tabs (Weapons, Armor, Tools, Fishing, Mining, Accessories, Pets, Dungeons, Materials, Slayer and Other) with a search box and Slayer folds@@recipes",
            "Recipe lore keeps its colors, rarity pills and stat icons@@recipes",
            "Voidbound Slayer (renamed from Slayer Boss): a health panel and bar for your own boss only, Nihil phase tips, and an outline and line to your boss and its mini bosses, in a color you pick. Walls hide them@@slayers",
            "Mini bosses (Abyssal Reflection, Wraith and Harbinger): their health takes the boss bar's place while they're alive@@slayers",
            "Crypt Zombie Glow: outlines zombies in the Crypts in a color you pick@@slayers",
            "Dragon Profit: your dragon kills, their drops and the profit after your Summoning Eyes, by session and all time@@trackers",
            "Drop sections and profit panels rebuilt from the bestiary, with folding sections@@drops",
            "Enderman slayer profit and the zealot tracker work in the Rift@@trackers",
            "Getting a Summoning Eye no longer resets your zealot count since a special drop@@trackers",
            "Anti Rift keeps working after you leave the Rift area, and Rift zealots count correctly@@combat",
            "Advent calendar: quest checks, and an \"All quests completed for now!\" line when you're done",
            "Dragon boss bars in themed styles. Bar styles by Dryo (Dryo Colors), Wynntils and Skysoft@@appearance",
            "F5 Crosshair: a crosshair in third person, defaulting to the game's own, with presets or your own color, size and gap@@appearance",
            "HUD opacity: hold Ctrl and scroll over a panel in Edit HUD to fade just its background; the text stays solid@@appearance",
            "Anvil Sound: mute the anvil sound the server plays or swap it for another, at a volume you pick@@sounds",
            "Item Customizer: the customize key can be changed, and leather armor keeps its dye color@@items/Item Customizer",
            "Screenshots copy to the clipboard without running PowerShell",
            "Fixed: Rift mobs with upside-down names being misread by the trackers",
            "Fixed: a crash when opening the Drop Prices settings while prices were still loading",
            "Thank you ImFear for the Endsight recipe lists, and Dryo, Wynntils and Skysoft for their bar styles"
         )
      ),
      new Changelog.Release(
         "6.1.0",
         "Bars, bosses and friends",
         List.of(
            "Health and mana bars in the style of APEC Mod or Zenith, with exact numbers; extra health is added to the number and turns it gold@@appearance",
            "Mana used and health lost beside your bars@@appearance",
            "Top and bottom bars: drag pieces on, off and into any order, or bin the ones you don't want@@appearance",
            "HUD editor: move several things at once, better snapping, names on hover, a grid you can switch off, and /z gui opens it",
            "New panels: FPS, TPS, Magic Find, skill XP and the slayer boss@@appearance",
            "Endstone Protector tracker, spawn alert and waypoint, plus Protector and Warden profit panels@@combat",
            "Boss kill times in chat@@slayers",
            "Drop Alerts: click a drop to always or never alert for it, grouped by boss and mob@@drops",
            "Set your own drop prices for the profit panels@@trackers",
            "Fixed: Mythic pets showing as Legendary, and floating mobs and hidden name tags in the Rift",
            "Screenshot gallery, with new screenshots copied to your clipboard",
            "Zenith Friends: send pictures, faster messages, unread counts, a pause menu button, new pop-ups with your pick of corner and sound, and custom and frosted themes@@social",
            "The DragSim menu is reorganized: Slayers, End & Rift, Drop Alerts and Hide Drops have their own places@@dsgeneral",
            "Key combos like Alt+W, middle-click to reset a setting, and a full color picker",
            "The search box takes arrow keys, Ctrl+A, copy and paste",
            "Your name is no longer colored inside links",
            "Optional automatic updates, off by default@@general"
         )
      ),
      new Changelog.Release(
         "6.0.1",
         "Profiles, drops and sounds",
         List.of(
            "/zp opens a player's profile. Turn the /zp command off and /z with a name opens it instead; names you've looked up are suggested next time",
            "Dragsim Utils import: /z importdrops brings your slayer, boss and cache totals into Zenith, and /z drops shows them",
            "Hide Useless Drops: Most Wanted rolls and cache rolls can be hidden too",
            "Drop Alerts: a Most Wanted drop you keep gets a pop-up like any other drop",
            "Every sound option plays its sound when you switch to it",
            "Search: Shift + click a result to jump to its setting, and a × clears the box",
            "Item Customizer: the enchantment outline stays on items you've customized",
            "Top Bar: the carrot timer stays up in the dungeon hub and in dungeons, and the pet line follows Active Pet's level color and RGB options",
            "Slayer Profit: a Hide in the hub option",
            "Frozen Core scene: the Wise Dragon armor",
            "Music: Japanese and other non-English song titles show correctly"
         )
      ),
      new Changelog.Release(
         "6.0.0",
         "The big one",
         List.of(
            "New End and Slayers page: Voidgloom helper, faded summons, dragon timer, placed eye protection, golden dragon math, shiny End node highlight, and timers for the Disturbed and Goop Bait@@combat",
            "Nametag Pop-out: name tags covered by a mob show in front of it@@combat",
            "Wardrobe Keys: number keys pick wardrobe slots, and early picks wait out the opening delay",
            "Item Customizer: the game's default weapons and tools, unchanged by server resource packs",
            "Storage: a Deposit matching button",
            "Hide Useless Drops: roll lines can be hidden, and every slayer and boss has its own list",
            "Missing Accessories: drag the panel where you like, and recipes show item pictures",
            "Lunar Cloaks: a Lunar logo filter",
            "A Close game button on the pause menu",
            "Top Bar: the scoreboard as a bar along the top of your screen, with dragon boss bars in the dragon's color. Made by Madison",
            "Slayer spawn marker: an alert when your boss starts spawning, and a marker where it will appear",
            "Auction price helper: copies an undercut of the lowest BIN and types it on the price sign",
            "Profit trackers count drops that go straight to sacks",
            "Only on DragSim: features switch off on other servers",
            "Thank you ImFear for the Endsight features",
            "Void Fragments always get the drop pop-up",
            "Accessory recipes show each ingredient's name and where it drops",
            "Item prices on a stack say to hold Shift for the whole amount",
            "Advent: each present shows when its gift is due, and can be sorted soonest first",
            "Dragon alerts for fireballs and the Golden Dragon's \"don't move\"@@combat",
            "Auto Slayer Quest Swap: press a new quest while one is active and the old one is cancelled for you@@combat",
            "Hide Useless Drops: switch off the drop messages you don't want in chat@@chattools",
            "Separate, foldable chat spam switches for Voidgloom and Revenant, and more of the Disturbed's lines hidden@@chattools",
            "Dungeons: blood room countdown with a prediction of where each mob will be in the air, Livid highlight that hides the fakes, and locked door boxes@@dungeons",
            "Mining: drill fuel and ability status, Quick Forge for your recent forge items, and Mining Spread highlighting@@mining",
            "New Inventory page: slot locking and binds, armor swap guard, glass inventory, and a Missing Accessories tab in /acc with recipes@@inventory",
            "Manage Auctions shows what you have sold and what you would make if everything sold@@auction",
            "New World and Camera page: no front view, camera through walls, a longer third-person camera, Etherwarp outline with RGB, block swaps per area, no explosion clouds, and ability cooldowns@@world",
            "No Fog for the Rift@@rift",
            "Capes move like cloth: a slight sway when you stand, lifting and rippling as you walk, faster when you sprint@@capes",
            "Over 2,000 Lunar cloaks, many of them animated: each downloads when first seen, kept up to a limit you set, with a button to clear them@@lunarcapes",
            "Star capes to keep them in a new Favorite Capes tab@@favcapes",
            "Pets are gone: the Pets tab, head pets and the floating pet",
            "The Akali and Elysia theme videos are far sharper and smoother, with a brightness setting@@menutheme",
            "Frosted glass menu: see-through, blurred panels that work with every theme@@menutheme",
            "Drop Alerts can also alert for any drop worth more than an amount you pick@@drops",
            "Hide ability messages and no-mana messages from chat@@chattools",
            "The cape preview is now a tab that slides out beside the menu, so you can browse capes while seeing them on you@@capes",
            "Top Bar shows your gems beside your purse",
            "Every keybind can be a mouse button, side buttons too",
            "Menu text boxes take arrow keys, Home, End and Delete, and a click puts the caret where you want it@@vgeneral",
            "Scythe effects: hide any particle or entity you list, like a rune's flames. /z effects lists the ones near you@@vgeneral",
            "Advent: finished or expired presents leave the overlay"
         )
      ),
      new Changelog.Release("5.5.2", "RGB name fix", List.of("RGB Everything now colors names whose gradient passes through black@@appearance")),
      new Changelog.Release("5.5.1", "Glint crash fix", List.of("Fixed a crash when turning the glint color off@@appearance")),
      new Changelog.Release(
         "5.5.0",
         "Profit trackers, auction search and a cleaner HUD",
         List.of(
            "New Trackers page: Zealot, Slayer, Cache and Disturbed profit, each with drops priced, per hour, text or item icons, your own colors or RGB, and only shown while you're doing it@@trackers",
            "Pick which drops each tracker counts, ordered from common to rare. Slayer switches and totals are separate for each slayer@@trackers/Slayer Profit",
            "Slayer Profit knows a quest is active from the scoreboard and takes your loan talisman off the quest cost@@trackers/Slayer Profit",
            "Active Pet panel: your pet's head, skin, level and name@@trackers/Active Pet",
            "Auction house search: your recent searches beside the menu and a search box with item names in place of the sign@@utilities/Auction Search",
            "Signs: Enter finishes them and the up and down arrows change lines@@utilities/Enter Finishes Signs",
            "Item prices now show the lowest BIN when one is listed@@items/Item Prices",
            "Items you haven't seen yet now have their real icons",
            "Restyled HUD: a plain see-through box with smooth curved corners and text shadow. Set each element's box, color, opacity and text, and only switched-on ones show in the editor@@appearance/HUD boxes and colors",
            "Storage: picking a page opens it directly, and Check all pages works with DragSim's Remember Menu Pages on or off@@storage/Storage",
            "Gradient names flow smoothly, with rank and name as one",
            "Endstone Protector: the alert sounds once, only when it actually spawns",
            "Fixed stutters when opening and closing menus",
            "Fixed frozen scythe particles sometimes showing while you move"
         )
      ),
      new Changelog.Release(
         "5.4.0",
         "Protector alert, rainbow item names and a tidier menu",
         List.of(
            "Endstone Protector: an alert when it spawns, and a waypoint on it with the distance@@utilities/Protector Tracker",
            "What's New: click a line to jump straight to that feature@@whatsnew",
            "Tidier menu: scythe effects are under Visuals, pet keybinds under Commands, the return portal waypoint under Mining, the protector tracker under Utilities and the item customizer under Items & Damage",
            "Rainbow item names: a rainbow box in the Rename tab, with a speed slider@@items/Item Customizer",
            "Discord activity: set the game title, show that you're using Zenith with its logo, and add a button to the Zenith Discord@@vgeneral/Discord",
            "Your own particle cosmetics no longer show in first person@@particles",
            "Fixed the storage check and the All pages button now that opening storage goes straight to the last page@@storage/Storage",
            "Storage pages swap more smoothly@@storage/Storage"
         )
      ),
      new Changelog.Release(
         "5.3.0",
         "Particle cosmetics, statuses and the wormhole map",
         List.of(
            "Particle cosmetics: 22 free effects for your head, back and body, in your own colors. Other Zenith users see them too@@particles",
            "Status: a line of text above your head for other Zenith users, with ready-made ones showing live values like purse, gems and held item, or your own@@status",
            "Discord activity: choose its lines, pictures, timer and link buttons@@vgeneral/Discord",
            "Wormhole map: press M for a fullscreen map with layers and flags, get a pop-up when a wormhole opens, and it now hides once you leave@@mining/Wormhole Map",
            "Item customizer: rename items with color codes and symbols, and any skull can wear any head skin@@items/Item Customizer",
            "RGB Everything: now covers chat names, ranks and guild tags in the tab list, keeps the selected command suggestion visible, and can leave item tooltips alone@@vgeneral/RGB Everything",
            "Hide scythe effects now hides only the scythe particles, so boss effects stay visible@@vgeneral/Scythe effects",
            "Smoother menus, the storage overlay especially@@storage/Storage",
            "Fixed the storage check stopping after a couple of pages@@storage/Storage",
            "Fixed features that find mobs by name tag after the name tags changed, including rift mobs with no tag",
            "Fewer requests to the Zenith server, with capes, particles and statuses showing sooner"
         )
      ),
      new Changelog.Release(
         "5.2.1",
         "Item prices and customizer fixes",
         List.of(
            "Fixed item prices not showing under the lore of your items@@items/Item Prices",
            "Item customizer: a look now goes only on the item you pick, not every item of the same kind@@items/Item Customizer"
         )
      ),
      new Changelog.Release(
         "5.2.0",
         "Puzzle solvers, chat tabs, the rift and item customizer",
         List.of(
            "Puzzle solvers: Tic Tac Toe (your best move every turn, through to the tie), Three Weirdos, Quiz, Creeper Beams, Ice Fill and Ice Path@@dungeons/Puzzle Solvers",
            "Chat tabs: All, Global, Party, Guild, Instance and DM tabs over the chat. Typing in a tab sends to it (off by default)@@chattools/Chat Tabs",
            "Chat windows: up to three extra chat boxes with your own filters, anywhere on screen (off by default)@@chattools/Chat Windows",
            "Wormhole map: a trail of where you've walked and a layered map of what you've seen@@mining/Wormhole Map",
            "New Rift page: rift mobs stay their normal size, a movable rift timer and a Phoenix alert@@rift",
            "Item customizer: skins and dyes for your items that only you see, including DragSim's. Hover an item and press C, or use /z customize@@items/Item Customizer",
            "Slayer profit tracker: bosses, drops, quest costs and profit per hour@@items/Slayer Profit",
            "Protector tracker: the Endstone Protector's stage and the kills left until it spawns@@utilities/Protector Tracker",
            "RGB Everything: animated rainbow text, part by part (off by default)@@vgeneral/RGB Everything",
            "HUD: themes for the panels, and snapping while you move them in the editor@@appearance/HUD",
            "Array list: the picker is sorted into groups, and the new features can show in it@@arraylist",
            "Media player: more corner styles, a volume bar, and a missing cover is looked up on YouTube or Apple's music search@@media",
            "Each top-of-screen pop-up now has its own switch@@vgeneral/Top pop-ups",
            "A setting for how often the ping and TPS numbers update",
            "Advent quests now celebrate the moment they're done",
            "Fixed a crash when opening /f list, covers that wouldn't load, and learned item looks failing to load"
         )
      ),
      new Changelog.Release(
         "5.1.0",
         "Item prices",
         List.of(
            "Item prices: what an item is worth is now shown under its lore, from real auction sales or the bazaar. Hold Shift for the whole stack@@items/Item Prices",
            "Upgraded items list each upgrade's cost and a total: recombobulator, potato books, The Art of War, reforge stone, stars (Ritual Residue) and Dungeon Star@@items/Item Prices"
         )
      ),
      new Changelog.Release(
         "5.0.0",
         "Chat tools, mining waypoints and core drop scenes",
         List.of(
            "Drop scenes: new full-screen scenes for Frozen Core and Warden Core drops. Credit for both scenes goes to imfear (Endsight dev)@@drops/Drop scenes",
            "Copy chat: with chat open, right-click a message to copy it@@chattools/Copy Chat",
            "Name mention alert: a sound, an alert and your name in gold when someone says it in chat@@chattools/Name Mention Alert",
            "Private message alert: a sound and an alert when someone messages you@@chattools/Private Message Alert",
            "Stack messages: a repeated message becomes one line with a count@@chattools/Stack Messages",
            "Hide boss spam: quiets the Goop boss's dialogue and warnings@@chattools/Hide Boss Spam",
            "New Mining page: waypoints for corpses and the wormhole core once you have seen them@@mining",
            "Media player: long song titles and artists now scroll@@media",
            "Array list: many more features can show in it, including all the new ones@@arraylist"
         )
      ),
      new Changelog.Release("4.4.9", "Small fixes", List.of("Small fixes")),
      new Changelog.Release(
         "4.4.8",
         "Key beam",
         List.of(
            "Key Alerts: a tall beam of light now rises above a dropped Wither or Blood Key, like a beacon, so it's easy to spot. Turn it off with Key beam, or have it show only in the room the key is in with Beam through walls"
         )
      ),
      new Changelog.Release(
         "4.4.7",
         "Room Glow and fairy door fixes",
         List.of(
            "Room Glow: tall mobs like Endermen now glow when they're starred (their name tag floats too high above them to be matched before)",
            "Dungeon map: an opened fairy room keeps only the pink door you came in by; the way on shows as a wither door, and Room Trails stops pointing at a second fairy room"
         )
      ),
      new Changelog.Release("4.4.6", "Small fixes", List.of("Small fixes")),
      new Changelog.Release("4.4.5", "Small fixes", List.of("Small fixes")),
      new Changelog.Release("4.4.4", "Crash fix", List.of("Fixed a crash on startup in 4.4.3")),
      new Changelog.Release("4.4.3", "Small fixes", List.of("Small fixes")),
      new Changelog.Release(
         "4.4.2",
         "Glint color, brightness and speed",
         List.of(
            "Enchantment glint (Visuals → General): color the shine on enchanted items, or have it match your enchantment outline (rainbow too), and set how bright it is and how fast it sweeps. It's softer by default, so the outline shows",
            "Enchantment outlines: turning Rainbow off now really goes back to your chosen color",
            "/z glint: items you gave a glint always get their outline, even with Only on gear on"
         )
      ),
      new Changelog.Release(
         "4.4.1",
         "Outline options, /z glint and faster storage checks",
         List.of(
            "Enchantment outlines: a new Only on gear setting outlines just weapons, bows, drills and armor",
            "/z glint: makes the item in your hand shine (and get its outline) when the server sends it without a glint; run it again to take it off, or /z glint clear for all",
            "Enchantment outlines: the rainbow now flows around the outline instead of the whole outline changing color at once",
            "Storage: checking every page is much faster: it opens page 1 and clicks each page's own Next page arrow until the last one",
            "Storage: only the pages your current profile has are shown; pages remembered from another profile and locked pages are hidden"
         )
      ),
      new Changelog.Release(
         "4.4.0",
         "Enchantment outlines and your own dev hour",
         List.of(
            "Enchantment outlines (Visuals → General): with a pack that has them, like the Nebula packs, enchanted items get an outline in the color you pick or a rainbow. \"Shine counts as enchanted\" also outlines items that only shine, like most SkyBlock items",
            "Pirate token: your own dev hour. Boost your own chance (2x up to 10,000x) on the Jokes page; finds with a boost on are just for fun and don't unlock the pirate collectibles or count on the leaderboard",
            "Storage: checking every page is much faster, with a Time on each page slider, and it checks again after you switch profile with the Switch to Profile button"
         )
      ),
      new Changelog.Release(
         "4.3.9",
         "Storage checks every page",
         List.of(
            "Storage: Zenith can check every page for you. When Storage opens, it opens your ender chest and each page in turn, then brings you back with every card up to date, so pages are never empty after switching profiles. Choose Off, First open (after joining or switching profile) or Every open; Esc stops it (Storage → Check every page)",
            "Storage: a Check all pages button next to Vanilla view, to check every page whenever you like"
         )
      ),
      new Changelog.Release(
         "4.3.8",
         "Dev hour removed",
         List.of(
            "Dev hour has been removed. The pirate token is a steady 1 in 137,500 again",
            "Your cape and head pet are only sent to Zenith's server when you change them, not every time you join",
            "The AFK banner now sits at the very top of the screen"
         )
      ),
      new Changelog.Release(
         "4.3.7",
         "AFK banner",
         List.of(
            "AFK Mode: a banner you can't miss while it's on, at the top of the screen and over the /afk menu, with how long you've been AFK and softly glowing screen edges"
         )
      ),
      new Changelog.Release(
         "4.3.6",
         "Dungeon map ticks",
         List.of(
            "Dungeon Map: a room ticks off the moment its starred mobs are all dead, without waiting for the server's map",
            "Dungeon Map: a finished puzzle shows its tick in place of its name",
            "Dungeon Map: ticks on L-shaped rooms now sit on the room instead of in the gap of its corner"
         )
      ),
      new Changelog.Release("4.3.5", "Dungeon map fixes", List.of("Dungeon Map: small fixes")),
      new Changelog.Release(
         "4.3.4",
         "Dungeon map colors",
         List.of("Dungeon Map: an unopened room takes the color of the door leading into it, so the fairy room shows pink before anyone opens it")
      ),
      new Changelog.Release("4.3.3", "Dungeon map fixes", List.of("Dungeon Map: more fixes to how the map reads the dungeon")),
      new Changelog.Release("4.3.2", "Dungeon map improvements", List.of("Dungeon Map: behind-the-scenes improvements to how the map reads the dungeon")),
      new Changelog.Release(
         "4.3.1",
         "Terminal sounds and Spotify covers",
         List.of(
            "Terminal sounds: a sound the instant each click counts (Pling, Orb, Click, Hat, Chime, Bell or Meow), with an optional rising pitch, a low note for a stopped wrong click, a finished sound and a volume slider. They play in the terminal simulator too (Dungeons → Terminal Solvers)",
            "Media player: Spotify covers now show (Spotify gives its cover in a way the old reader couldn't take), and when an app won't share a cover at all, Zenith finds the song's cover online by its title and artist"
         )
      ),
      new Changelog.Release(
         "4.3.0",
         "Dungeon map, terminals and a tidier menu",
         List.of(
            "Dungeon Map: the dungeon map on your HUD, drawn clean with room colors, doors, ticks, puzzle names and everyone's head. Your own marker follows you every frame instead of waiting on the map (Dungeons, move it in Edit HUD)",
            "Terminal Solvers: shows what to click in every Floor 7 terminal and stops wrong clicks. The Nether Star can now be clicked for \"What starts with: N\"",
            "Custom terminal menu: terminals drawn as Zenith's own bigger, cleaner menu with numbered colored squares, sized how you like. Hold your drop key (Q) and sweep the mouse over it to click fast",
            "Terminal simulator: practice every terminal anywhere with a ping you pick, with the solvers and blocking working just like in a dungeon (Dungeons → Terminal Solvers → Open)",
            "Device solvers: Simon Says, Lights and Arrow Align show the right clicks and can block wrong ones, plus highlights for terminals still to do",
            "Room Glow: only the starred mobs you need to kill glow, and only in the room you're in",
            "Freelook: hold Left Alt to look all around yourself without turning, while you keep walking the way you were facing (Visuals → Display)",
            "Every menu section is now folded to just its name (hover for what's inside, click to open), so pages are far shorter. Mode switches like Hide armor can be starred too",
            "Search ignores spaces and forgives a typo (\"autoclicker\" finds Auto clicker), pages whose name matches come first, and every matched feature has a ▸ that opens all of its settings",
            "Menu regrouped: Items & Damage moved to DragSim, Pets to Cosmetics, AFK Mode and Utilities to General, and a new Visuals → General page holds Hide armor and Discord activity",
            "Media player: album covers now load from Spotify, browsers and websites (WebP covers included)",
            "Pet keybinds: a key that summons a pet from /pet, so J can summon the pet in slot 4. It opens the menu, clicks the pet (across pages) and closes it (DragSim → Utilities)",
            "Hide Frozen and Glacial Scythe effects: the ice trail and sounds from anyone's scythe, with an option to show the beam as one thin line instead",
            "/z effects: lists the particles and sounds near you for 5 seconds, each with a Hide button",
            "New Sounds page under General: the wither spawn sound, Meow mode, and Dopamine and Meowmere mode all live there now",
            "New drop scenes for Warden Heart (the Atoned Horror's heart: a heartbeat, cracks and a TNT blast) and Judgement Core (enderman eyes in the dark, then it teleports in)",
            "Drop scenes now play even with the server's pop-up set to Keep, and stop the server's pop-up for that drop, so nothing shows the item before the scene does",
            "Chat filter: a new \"Never hide players' messages\" option (on by default), so a player who mentions a phrase you filter still shows; only the server's own lines get hidden",
            "Advent Calendar: a present you've already opened no longer shows on the overlay, and the server's \"Advent quest complete\" message always finishes the quest with its pop-up and confetti, even if Zenith's count was behind. Slayer boss quests now count each \"NICE! SLAYER BOSS SLAIN!\""
         )
      ),
      new Changelog.Release(
         "4.2.0",
         "Name tags and badges",
         List.of(
            "Own name tag: see your name tag over your head in third person, rank, colors, rainbow or gold name and all (Visuals → Name Tags)",
            "Zenith badges: a badge before the names of everyone playing with Zenith, in the tab list and over their heads. Pick from nine (Zenith, Gold Star, Crown, Heart, Diamond, Flame, Moon, Bolt, Shield) in Visuals → Name Tags, plus a gold Pirate badge for pirate token finders",
            "Profile viewer: Gelatinous Membrane now counts at its NPC price, and Hyperions at about 130b, so networths aren't thrown off"
         )
      ),
      new Changelog.Release(
         "4.1.0",
         "Networth and item values",
         List.of(
            "Profile viewer: the networth is back, as dragsim.co values it (hover it for the most valuable items), and hovering an item shows what it's worth",
            "Commands from other mods that don't fit what you typed now go to the server instead of showing \"Incorrect argument\""
         )
      ),
      new Changelog.Release(
         "4.0.0",
         "Command fixes, profile viewer, leaderboard",
         List.of(
            "Client commands that the server also has now reach the server: typing one Zenith can't parse sends it on instead of showing an error",
            "Commands are remembered per lobby, so ones a lobby leaves out of its list (like in the hub) still autocomplete there",
            "Profile viewer: /z <player> opens their DragSim profile in a menu styled like the Zenith menu. Change its background (menu, full black or any color), opacity and bar color in Utilities → Profile viewer; bars turn rainbow when maxed",
            "/z leaderboard: who has found the pirate token, and how many times",
            "Clearer descriptions for Drop Alerts, Room Trails and Key Alerts settings, and American spelling throughout"
         )
      ),
      new Changelog.Release(
         "3.6.1",
         "Fixes",
         List.of(
            "Discord activity now shows as Discord's own Minecraft game, with its icon, instead of an app that was only named Minecraft",
            "Every command Zenith sends by itself is now written to the game log (Prism's log window) with the feature that sent it, to track down Unknown command messages",
            "New mod description in launchers: Every QOL feature you could ever want, and more."
         )
      ),
      new Changelog.Release(
         "3.6.0",
         "AFK mode, waypoints, auto reconnect",
         List.of(
            "Waypoints you keep: /z waypoint <name> saves one where you stand and it stays until you remove it (/z waypoint remove <name>, /z waypoints to list, /z waypoints clear)",
            "Auto waypoint for Return Portal (Wormholes) (DragSim → Utilities): marks the wormholes' return portal as soon as its label is in sight",
            "AFK Mode, a new DragSim tab: one button (or a key, or /z afk) runs /afk and keeps the AFK menu open, reopening it whenever the server closes it and heading to the hub first if needed. The auto clicker, auto fire sale and advent check pause while it's on. Close the menu yourself to stop",
            "Auto reconnect: rejoins after a disconnect with a countdown and a cancel button, can keep trying until it works, and runs /afk again if you were AFK"
         )
      ),
      new Changelog.Release(
         "3.5.0",
         "Wither spawn sound, bold crosshair",
         List.of(
            "Wither spawn sound (Visuals → Display): swap the wither's roar for a bell, chime, amethyst, level up, beacon, pling, harp, meow or silence, with a volume slider. Changing it plays a preview",
            "See-through window: a Bold crosshair option, a thick white crosshair with a dark edge that's easy to spot while the window is faded"
         )
      ),
      new Changelog.Release(
         "3.4.1",
         "Fixes",
         List.of(
            "Christmas theme: the big tree is drawn in full again (half of it was missing)",
            "Media player: album covers no longer fail with \"does not contain a method named 'Dispose'\" on Windows"
         )
      ),
      new Changelog.Release(
         "3.4.0",
         "Theme overhaul, Elysia",
         List.of(
            "Every theme redrawn as a detailed animated scene, and no more big glowing circles. Default is a plain color now",
            "Sakura: a blossoming branch from the top right at dusk, a pagoda in the mist and petals falling from the branch",
            "Aurora: crisp northern lights rippling over snowy peaks, pines and a frozen lake",
            "Galaxy: the Milky Way turning slowly in the middle, stars twinkling at their own pace and brightness, comets and shooting stars",
            "Ocean: a shipwreck and treasure, coral and kelp, with fish of four kinds, a shark and a whale swimming by",
            "Midnight: a sky full of twinkling stars",
            "New Year: fireworks over the skyline that spell out HAPPY NEW YEAR 2027",
            "Easter: big painted eggs under a bright sun, and now and then the golden egg rolls across the grass",
            "Valentine's: heart garlands, love letters, roses, chocolates and heart balloons drifting up",
            "Summer: a beach running into the sea with a palm, a parasol, a sandcastle, a bobbing floatie and a bouncing beach ball",
            "Halloween: a haunted house under the full moon, a graveyard, flickering jack-o'-lanterns and bats flying across",
            "Christmas: one big tree with ornaments, twinkling lights and a star, presents, snowmen and a cosy cabin",
            "Rainbow: ribbons of every color flowing across a night sky over a glowing grid",
            "New theme, Elysia: her clip plays behind the menu (Herrscher of Human: Ego or Hi♪ Love Elf❤), with rose petals, crystal hearts, ribbons, sparkles and music notes and a golden frame, each with its own switch. It plays behind the storage view too",
            "Rainbow accent now runs around the whole menu border",
            "Accent color is a slider now, from white through every color to black",
            "Media player: album covers show reliably, a From the cover color theme and more color themes, card styles and an outline, and smoky glass that stays readable over bright skies",
            "Menu: no darker strip at the top of the categories"
         )
      ),
      new Changelog.Release(
         "3.3.0",
         "Media player",
         List.of(
            "Media player (Visuals → Media Player): what's playing on Spotify, YouTube or any app in your system's media controls, on your HUD with its cover, a progress bar and previous, play/pause and next buttons. Click them with chat open, or set keys for them. Move and resize it with Edit HUD"
         )
      ),
      new Changelog.Release(
         "3.2.2",
         "Disable off hand",
         List.of(
            "Block off-hand placement is now Disable off hand: the off hand does nothing at all (no placing, no using items like books or food, no clicking blocks or mobs), and it never swings or dips on your screen, so it can't cut off your main hand's attack swing"
         )
      ),
      new Changelog.Release(
         "3.2.1",
         "Darker storage, pure black menus",
         List.of(
            "Storage view: a Darkness slider for No theme, from a dark mode pack's grays to pure black, with the slot lines always visible",
            "Storage view: Clear has no border any more",
            "Custom menu theme: a Pure black switch for black surfaces, your color staying on the highlights",
            "Menu: no dark band beside the categories on see-through themes"
         )
      ),
      new Changelog.Release(
         "3.2.0",
         "Favorite features, Mei Mei, a bigger array list",
         List.of(
            "Favorites: star any feature's switch with its ☆ (not whole pages any more). Favorites shows just those, and ▸ unfolds one's own settings right there; they fold again when you leave",
            "Meowmere mode: the bouncing cat can be Mei Mei",
            "Meowmere mode sits right under Dopamine mode in Jokes",
            "Array list: 17 more features it can show, picked from compact buttons (with Show all and Hide all) instead of a long list",
            "Storage view: No theme is dark now, in the grays of a dark mode resource pack",
            "Friends list and its Settings tab scroll again, so nothing is cut off",
            "Advent tracker: the silent check never opens the calendar while a sign is open, or just after",
            "Advent tracker: a Warden kill no longer counts twice, and a quest only completes (confetti and pop-up) when the server says it's done, so it never celebrates early and jumps back"
         )
      ),
      new Changelog.Release(
         "3.1.1",
         "Arcade page, friends settings tab, movable dev hour badge",
         List.of(
            "Fun → Arcade: the Zenith Arcade has its own page now (it was under Collectibles)",
            "Your friends list moved to Fun → Social, at the top: the Friends list button, Zenith friends, /f list opens the menu, and the layout previews",
            "The friends list has a Settings tab beside Server friends and Zenith friends: its theme, keys, sorting, what each friend shows and message pop-ups",
            "The dev hour badge can be moved and resized in the HUD editor"
         )
      ),
      new Changelog.Release(
         "3.1.0",
         "Meowmere mode, smoother themes, No theme for storage",
         List.of(
            "Meowmere mode (Fun → Jokes): dopamine mode with meows. Game sounds turn into meows at their own pitches and clicks meow, with a Strength slider from a stray meow now and then to every sound meowing",
            "Meowmere mode: a bouncing cat saying Meow, like the old DVD logo, its frame changing color on each bounce (a toggle)",
            "Dopamine mode, Player size and Hide armor moved to Fun → Jokes",
            "Themes run much faster everywhere: in the storage view, the menu and the friends screens. The storage view no longer drops your frame rate with a theme on",
            "Storage view: a No theme choice, the plain gray look of Minecraft's own chests (the opacity sliders still work). Match menu is now the first entry in the Themes list"
         )
      ),
      new Changelog.Release(
         "3.0.1",
         "Never GG list and a much smaller download",
         List.of(
            "Auto GG: a Never GG list. Announcements with any of its words in them (an item, a player, a mob) never get a GG",
            "The mod is about 80% smaller: the built-in animated capes download the first time you see them instead of coming inside the jar"
         )
      ),
      new Changelog.Release(
         "3.0.0",
         "The big one: arcade, casino, pirate token, collectibles",
         List.of(
            "Storage view: themes now show their full animated backdrop and moving effects, the same as the menu (rainbow waves, galaxy, ocean and so on)",
            "Storage view: the inventory grid and its label show again",
            "Drop scenes: a toggle for each one (Necron's Handle, Phoenix, Golden Egg, Void Core), and the preview shows each drop as it really looks (the Phoenix pet's head, the dragon egg, the heart of the sea and the stick, in their rarity colors)",
            "Advent tracker: the background /advent check also runs while you fight, and area abilities like Hyperion's Wither Impact count their kills (the blast follows where you teleport, and \"Your ... hit N enemies\" sets how many it can count)",
            "Meow mode (Auto GG and Social pages): celebrations, high fives, hugs and Zenith's other sounds meow instead, and the celebration fireworks burst into cat faces. Every sound picker (drop alerts, dopamine, menu sounds) also has a Meow choice",
            "Jokes page (Fun): Pirate token, a 1 in 137,500 chance on every kill for a gold coin to burst onto your screen with a fanfare and a chat line; and Jumpscares, a 1 in N chance every second (you set N) of a creeper, enderman, ghast, warden or spider lunging at you with its scream. Both have previews",
            "Dev hour (Jokes page): you (dragsim) can boost everyone's pirate token odds (1.5x up to 100x), always on or for a set time; a gold pop-up announces it and a badge shows the boost and time left (∞ when always on)",
            "Pirate token: the fan-made reveal animation with its own sound (downloads once), with a toggle to use the drawn one",
            "Meow volume slider for drop alerts (up to 300%), and Meow dopamine: a meow on every click, up to 300%",
            "The background /advent check is now silent: the menu's opening sound no longer plays",
            "Dopamine mode like the original: Every sound turns every game sound into the ding, each at its own higher or lower pitch, and a Bouncing box saying Dopamine drifts around the screen like the old DVD logo, changing color on every bounce (both toggles)",
            "Cosmetics: the capes pages now sit under Cosmetics, with a new Collectibles page for things you earn and keep forever. Finding a pirate token unlocks a shining gold name, a golden aura, a golden trail and three pirate capes (Royal Cape, Gilded, Dragon Scale), each switchable on or off and seen by other Zenith users",
            "Cape preview no longer jitters: it waves gently so you can see the cloth move, or hangs still with Still preview",
            "Drop alerts: a new Lines pop-up style, the tier in a shifting rainbow (RNGESUS DROP) between two fading lines with the item under it; with the server's own pop-up it keeps the server's item animation and swaps in these words",
            "Zenith Arcade (Fun → Jokes, or /z arcade): Garden Defense (a lane defense game with blocky plants against Minecraft mobs, levels and endless), Block Clicker (mine blocks, buy pickaxes and miners, climb the ores, golden ore frenzies) with a Block Casino slot machine (3 to 5 reels, your bet), Snake, 2048: Ores, Flappy Phantom and Wordle (daily word with streaks, or practice)",
            "Ahri 1 and Akali 1 are now HD: twice the detail in every look, and Akali plays every frame of its clip so it moves smoothly instead of in half steps"
         )
      ),
      new Changelog.Release(
         "2.8.0",
         "Special cape looks, rarity marks, damage numbers, drop previews",
         List.of(
            "Special capes: every one comes in three looks, Blurred (the whole clip over a blurred fill), Zoomed (the clip filling the cape) and Upright (turned on its side). Their cards show the whole clip instead of a zoomed-in strip",
            "Rarity marks (Items & Damage page): rarity colors on items in your hotbar, menus, storage and previews, as a line, a box, a filled slot (opacity slider) or a glow (from Lazarus, plus more styles)",
            "Damage numbers: compact or full, with the server's colors, one color, rainbow or your theme, animated if you like (from Lazarus)",
            "Drop previews close the menu and play over the game: right-click for the next rarity or scene, left-click to replay, Esc to come back. Drop scenes have their own Preview button",
            "Advent tracker: confetti and a pop-up (❄ Advent quest complete: Zealot kills (Day 4)) when a quest reaches its goal, each with its own toggle",
            "Advent tracker: Keep numbers exact quietly checks /advent in the background (never on screen) so kills a Hyperion or Death Bow blast missed still count",
            "Advent tracker in the Rift: only the mob's name is backwards, and Watchers (skeletons) and Obsidian Defenders (wither skeletons) are recognized even when their name tag comes loose",
            "Storage view scrolls smoothly (no more jumping a screen at a time), with the ender chest on its own in the middle of the top row and PV 1-5, 6-10 and so on under it",
            "Storage: pick its colors like the menu theme, with a list of themes and swatches; the theme's moving decorations show on the panel; the chest window behind it is gone and the Zenith HUD stays behind it",
            "Session time no longer shows negative numbers"
         )
      ),
      new Changelog.Release(
         "2.7.0",
         "Storage overview, drop scenes, Wavey-style capes",
         List.of(
            "Storage (DragSim page): a modern storage view with every page as a card, your inventory under them and a search box, plus a preview of each page when you hover it. Pick its colors from any menu theme or Clear, set panel and backdrop opacity, rarity backgrounds, and the Akali artwork with Firestarter (ported from Endsight)",
            "Inventory preview: your inventory on screen, movable in Edit HUD",
            "Drop scenes: Necron's Handle, Phoenix, Golden Egg and Void Core drops play a full-screen scene with their own sounds (ported from Endsight)",
            "Cloth capes now move like the Wavey Capes mod: they trail and settle smoothly, never fold over or bounce, and don't sway sideways",
            "Gradient names all flow at the same speed whatever their length",
            "Special capes show more of their animation in the cape",
            "Borderless fullscreen works with the see-through window",
            "Auto GG, Auto W, chat commands and waypoints work for Ironman players too (the ♲ after their name)",
            "Advent tracker counts kills in the Rift too, where mob names are written backwards",
            "Celebrate every drop: confetti and fireworks for every drop Auto GG answers, advent presents included",
            "Advent presents skip also covers Void Fragments (16 or fewer), Bits (under 10,000) and Gems (under 1,000)",
            "Auto GG can answer staff drops and staff advent presents too (two toggles)"
         )
      ),
      new Changelog.Release(
         "2.6.6",
         "Session time fix",
         List.of("Session time counts the whole time the game is open, instead of starting over when you warp to the Rift or switch servers")
      ),
      new Changelog.Release(
         "2.6.5",
         "Real cloth capes, ranged advent kills",
         List.of(
            "Animated gradient names only ever use the name's own colors, so they can't set off a resource pack's special text effects (the big flashing letters)",
            "Cloth capes are now simulated like real cloth: the cape trails behind when you run, swings when you turn and settles under gravity. Waviness sets how floppy and breezy it is",
            "Auto GG's common presents skip now includes Warden Catalyst (under 16)",
            "Advent tracker counts kills from ranged weapons and abilities (Frozen Scythe, Glacial Scythe, bows): mobs dying along where you aimed or where your shots flew"
         )
      ),
      new Changelog.Release(
         "2.6.0",
         "Advent calendar quest tracker",
         List.of(
            "Advent Calendar page (DragSim): open the calendar once and every present's quests show on screen. Zenith counts your kills (zealots, watchers, endermen and more), bosses from their DOWN! message, and Special Zealots you spawn, until the calendar puts the server's numbers back",
            "Auto GG for advent presents can skip refined items and common presents (Golden Eye, Ritual Residue, Goop, Flawless Amethyst, small Crypt Caches and Frozen Fragments)",
            "Search shows a matching feature's own options too (like the chat filter's list and Add button)",
            "Paste with Ctrl+V (Cmd+V on Mac) into any text box in the menu; Ctrl+Backspace clears it"
         )
      ),
      new Changelog.Release(
         "2.5.3",
         "Pet preview controls, name animation fixes",
         List.of(
            "Pet preview: change the color and the sleeping angle right on the preview and see them at once; a Nap button shows the sleeping pose",
            "Gradient names only animate the name and its rank, never counters or messages after it like (x2)",
            "Direction options (left to right or right to left) for gradient names and rainbow names",
            "Auto GG answers advent calendar presents too (with a toggle)",
            "Cape Waviness slider: up to very wavy, fluttering cloth that moves faster as you walk",
            "Hide armor (Fun → Social): on only you, only others or everyone, with each piece on its own toggle. Armor-matching capes still work"
         )
      ),
      new Changelog.Release(
         "2.5.2",
         "Gradient names and chat filter",
         List.of(
            "Animate gradient names: names the server sends in a gradient now flow along their own colors in chat, with a speed slider. Only colors change, so nothing glitches",
            "Chat filter: paste messages (or part of one) and lines containing them are hidden from chat"
         )
      ),
      new Changelog.Release(
         "2.5.1",
         "Restart to update, sleeping angle, /gc fix",
         List.of(
            "After an update downloads, the menu button and a chat message offer Restart now (closes the game safely, installs, and opens it again where the launcher allows) or Close game",
            "New Sleeping angle slider turns the sleepy cat and fox horizontally on your head",
            "The baby chick sits on your head instead of sinking into it",
            "Discord: the window is now named just Minecraft, and a new Discord activity option tells Discord you're playing (with Playing on DragSim), so it shows your activity and offers the game for Go Live",
            "DragSim changed /gc to global chat: guild replies now use /guildchat, and typing /gc counts as switching to global chat"
         )
      ),
      new Changelog.Release(
         "2.5.0",
         "Pet colors, sitting and napping pets, new Pets menu",
         List.of(
            "Pets now use Minecraft's real model poses: cats, wolves and foxes sit on your head, the sleepy cat lies on its side when you stand still, and the fox curls up to sleep. They ease into and out of each pose, and get up to sit when you move",
            "Pick a color: every cat, fox, wolf, chicken and parrot variant the game has",
            "New Pets menu: the preview is always at the top (zoom with the slider or scroll over it, drag to turn, now starting face on), then tabs that drop down to pets with little face icons. Opening a tab no longer changes your pet",
            "Skin pets now default to 200% size. Head pets sit closer to your head",
            "Capes: preview at the top, options under the choosing, descriptions no longer cut off, and sharper small previews",
            "Dragging a preview to the right now turns it the usual way",
            "Fun group: the Controls page is gone; hotbar scrolling lock moved to Utilities. New Category sound option for clicking a menu category",
            "Text everywhere now uses American spelling (armor, color and so on)"
         )
      ),
      new Changelog.Release(
         "2.4.1",
         "Real animal pets and a Pets page",
         List.of(
            "Head pets now use Minecraft's own models: cat, parrot, chicken, baby chick, fox, wolf and a tiny ender dragon. The sleepy cat lies down when you stand still",
            "New Pets page with a live preview you can drag to turn, and separate tabs and size sliders for Zenith pets, bobble heads and skin pets",
            "Menu: Social & Fun is now Fun, with Social, Friends List and Pets. Player size and Dopamine mode moved onto Social",
            "Dopamine mode: a ding on every click or swing, with a choice of sound, volume and pitch",
            "Picker arrows in the menu can be clicked to go forward or back",
            "Borderless fullscreen option, and the window title no longer shows an asterisk, which helps Discord find the game",
            "Zenith friends now follows the friends theme you picked"
         )
      ),
      new Changelog.Release(
         "2.4.0",
         "Pets on your head",
         List.of(
            "Head pets: a pet that sits on your head in third person. Pick a cat, baby dragon, sleepy cat, perched parrot or hatching chick on the Pets page, and set how big it is",
            "The sleepy cat naps with floating Zs when you stand still, the chick sinks into its egg shell and pops back up when you move, and the parrot flaps when you run",
            "Any skin in the shared pets list can be a bobble head on a spring or a tiny sitting copy of the skin that waves now and then",
            "Head pets can be shared with other Zenith users (Share my head pet, See other players' head pets), once the server side is updated",
            "The shared pets list has room for more skins"
         )
      ),
      new Changelog.Release(
         "2.3.0",
         "See-through window and Discord fix",
         List.of(
            "Menu: the Zenith name takes the theme's main color. Firestarter drops the colored bar at the top for fire around the edges",
            "Firestarter: the animated Akali file now refreshes itself, so the corrected loop is picked up",
            "See-through window: fades the Minecraft window so you can watch a video or browser behind it while you play. Turn it on in Display or with a key (Controls), and set how solid it is",
            "Plain window title: the window is named just Minecraft and the version, without \"Multiplayer (3rd-party Server)\", which helps Discord recognize the game for screen sharing and its activity"
         )
      ),
      new Changelog.Release("2.2.2", "Small fixes", List.of("Small fixes and improvements")),
      new Changelog.Release(
         "2.2.1",
         "Update checker fix",
         List.of(
            "The update check now falls back to GitHub's release page when the GitHub API is blocked or rate limited, so new versions are found on more networks"
         )
      ),
      new Changelog.Release(
         "2.2.0",
         "Animated themes, scrolling and polish",
         List.of(
            "Every menu theme now has a detailed animated scene (stars, waves, aurora, blossoms, fireworks and more) that stays inside the menu, and the same scenes work on the custom friends list",
            "Firestarter: the Akali clip loops without the pause, has rounded corners, and a new pink fire that can wrap around the edges (toggle in Menu Theme)",
            "Hold right click and drag in the menu to scroll like osu!lazer's song list, and the scroll bar can now be clicked and dragged. Right click no longer toggles features",
            "Zenith friends: a clean pop-up at the bottom right when a friend messages you, clickable when the mouse is free; can be turned off in Friends",
            "Friend search needs a click before typing, like the menu search",
            "Auto GG and Auto W send /allchat with the message in one go, so they are no longer delayed",
            "The public chat warning no longer shows while you are in party or guild chat",
            "Menu cleanup: removed repeated titles and cards, Updates has its own page, Appearance is now Display"
         )
      ),
      new Changelog.Release(
         "2.1.0",
         "Zenith friends, smoother capes and fixes",
         List.of(
            "Zenith friends: a new tab in the friends menu with private chat between Zenith users, sent through Zenith and never through the Minecraft server. It is opt-in; open the tab and turn it on",
            "Capes: Long capes are now wider at the bottom like NEU's and move smoothly, with no seam lines. Classic and Long each have their own length (Long defaults to 70%, Classic to 100%)",
            "Capes: every Zenith cape (except Ocean Waves) has a new detailed design, on both shapes",
            "Cape preview is now still, and you turn it by dragging it",
            "Cape sharing errors now say what step failed and why, with a Retry button",
            "Fly speed accepts decimals (for example 2.5x)",
            "The menu remembers where you scrolled when you close and reopen it",
            "New option in Friends: /f list opens the Zenith friends menu instead",
            "Firestarter (Akali) theme: a high quality animated Akali background across the whole menu (downloaded once, not part of the mod)",
            "Fixed: Big head showed the hat or hair through a helmet",
            "Fixed: Lock hotbar scrolling now stops at the first and last slot"
         )
      ),
      new Changelog.Release(
         "2.0.1",
         "Update check fixes",
         List.of(
            "/z update now checks for a new version instead of repeating the last answer, and says what it found",
            "Zenith also does a full update check every 5 minutes while you play, so a new version is never missed"
         )
      ),
      new Changelog.Release(
         "2.0.0",
         "Zenith 2.0: capes, themes and a new look",
         List.of(
            "Capes: a new Capes section with Zenith Capes (Ocean Waves, Aurora, Lava, Prism, Galaxy, Sakura, Ember, Matrix and Armor match) and Special Capes. Each comes in Classic and Long flowing shapes, with length, cloth movement and a spinning live preview. Other Zenith users see your cape",
            "Menu themes: a Seasonal dropdown (Christmas, Halloween, Valentine's, Summer, Easter, New Year) and animated themes (Galaxy, Ocean, Sunset, Aurora, Sakura, Ember, Rainbow, Firestarter with flames) in a new Menu Theme page under Visuals",
            "New Friends page under Social & Fun for everything about /f list",
            "Tools is now General, at the top of the menu, with the auto clicker and chat command keys",
            "The menu search box only types after you click it (switch it back in Menu Theme); setting a keybind no longer types into search",
            "Warning before a chat command goes into public chat, and a question before Zenith answers someone else's command (like !dig) in public chat; both can be switched off",
            "Ping HUD: choose how often it checks (0.5 to 5 seconds)",
            "Quick join (the DragSim button) now accepts DragSim's server resource pack for you, so there's no prompt",
            "Menu look: pick the background blur, a font (Poppins, Varela Round, Ubuntu, Fira Sans or Audiowide), and sounds for page changes and switches (Menu Theme)",
            "The little logo beside Zenith now follows the theme: a sun with shades for Summer, hearts for Valentine's, a tree, a pumpkin, a flickering flame for Firestarter and more",
            "The Firestarter theme is now Firestarter (Akali): flames, sparks, a fire logo and animated Akali artwork behind the sidebar",
            "New Controls page under General: lock hotbar scrolling at the first and last slot instead of wrapping round"
         )
      ),
      new Changelog.Release(
         "1.6.1",
         "Faster update notices and extra keys",
         List.of(
            "New versions are spotted within a minute, while you play: a pop-up and a message with Update, Changelog and Later buttons",
            "Update reminders until you update: every lobby change, every 30 minutes, or once a session (Appearance → Updates)",
            "Extra keys for attack/destroy and use/place, alongside your mouse buttons, working at the game's normal pace when held (Auto Clicker page)"
         )
      ),
      new Changelog.Release(
         "1.6.0",
         "Friends list, Auto W and fullbright",
         List.of(
            "Friends list: your /f list as a menu, in three layouts (List, Grid or a Side panel that slides in over the game), with skin heads, rank colors, custom rainbow names, where everyone is, Ironman and Zenith icons, search, sorting and nine animated themes. /z friends, or set a key (Social page)",
            "Auto W: says W when someone activates a live booster, with a switch for each kind (Whale, Dungeons, Admin, Magic Find, Combat XP), Random W and your own messages",
            "Fullbright, with a brightness slider (Appearance)",
            "Random GG can pick from your own messages, and send just one",
            "Big heads and tiny players can apply to everyone, or only you; big heads no longer blow up 3D skin layers",
            "The SkyBlock section is now called DragSim"
         )
      ),
      new Changelog.Release(
         "1.5.0",
         "Array list, pets and more fun",
         List.of(
            "Array List: a modern list of what's switched on, sliding in and out, with themes (Galaxy, Ocean, Sunset, Aurora, Sakura, Ember), a flowing rainbow, the menu accent or your own colors. Pick what it shows; movable and resizable with Edit HUD",
            "Floating pets: a baby cat, a wolf puppy, a tiny ender dragon, or a custom skin (as a mini 3D player) or picture from .minecraft/zenith/pets or the shared pets list",
            "Big heads, tiny players and bobbleheads for other players, on your screen only (new Fun page)",
            "/hug, /poke and /slap (with a fish)",
            "!cf flips a coin, and you can make your own chat commands on the Chat Commands page",
            "Drop celebration: fireworks and confetti on your screen when Auto GG answers a super rare drop",
            "The auto clicker toggle keys take any mouse button: left, right, middle or a side button",
            "High fives no longer have a fixed 3 second wait; set your own delay (up to 3s) on the Social page",
            "The menu is tidier: pages sit in sections (Chat, Social & Fun, SkyBlock, Tools, Visuals) that open and close, with Edit HUD and Updates buttons at the bottom of the sidebar"
         )
      ),
      new Changelog.Release(
         "1.4.1",
         "Guild reply delay and Auto GG fix",
         List.of(
            "Chat commands wait 1 to 3 seconds before answering in guild chat (you pick), so guild chat's spam filter doesn't block the reply",
            "HUD elements can be resized: scroll over one in the HUD editor (/z hud)",
            "Auto GG now catches every rare drop announcement, like \"WOW! Steve found a Bal Pet mining a Crying Obsidian!\", not just \"…from the…\" ones",
            "Auto GG: Random GG says gg with random capitals and 1 to 5 \"!\", and super rare drops like Necron's Handle and a [Lvl 100] Phoenix always get \"GG!\""
         )
      ),
      new Changelog.Release(
         "1.4.0",
         "Updates and new themes",
         List.of(
            "Update from inside the game: an Update button here and a chat message you can click; it installs when you close Minecraft",
            "New themes: Valentine's, Summer, Easter and New Year, and Seasonal now follows all of them",
            "Chat commands answer in the chat they were asked in: guild with /gc, party with /pc",
            "/firesale and /fs typed by hand also put the cursor in the safe spot",
            "High fives have a 3 second cooldown",
            "NEW badges no longer cover page names",
            "The DragSim button is wider, so the player count fits"
         )
      ),
      new Changelog.Release(
         "1.3.0",
         "Search, favorites and fire sales",
         List.of(
            "Search box at the top right of the menu (or just start typing), and Ctrl+F",
            "Favorites: star any page and find it on the Favorites page",
            "Auto fire sale: runs /firesale the instant one is announced, with a safe cursor spot",
            "Command keybinds and short commands (/w for /warp)",
            "Auto boop back, and high fives with confetti",
            "New HUD elements: ping/TPS, coordinates, clock (with optional seconds) and session time",
            "Server status and player count on the DragSim title screen button",
            "Opening animations for the menu: fade, slide, zoom or bounce (or none)",
            "Halloween theme, and a Seasonal theme switch",
            "Custom names: rainbow speed, and rainbow over the rank too",
            "Auto GG: your own drops can be GG'd whatever your rank",
            "/z and /zenith work in any capitals"
         )
      ),
      new Changelog.Release(
         "1.2.0",
         "Themes, Auto GG and more",
         List.of(
            "Menu themes: Christmas (with lights, snow and holly), Midnight, and Custom with a color picker",
            "Auto GG: says GG in all chat for the server's rare drop announcements, with a message for each drop",
            "Emoji autocomplete in chat, with previews",
            "Custom names: chosen players get a custom rainbow name for everyone with Zenith",
            "/fake: fake chat lines only you see, with an editor, colors and templates",
            "Block off-hand placement, with a toggle key",
            "A DragSim quick join button on the title screen",
            "HUD editor: move the status labels anywhere (/z hud)",
            "New chat command"
         )
      ),
      new Changelog.Release(
         "1.1.0",
         "Zenith",
         List.of(
            "Vantage is now Zenith: /z or /zenith opens the menu",
            "/z help lists every command",
            "Drop Alerts: sound, flash and pop-up for rare drops",
            "Dungeons: Room Trails and Key Alerts",
            "Chat Commands: !gay !racism !time !ping !dt !invite !8ball !tps !coords !holding !location",
            "!coords drops a waypoint for everyone with Zenith",
            "/boop <name> sends them a Boop!",
            "Appearance: accent colors and animated rainbow (static, shifting or wave)",
            "A bigger menu, with descriptions that wrap instead of cutting off",
            "This What's New page"
         )
      ),
      new Changelog.Release(
         "1.0.0", "First release", List.of("Auto clicker up to 10 CPS, Hold or Toggle for each mouse button", "Settings menu and status HUD")
      )
   );
   public static final Set<String> NEW_PAGES = Set.of("drops", "gamble", "trackers", "mining", "dungeons", "inventory", "items");

   public static String text(String line) {
      int at = line.indexOf("@@");
      return at < 0 ? line : line.substring(0, at);
   }

   public static String link(String line) {
      int at = line.indexOf("@@");
      return at < 0 ? "" : line.substring(at + 2);
   }

   public static List<String> visibleLines(Changelog.Release r) {
      return r.lines();
   }

   private Changelog() {
   }

   public static void check() {
      Config c = Config.get();
      if (!"6.6.0".equals(c.newFor)) {
         c.newFor = "6.6.0";
         c.seenNew.clear();
         Config.save();
      }
   }

   public static boolean isNew(String page) {
      return NEW_PAGES.contains(page) && !Config.get().seenNew.contains(page);
   }

   public static boolean fresh(String link) {
      return RELEASES.getFirst().lines().stream().anyMatch(line -> link(line).equals(link));
   }

   public static void seen(String page) {
      if (NEW_PAGES.contains(page) && Config.get().seenNew.add(page)) {
         Config.save();
      }
   }

   public static boolean anyNew() {
      return NEW_PAGES.stream().anyMatch(Changelog::isNew);
   }

   public record Release(String version, String title, List<String> lines) {
   }
}
