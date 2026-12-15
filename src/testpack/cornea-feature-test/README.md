# Cornea feature test pack

Not a real shader pack. Each tile at the top left of the screen checks one shader pack feature: green means that it
works, red means that it does not, blue means that this system cannot support it. `tiles.txt` names the tiles in order,
and the capture harness (`src/m3Capture`) reads the result off the screenshot.

Add a tile here for every feature that is ported from a newer Iris version.
