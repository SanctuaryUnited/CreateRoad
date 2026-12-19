package dev.jonny.createroads.client;

/** Logical GUI pixels, independent of physical resolution and Minecraft GUI scale. */
public record GalleryLayout(int tileHeight, int rowUnits, int pageSize, int pageCount) {
  public static GalleryLayout fit(int screenHeight, int galleryRow, int choices) {
    int available = screenHeight - 84 - (42 + galleryRow * 24);
    int tileHeight = Math.max(20, Math.min(68, available - 2));
    int rowUnits = (tileHeight + 4 + 23) / 24;
    int visibleRows = available >= 24 * rowUnits + tileHeight + 2 ? 2 : 1;
    int pageSize = 3 * visibleRows;
    return new GalleryLayout(
        tileHeight, rowUnits, pageSize, Math.max(1, (choices + pageSize - 1) / pageSize));
  }
}
