# Create: Roads 3.0.0-dev6-universal.8

The supplied Minecraft log records a fatal Road Hammer crash in universal.6 with `Invalid secondary decoration color`. The palette returned an opaque ARGB value, and the attachment editor expected a 24-bit RGB value. Universal.7 used the same code. The hotfix converts dye colors before updating decoration parameters or conventional road markings. It preserves the shoulder and barrier update, the existing save format, and protocol 39.

Install the same hotfix JAR on client and server for Minecraft 1.21.1 and Java 21. The separate Iris warning about `BIOME_PALE_GARDEN` occurs earlier in the log and does not appear in the Road Hammer crash stack.

All 420 unit tests and 103 required NeoForge GameTests passed. The stock client accepted actual swatch clicks for barrier steel, barrier LEDs, truss mounts, and conventional lane markings. The original modpack was not reproduced.
