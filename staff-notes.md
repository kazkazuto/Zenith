## Zenith 4.3.7

- **Dungeon scan forgets between runs:** one run's rooms no longer carry into the next, which was making whole maps show wrong (names on the wrong rooms, Blood in a plain room).
- **Only your dungeon:** DragSim runs several dungeons side by side, and the scan was picking up rooms from the one next door (the extra row of rooms at the bottom). It now keeps only the rooms joined to yours.
- **No made-up doors into opened rooms:** once a room is opened, the server's map draws all of its real doors, so the scan adds none of its own (like the grey door on the fairy room).
