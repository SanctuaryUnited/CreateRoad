package dev.jonny.createroads.hybrid;

import static org.junit.jupiter.api.Assertions.*;

import com.google.gson.*;
import java.awt.image.BufferedImage;
import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class CleanAsphaltAssetsTest {
  private JsonObject json(String path) throws Exception {
    try (var in = getClass().getResourceAsStream("/assets/create_roads/" + path)) {
      assertNotNull(in, path);
      return JsonParser.parseReader(
              new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8))
          .getAsJsonObject();
    }
  }

  private BufferedImage image(String name) throws Exception {
    try (var in =
        getClass().getResourceAsStream("/assets/create_roads/textures/" + name + ".png")) {
      assertNotNull(in, name);
      return ImageIO.read(in);
    }
  }

  @Test
  void asphaltAndShoulderUseWeightedModelsWithAllFourRotationsAndIndependentTint()
      throws Exception {
    for (var family : List.of("asphalt", "shoulder")) {
      var variants =
          json("blockstates/modular_" + family + ".json")
              .getAsJsonObject("variants")
              .getAsJsonArray("");
      assertEquals(32, variants.size());
      var seen = new HashSet<String>();
      for (var entry : variants) {
        var v = entry.getAsJsonObject();
        assertEquals(1, v.get("weight").getAsInt());
        assertTrue(seen.add(v.get("model").getAsString() + v.get("y").getAsInt()));
        var model = json("models/" + v.get("model").getAsString().split(":")[1] + ".json");
        for (var element : model.getAsJsonArray("elements"))
          for (var face : element.getAsJsonObject().getAsJsonObject("faces").entrySet())
            assertEquals(
                0,
                face.getValue().getAsJsonObject().get("tintindex").getAsInt(),
                "Keep saved dye tint separate from grain");
      }
    }
  }

  @Test
  void variantsHaveDifferentSpecklesButIdenticalNeutralPaletteAndBrightness() throws Exception {
    var unique = new HashSet<List<Integer>>();
    List<Integer> expected = null;
    for (int variant = 0; variant < 8; variant++) {
      var a = image("block/asphalt_clean_" + variant);
      assertEquals(32, a.getWidth());
      assertEquals(32, a.getHeight());
      var pixels = new ArrayList<Integer>();
      for (int y = 0; y < 32; y++)
        for (int x = 0; x < 32; x++) {
          int pixel = a.getRGB(x, y);
          assertEquals(255, pixel >>> 24);
          assertEquals((pixel >> 16) & 255, (pixel >> 8) & 255);
          assertEquals(pixel & 255, (pixel >> 8) & 255);
          pixels.add(pixel);
        }
      assertTrue(unique.add(List.copyOf(pixels)), "Each grain arrangement must differ");
      Collections.sort(pixels);
      if (expected == null) expected = List.copyOf(pixels);
      else assertEquals(expected, pixels, "Do not introduce brightness patches between variants");
    }
  }

  @Test
  void cleanSplineAtlasUsesApprovedAsphaltAndLeavesOtherSlotsUnchanged() throws Exception {
    var classic = image("misc/road_atlas");
    var clean = image("misc/road_atlas_clean");
    var asphalt = image("block/asphalt");
    assertEquals(128, clean.getWidth());
    assertEquals(32, clean.getHeight());
    for (int y = 0; y < 32; y++)
      for (int x = 0; x < 32; x++) {
        assertEquals(asphalt.getRGB(x, y), clean.getRGB(32 + x, y));
        for (int slot : new int[] {0, 2, 3})
          assertEquals(
              classic.getRGB(slot * 16 + x / 2, y / 2),
              clean.getRGB(slot * 32 + x, y),
              "Only asphalt material slot changes");
      }
  }
}
