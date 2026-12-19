package dev.jonny.createroads.hybrid;

import static org.junit.jupiter.api.Assertions.*;

import java.util.*;
import javax.imageio.ImageIO;
import org.junit.jupiter.api.Test;

class ArrowPiecesTest {
  @Test
  void allPiecePortsMeetAtTheSameFourPixelWidth() throws Exception {
    var ports =
        Map.of(
            "arrow_head",
            "S",
            "arrow_neck",
            "NS",
            "arrow_corner",
            "SW",
            "arrow_branch_left",
            "NSW",
            "arrow_branch_right",
            "NSE",
            "arrow_fork",
            "SWE",
            "arrow_branch_three",
            "NSEW");
    for (var entry : ports.entrySet())
      try (var in =
          getClass()
              .getResourceAsStream(
                  "/assets/create_roads/textures/block/mark_" + entry.getKey() + ".png")) {
        assertNotNull(in);
        var image = ImageIO.read(in);
        assertEquals(16, image.getWidth());
        assertEquals(16, image.getHeight());
        for (char side : new char[] {'N', 'E', 'S', 'W'})
          for (int i = 0; i < 16; i++) {
            int x = side == 'W' ? 0 : side == 'E' ? 15 : i,
                y = side == 'N' ? 0 : side == 'S' ? 15 : i;
            boolean expected = entry.getValue().indexOf(side) >= 0 && i >= 6 && i < 10;
            // The head's leading tip may touch the front boundary, but is not an incoming
            // connector.
            if (entry.getKey().equals("arrow_head") && side == 'N') continue;
            assertEquals(
                expected,
                (image.getRGB(x, y) >>> 24) > 0,
                entry.getKey() + " " + side + " pixel " + i);
          }
      }
  }

  @Test
  void leftAndRightBranchesAreExactMirrors() throws Exception {
    try (var l =
            getClass()
                .getResourceAsStream(
                    "/assets/create_roads/textures/block/mark_arrow_branch_left.png");
        var r =
            getClass()
                .getResourceAsStream(
                    "/assets/create_roads/textures/block/mark_arrow_branch_right.png")) {
      var left = ImageIO.read(l);
      var right = ImageIO.read(r);
      for (int y = 0; y < 16; y++)
        for (int x = 0; x < 16; x++) assertEquals(left.getRGB(x, y), right.getRGB(15 - x, y));
    }
  }
}
