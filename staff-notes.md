## Zenith 4.3.4

- **Dungeon scan: one way in.** Puzzles, traps, minibosses (Shadow Assassin, Lost Adventurer and the rest) and the blood room keep only one door. The server's map door wins if it shows one; otherwise the door from a plain room.
- **No extra doors at the entrance:** the scan adds none there; its one way out is on the map already. Doors also only count in the middle of a wall now, where real doors sit.
- **No more wrong shapes:** a recognized room only joins cells up to its real size (a 1x1 like the fairy room never joins anything, a 1x4 stops at 4), and unrecognized cells only join when the wall between them is almost fully open.
- **/z fmap cores:** copies the core of every room the scan couldn't recognize to your clipboard. Send it in so those rooms can be added.
