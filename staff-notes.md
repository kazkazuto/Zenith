## Zenith 4.3.5

- **The scan learns DragSim's rooms:** when you open a room it didn't recognize, the server's map shows its kind and shape, and Zenith saves the room's fingerprint with them (puzzles keep their name too). From the next run on, that room shows straight away in the right color and shape. Learned rooms are kept in config/zenith/dungeon-rooms.json.
- **Room shapes:** rooms bigger than one cell may now join up to four cells, since some of DragSim's rooms are shaped differently from the list (Layers is a 2x2, not an L). One-cell rooms still never join anything.
- **One entrance:** a second room read as an entrance is drawn as a plain room; the real entrance is always on the map.
- **Labels:** a one-cell room's name sits on its own cell, even when the same room was read in two places.
