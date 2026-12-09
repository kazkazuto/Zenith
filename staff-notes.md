## Zenith 4.3.2

- **Dungeon scan now recognizes rooms:** each room is fingerprinted from the blocks down its middle (its "core"), the same way IllegalMap, FunnyMap and Odin do it, and matched against a list of about 140 dungeon rooms. Rooms show in their kind's color (blood, puzzle, trap, miniboss, fairy) before anyone opens them, and puzzles and special rooms get their names written on the map.
- **Every room's name:** a new option in Dungeon Map that writes the names of plain rooms too.
- **/z fmap core:** shows which cell you're in, the core of the column you're standing on, and whether any known room has it. If rooms stay grey, run it in the middle of a room so its core can be added.
