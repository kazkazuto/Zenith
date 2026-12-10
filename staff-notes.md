## Zenith 4.4.8

- **/z fmap check:** compares the dungeon scan with the server's map across every pair of rooms you've opened (the map shows all of an opened room's doors, so it's the truth there). Says how often the scan, and a door test on the blocks alone, get each gap right, lists the ones they miss, and flags puzzle, mini boss, trap and fairy rooms that still show more than one door. Copied to your clipboard.
- **/z fmap door:** the blocks across the doorway nearest you, copied to your clipboard, for checking how doors are built.
- **Scan reads doors from their blocks:** for a room with one way in, the scan now keeps the door whose blocks really are a doorway (a shut door of iron bars, coal or red terracotta, or an open doorway with wall either side and the same floor on both sides), where before it guessed.
