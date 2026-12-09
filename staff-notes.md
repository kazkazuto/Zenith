## Zenith 4.4.5

- **/scancommands:** opens /staffcommands, presses All Commands, turns every page and remembers each command, so they autocomplete and stop showing red. Opening the menu yourself and paging through it also learns them. Every page read is written to config/zenith/staff-menu-dump.txt for checking.
- **Commands from the menu never show red:** text typed after what the menu lists (a reason, a duration) no longer turns the command red. The menu reader also takes any menu with "command" in its title, any capitalization, and skips Next, Back and Close buttons.
- **/goto uses the server's player list:** its name suggestions come from the server (every lobby and region) instead of the current lobby's tab list. Any slot the server already gives suggestions for keeps them.

## Zenith 4.4.3

- **Real noclip while following:** no more spectator mode. While you follow someone and fly, you pass straight through blocks and walls never push you out (only while following; turn it on in Staff → Follow → Noclip while following).
- **Never drop out of flight while following:** if a /tp puts you on the ground, or you brush the floor, flying turns straight back on, like double-tapping space.
