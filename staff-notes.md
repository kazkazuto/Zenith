## Zenith 4.3.3

- **Dungeon scan: no more giant merged rooms.** Once both cells are recognized, they only join when they're the same room (1x2, L shapes and so on); different rooms next to each other get a door between them. A recognized one-cell room never joins anything.
- **More rooms recognized:** the scan tries the spot where room middles normally sit first (every 32 blocks), then searches a wider area around where the map puts each room, so fewer stay grey. Rooms at the edge of your render distance fill in once their chunks arrive.
