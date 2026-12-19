package dev.jonny.createroads.paint;

import java.awt.*;
import java.awt.geom.*;
import java.awt.image.BufferedImage;
import java.util.*;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/** Authored silhouettes shared by gallery thumbnails and road meshes; no legacy sticker assets. */
public final class PavementAtlas {
  public record Rect(double x, double y, double width, double height) {}

  private record Key(RoadArtwork.Symbol symbol, String text, double spacing, boolean vertical) {}

  private static final Map<Key, List<Rect>> CACHE = new ConcurrentHashMap<>();
  private static final Font FONT = font();

  private static Font font() {
    try (var in =
        PavementAtlas.class.getResourceAsStream("/assets/create_roads/paint2/noto-sans-jp.ttf")) {
      if (in == null) throw new IllegalStateException("Missing licensed pavement font");
      return Font.createFont(Font.TRUETYPE_FONT, in).deriveFont(Font.BOLD, 36f);
    } catch (Exception e) {
      throw new ExceptionInInitializerError(e);
    }
  }

  public static boolean supports(String text) {
    return FONT.canDisplayUpTo(text) < 0;
  }

  public static List<Rect> shape(RoadArtwork.Symbol symbol, String text, double spacing) {
    return shape(symbol, text, spacing, false);
  }

  public static List<Rect> shape(
      RoadArtwork.Symbol symbol, String text, double spacing, boolean vertical) {
    var key = new Key(symbol, text, spacing, vertical);
    var old = CACHE.get(key);
    if (old != null) return old;
    if (CACHE.size() > 256) CACHE.clear();
    var made = make(key);
    CACHE.put(key, made);
    return made;
  }

  private static void polygon(Graphics2D g, int... xy) {
    var p = new Path2D.Double();
    p.moveTo(xy[0], xy[1]);
    for (int i = 2; i < xy.length; i += 2) p.lineTo(xy[i], xy[i + 1]);
    p.closePath();
    g.fill(p);
  }

  public static String value(RoadArtwork.Symbol symbol, String text) {
    return switch (symbol) {
      case STOP -> "STOP";
      case ONLY -> "ONLY";
      case KEEP_CLEAR -> "KEEP CLEAR";
      case PARKING -> "P";
      default -> text;
    };
  }

  private static List<Rect> make(Key key) {
    int cells =
        key.vertical() && key.symbol().lettering()
            ? Math.max(
                1,
                value(key.symbol(), key.text())
                    .codePointCount(0, value(key.symbol(), key.text()).length()))
            : 0;
    int imageHeight = cells > 0 ? cells * 64 : 128;
    var image = new BufferedImage(64, imageHeight, BufferedImage.TYPE_BYTE_BINARY);
    var g = image.createGraphics();
    g.setColor(Color.WHITE);
    g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_OFF);
    var symbol = key.symbol();
    if (symbol.arrow()) {
      g.fill(PavementArrows.outline(symbol));
    } else if (symbol.lettering() || symbol == RoadArtwork.Symbol.PARKING) {
      String value = value(symbol, key.text());
      // Imported/future data cannot break an entire paint layer because of one missing glyph.
      if (!supports(value)) {
        var safe = new StringBuilder();
        value.codePoints().forEach(c -> safe.appendCodePoint(FONT.canDisplay(c) ? c : 0x25a1));
        value = safe.toString();
      }
      String[] lines =
          key.vertical()
              ? value
                  .codePoints()
                  .mapToObj(c -> new String(Character.toChars(c)))
                  .toArray(String[]::new)
              : symbol == RoadArtwork.Symbol.KEEP_CLEAR
                  ? new String[] {"KEEP", "CLEAR"}
                  : new String[] {value};
      for (int line = 0; line < lines.length; line++) {
        var gv = FONT.createGlyphVector(g.getFontRenderContext(), lines[line]);
        for (int i = 1; i < gv.getNumGlyphs(); i++) {
          var p = gv.getGlyphPosition(i);
          gv.setGlyphPosition(i, new Point2D.Double(p.getX() + i * key.spacing() * 10, p.getY()));
        }
        Shape outline = gv.getOutline();
        var b = outline.getBounds2D();
        if (b.isEmpty()) continue;
        var tr = new AffineTransform();
        if (key.vertical()) {
          double cell = imageHeight / (double) lines.length;
          double factor = Math.min(50 / b.getWidth(), (50 / (1 + key.spacing())) / b.getHeight());
          tr.translate(
              32 - b.getWidth() * factor / 2, line * cell + (cell - b.getHeight() * factor) / 2);
          tr.scale(factor, factor);
        } else {
          tr.translate(4, 8 + line * 112d / lines.length);
          tr.scale(56 / b.getWidth(), 100d / lines.length / b.getHeight());
        }
        tr.translate(-b.getX(), -b.getY());
        g.fill(tr.createTransformedShape(outline));
      }
    } else if (symbol == RoadArtwork.Symbol.BICYCLE) {
      g.setStroke(new BasicStroke(4));
      g.drawOval(3, 70, 25, 40);
      g.drawOval(36, 70, 25, 40);
      polygon(g, 16, 88, 28, 50, 42, 88, 16, 88);
      g.setStroke(new BasicStroke(4));
      g.drawLine(16, 88, 41, 88);
      g.drawLine(28, 50, 49, 88);
      g.drawLine(28, 50, 22, 43);
      g.drawLine(18, 43, 28, 43);
      g.drawLine(40, 45, 48, 45);
      g.drawLine(40, 45, 49, 88);
    } else {
      g.fillOval(25, 9, 14, 20);
      g.setStroke(new BasicStroke(8, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
      g.drawLine(32, 39, 26, 74);
      g.drawLine(32, 39, 17, 61);
      g.drawLine(32, 42, 48, 63);
      g.drawLine(26, 74, 13, 113);
      g.drawLine(26, 74, 46, 108);
    }
    g.dispose();
    // Merge identical horizontal runs vertically; a glyph usually becomes tens of quads.
    var result = new ArrayList<Rect>();
    var active = new HashMap<String, int[]>();
    for (int y = 0; y <= imageHeight; y++) {
      var next = new HashMap<String, int[]>();
      if (y < imageHeight)
        for (int x = 0; x < 64; ) {
          if ((image.getRGB(x, y) & 0xffffff) == 0) {
            x++;
            continue;
          }
          int start = x;
          while (x < 64 && (image.getRGB(x, y) & 0xffffff) != 0) x++;
          String id = start + ":" + x;
          var old = active.remove(id);
          next.put(
              id,
              old == null ? new int[] {start, x, y, y + 1} : new int[] {start, x, old[2], y + 1});
        }
      for (var v : active.values())
        result.add(
            new Rect(
                v[0] / 64d,
                v[2] / (double) imageHeight,
                (v[1] - v[0]) / 64d,
                (v[3] - v[2]) / (double) imageHeight));
      active = next;
    }
    return List.copyOf(result);
  }
}
