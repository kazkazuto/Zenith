## Zenith 4.3.1

- **Dungeon scan fixed:** it no longer merges every room into one grey block. Joins between cells are now read at walking height (open along the line = same room, a short opening = door, none = wall).
- **Block picker:** `/z fmap blocks` (or Dungeon Map → Block picker → Open) searches every block in the game; click one, or press Enter for the first match. Recently used blocks sit at the top.
- **Quick pick:** `/z fmap block <name>` chooses a block from chat, with Tab autofill.
- **Edit mode on/off:** `/z fmap on` and `/z fmap off`. Right-click now always places the chosen block (the block in your hand no longer overrides it).
