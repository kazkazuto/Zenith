## Zenith 4.1.0

- **Staff status panel** now lists every staff member in your lobby, read from the tab list: rank, name, nick and whether they're vanished, highest rank first. Staff ranks seen on the tab list are remembered, so staff still count while the server pages the tab list. Owner, manager, admin, dev, mod and helper all count.
- **Fixed** "Incorrect argument for command at position 10" for /checkalts pages and /history. Commands Zenith sends for you (/checkalts N, /history, /nicklist, /sc) now go straight to the server instead of going through the client's own command handling first.
- **Fixed** the staff chat panel showing color codes like "ff0000[ff1200M…" for ranks with gradient colors; they now show in their real colors.
- **Staff chat panel scrolling** now works: with chat open, scroll while your mouse is over the panel. Normal chat doesn't scroll at the same time.
