# Zenith

A Fabric client mod for Minecraft 26.1.2: auto clicker, an animated array list, drop alerts, dungeon room
trails, chat commands, Auto GG, emoji autocomplete, custom names and more, with a settings menu.

## Install

Download the newest `zenith-x.y.z.jar` from [Releases](https://github.com/kazkazuto/Zenith/releases) and put it in
your `mods` folder with Fabric API (0.155.0+) for Minecraft 26.1.2. After that, new versions can be installed from
inside the game: there's an Updates button at the bottom of the menu's sidebar, a chat message you can click, and `/z update`.
Updates install when you close Minecraft.

## Punchy hands

Install [Punchy!](https://modrinth.com/mod/punchy-fpa) for your version of Minecraft alongside Zenith.
Keep Punchy enabled in its own menu, then open **Zenith → Visuals → General → Model & Hand Scaling → Basic**
and turn on **Use Punchy hands**. Punchy draws the hands and held items and plays the animations from your
Punchy settings and animation packs. The hand renderer choice is saved separately from Zenith's presets.

First-person hand rendering and animations in this mode are by **Punchy Guys Studios** and the Punchy! contributors.

## Commands

| Command | What it does |
|---|---|
| `/z`, `/zenith` | Opens the menu (Right Ctrl does too); any capitals work |
| `/z help` | Lists every command |
| `/z hud`, `/z gui` | Move the HUD elements |
| `/z update` | Installs the newest Zenith, when there is one |
| `/z waypoints clear` | Removes every waypoint |
| `/z friends` | Opens your friends list |
| `/boop <name>` | Sends `/msg <name> Boop!` |
| `/hug <name>`, `/poke <name>`, `/slap <name>` | A hug, a poke, or a slap with a fish |
| `/fake <message>` | A fake chat line only you see (`&` color codes) |
| `/fake` | The fake message editor and templates |
| `/fake template <name>` | Shows a saved template |

Command keybinds and short commands (like `/w` for `/warp`) are set on the Commands page of the menu.

**Chat commands**, typed by anyone with a `!` and answered by you automatically: `!time`, `!ping`, `!dt`, `!invite`, `!8ball`, `!tps`, `!coords`, `!holding`, `!location`, `!cf`. You can also make your own. You can switch each one on or off, and choose
which chats Zenith answers in (party, guild, private messages, public). Replies go out at most one every 2.5
seconds, so nobody can spam you into a kick.

## Files

- `feature/`: AutoClicker, PlayerSize, ChatCommands, AutoGG, Emojis, CustomNames, Waypoints, DropAlerts and more
- `feature/dungeon/`: Room Trails and Key Alerts, with the dungeon map reading they use
- `core/`: chat, area, world drawing, ping/TPS, and the settings framework
- `ui/ZenithScreen.java`: the menu
- `update/`: the in-game updater
- `Changelog.java`: the What's New page and the NEW badges
- `mixin/`: hooks into the game
