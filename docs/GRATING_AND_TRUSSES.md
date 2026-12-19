# Create: Roads 3.0.0-dev6-universal.9

- In **Road Hammer → Road Customization**, switch **Deck finish** to **Steel grating**. Its openings reveal the trusses. The lane markings sit on solid bands, with separate colors for **Grating steel** and **Marking bands**. The driving surface and magnetic grip stay continuous across the holes.
- In **Roadside Décor**, choose **Underdeck Truss** or **X Underdeck Truss** and select **Add layer**. Both styles have crossbeams spanning beneath the deck. The X style adds diagonal pairs across the underside and along both sides. **Beam color** controls the crossbeams and braces. **Mount color** controls columns, hangers and mounting plates. **Apply preset to layer** switches between the styles while retaining the layer’s colors, spacing, coverage and mounting settings.
- Set **Search range** to **128** for long ground, wall, or ceiling mounts. The existing default and saved ranges carry forward. Mount searches use loaded terrain.
- Solid steel remains the default. Shared junction decks and asphalt-to-magnetic thresholds retain their solid surfaces. The grating finish is for magnetic road segments.

## Installing

Use the same JAR on the client and server. Minecraft 1.21.1, Java 21, NeoForge 21.1.248, protocol 40. Older road and truss saves load with their current appearance. The added finish and bracing fields are optional.

## Verification

All 422 unit tests and 104 required dedicated NeoForge GameTests passed. Coverage includes openings through the grating, independent grating and band colors, crossbeam and X geometry, preserved magnetic driving, and ground and ceiling supports close to the 128-block limit. The exact Youer deployment, remote multiplayer, and Complementary Reimagined were unavailable.

The stock Minecraft client rendered the grating and X truss. The Hammer check changed the grating, marking-band, beam and mount colors and confirmed the 128-block range in the menu.
