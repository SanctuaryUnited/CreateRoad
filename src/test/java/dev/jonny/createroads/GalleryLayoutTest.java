package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.client.GalleryLayout;
import java.util.*;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class GalleryLayoutTest {
  @ParameterizedTest
  @ValueSource(ints = {240, 270, 300, 320, 338, 360, 400, 540, 720, 1080})
  void firstPageAndPagingFitTheContentViewport(int height) {
    var layout = GalleryLayout.fit(height, 3, 16);
    assertTrue(layout.pageSize() >= 3);
    int rows = layout.pageSize() / 3;
    int lastBottom = 42 + (3 + (rows - 1) * layout.rowUnits()) * 24 + layout.tileHeight();
    assertTrue(lastBottom < height - 84, "No complete card row may be hidden: " + height);
    assertTrue(42 + 2 * 24 + 21 < height - 84, "Pager remains above the cards");
    var reachable = new HashSet<Integer>();
    for (int page = 0; page < layout.pageCount(); page++)
      for (int i = page * layout.pageSize(); i < Math.min(16, (page + 1) * layout.pageSize()); i++)
        reachable.add(i);
    assertEquals(16, reachable.size());
  }

  @Test
  void reported1080pScaleFourPreviouslyHidEveryCard() {
    int logicalHeight = 1080 / 4, oldFirstTileY = 42 + 4 * 24;
    assertTrue(oldFirstTileY + 68 >= logicalHeight - 84, "Exact reported layout bug");
    var fixed = GalleryLayout.fit(logicalHeight, 3, 16);
    assertTrue(42 + 3 * 24 + fixed.tileHeight() < logicalHeight - 84);
    assertEquals(3, fixed.pageSize());
  }

  @Test
  void emptySearchStillHasAValidPagerAndResizeKeepsAllChoicesReachable() {
    assertEquals(1, GalleryLayout.fit(270, 3, 0).pageCount());
    assertEquals(6, GalleryLayout.fit(400, 3, 16).pageSize());
    assertEquals(3, GalleryLayout.fit(270, 3, 16).pageSize());
    assertEquals(6, GalleryLayout.fit(270, 3, 16).pageCount());
  }
}
