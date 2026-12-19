package dev.jonny.createroads.client;

import dev.jonny.createroads.paint.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import java.util.function.DoubleConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;

/** Replacement paint-only UI: lane surfaces/lines, stickers and crosswalks are separate tools. */
public final class PaintWorkbenchScreen extends ToolPanelScreen {
  public final RoadSpline source;
  public int lane;
  public double station;
  private RoadPaint draft;
  private int coatRgb = -1;
  private int color = 0, surfaceTarget, category, page;
  private double from = 0,
      to = 1,
      scale = 1,
      rotation,
      lateral,
      spacing = .2,
      depth = 3,
      stripe = .6,
      gap = .6,
      setback = 2;
  private boolean reverse, stopLine = true, vertical, allowClipping;
  public static double placementStep = .5;
  private int firstLane, lastLane;
  private RoadArtwork.Symbol symbol = RoadArtwork.Symbol.STRAIGHT;
  private RoadArtwork.CrossingStyle crossingStyle = RoadArtwork.CrossingStyle.CONTINENTAL;
  private String text = "25", query = "", presetName = "Preset 1";
  private UUID decalId, crossingId, coatId = UUID.randomUUID();
  private boolean decalPreview, crossingPreview, coatPreview;
  private final Set<Integer> boundaries = new LinkedHashSet<>();
  private RoadPaint.Boundary line;
  private int boundaryId = -1;
  private final List<Runnable> validators = new ArrayList<>();
  private final List<Swatch> swatches = new ArrayList<>();
  private static CompoundTag clipboard;

  private record Swatch(int x, int y, int rgb, boolean selected) {}

  public PaintWorkbenchScreen(RoadSpline road, int lane, double station, double lateral) {
    super("PAINT ROLLER");
    source = road;
    draft = road.paint();
    this.lane = lane;
    this.station = station;
    firstLane = 0;
    lastLane = road.settings().maxLanes() - 1;
    color = sampleColor(road.paint(), lane, station);
    var path = new RoadPath(road);
    var sample = path.at(station * path.length);
    Integer boundary = boundaryAt(road, path, sample, lateral);
    if (boundary != null) {
      tab = 1;
      boundaryId = boundary;
      boundaries.addAll(PavementRoller.boundaries);
      boundaries.add(boundary);
      line = draft.boundary(boundary, road.settings());
    }
    for (var d : draft.artwork().decals())
      if (d.lane() == lane && DecalPlacement.contains(path, d, station * path.length, lateral)) {
        tab = 2;
        loadDecal(d);
        break;
      }
    for (var c : draft.artwork().crossings())
      if (lane >= c.firstLane()
          && lane <= c.lastLane()
          && Math.abs(c.station() - station) * path.length < c.depth() / 2 + .3) {
        tab = 3;
        loadCrossing(c);
        break;
      }
    if (line == null) line = draft.boundary(boundaryId, road.settings());
  }

  public static Integer boundaryAt(
      RoadSpline road, RoadPath path, RoadSpline.Sample sample, double lateral) {
    Integer closest = null;
    double best = .28;
    for (int id : BoundaryMeshBuilder.ids(road.settings())) {
      var b = road.paint().boundary(id, road.settings());
      if (!b.visible() || b.pattern() == RoadPaint.Pattern.NONE) continue;
      double d = Math.abs(BoundaryMeshBuilder.offset(path, id, sample) - lateral);
      if (d < best) {
        best = d;
        closest = id;
      }
    }
    return closest;
  }

  private static int sampleColor(RoadPaint paint, int lane, double at) {
    int c = paint.laneColors().getOrDefault(lane, paint.asphalt());
    for (var coat : paint.artwork().coats())
      if (coat.lane() == lane && at >= coat.from() && at <= coat.to()) c = coat.color();
    return c < 0 ? 7 : c;
  }

  public void selectTab(int next) {
    beforeTabChange(next);
    tab = next;
    scroll = 0;
    rebuildWidgets();
    safePreview();
  }

  @Override
  protected String[] tabs() {
    return new String[] {
      "Lane Colors", "Lane Lines", "Lane Stickers", "Crosswalks", "Presets", "Decorations"
    };
  }

  @Override
  protected String help() {
    return "Paint only • White outline: selected lane • K: choose stacked deck • Backspace:"
        + " deselect";
  }

  @Override
  protected String summary() {
    return "Lane "
        + (lane + 1)
        + " • "
        + Math.round(station * new RoadPath(source).length * 10) / 10d
        + " blocks from A • Preview only";
  }

  @Override
  protected void init() {
    validators.clear();
    swatches.clear();
    super.init();
    safePreview();
  }

  @Override
  protected void changed() {
    safePreview();
  }

  @Override
  protected void beforeTabChange(int next) {
    commitLocal();
    rotation = 0;
    lateral = 0;
    reverse = false;
    if (next == 2 || next == 3) color = 0;
    if (next == 2 && decalId != null)
      draft.artwork().decals().stream()
          .filter(d -> d.id().equals(decalId))
          .findFirst()
          .ifPresent(this::loadDecal);
    if (next == 3 && crossingId != null)
      draft.artwork().crossings().stream()
          .filter(c -> c.id().equals(crossingId))
          .findFirst()
          .ifPresent(this::loadCrossing);
    if (next == 0) color = sampleColor(draft, lane, station);
  }

  private void safePreview() {
    try {
      EditorPreview.pavementPreview(source.withPaint(stagedPaint()));
      if (notice.startsWith("Preview: ")) notice = "";
      if (decalPreview) {
        var d =
            stagedPaint().artwork().decals().stream()
                .filter(v -> v.id().equals(decalId))
                .findFirst()
                .orElseThrow();
        String problem = DecalPlacement.invalid(source, d);
        if (!problem.isBlank() && !allowClipping) notice = "Preview: " + problem;
      }
    } catch (IllegalArgumentException e) {
      notice = "Preview: " + e.getMessage();
    }
  }

  private void copyAsphaltMaterial() {
    if (minecraft != null && minecraft.player != null)
      minecraft.setScreen(new AsphaltMaterialPicker(this));
  }

  void stageAsphaltMaterial(BlockItem item) {
    var key = BuiltInRegistries.BLOCK.getKey(item.getBlock());
    draft = draft.withAsphaltMaterial(key.toString());
    notice = "Asphalt material staged. Apply to save.";
  }

  public RoadPaint stagedPaint() {
    if (decalPreview && symbol == RoadArtwork.Symbol.TEXT && !PavementAtlas.supports(text))
      throw new IllegalArgumentException(
          "The pavement font does not contain one of those characters.");
    var paint = draft;
    var art = paint.artwork();
    if (coatPreview && surfaceTarget == 0)
      art = art.withCoat(new RoadArtwork.Coat(coatId, lane, from, to, color, coatRgb));
    if (decalPreview)
      art =
          art.withDecal(
              new RoadArtwork.Decal(
                  decalId,
                  symbol,
                  lane,
                  station,
                  scale,
                  color,
                  rotation,
                  lateral,
                  spacing,
                  reverse,
                  text,
                  vertical,
                  allowClipping));
    if (crossingPreview)
      art =
          art.withCrossing(
              new RoadArtwork.Crossing(
                  crossingId,
                  crossingStyle,
                  station,
                  firstLane,
                  lastLane,
                  depth,
                  stripe,
                  gap,
                  rotation,
                  color,
                  stopLine,
                  setback,
                  reverse));
    return paint.withArtwork(art);
  }

  private void commitLocal() {
    draft = stagedPaint();
    coatPreview = decalPreview = crossingPreview = false;
  }

  private void number(String label, double value, double min, double max, DoubleConsumer change) {
    int y = 42 + (rows++ - scroll) * 24;
    if (y < 42 || y + 21 >= height - 84) return;
    button(panelX + 10, y, panelW - 100, 21, label, () -> {});
    var field = new EditBox(font, panelX + panelW - 85, y + 2, 72, 18, Component.literal(label));
    field.setMaxLength(10);
    field.setValue(
        String.format(java.util.Locale.ROOT, "%.3f", value)
            .replaceFirst("0+$", "")
            .replaceFirst("\\.$", ""));
    field.setResponder(
        v -> {
          try {
            double d = Double.parseDouble(v);
            if (!Double.isFinite(d) || d < min || d > max) throw new NumberFormatException();
            change.accept(d);
            safePreview();
          } catch (NumberFormatException e) {
            notice = label + ": " + min + "–" + max;
          }
        });
    validators.add(
        () -> {
          try {
            double d = Double.parseDouble(field.getValue());
            if (!Double.isFinite(d) || d < min || d > max) throw new NumberFormatException();
          } catch (NumberFormatException e) {
            throw new IllegalArgumentException("Check " + label + " (" + min + "–" + max + ").");
          }
        });
    addRenderableWidget(field);
  }

  private void textField(String value, java.util.function.Consumer<String> change, int max) {
    int y = 42 + (rows++ - scroll) * 24;
    if (y < 42 || y + 21 >= height - 84) return;
    var field =
        new EditBox(font, panelX + 12, y + 2, panelW - 24, 18, Component.literal("Text input"));
    field.setMaxLength(max);
    field.setValue(value);
    field.setResponder(
        v -> {
          change.accept(v);
          safePreview();
        });
    addRenderableWidget(field);
  }

  private void palette() {
    int base = rows;
    rows += 2;
    int w = (panelW - 20) / 8;
    for (int i = 0; i < 16; i++) {
      int x = panelX + 10 + (i % 8) * w, y = 42 + (base + i / 8 - scroll) * 24, index = i;
      if (y < 42 || y + 21 >= height - 84) continue;
      button(
          x,
          y,
          w - 2,
          21,
          "",
          () -> {
            color = index;
            coatRgb = -1;
            if (tab == 0) {
              coatPreview = true;
              if (surfaceTarget != 0)
                draft = draft.withShoulder(surfaceTarget == 1 ? 1 : -1, color);
            }
          });
      swatches.add(new Swatch(x + 3, y + 3, RoadPaint.color(i), color == i));
    }
  }

  private void position() {
    number(
        "Position (blocks)",
        station * new RoadPath(source).length,
        0,
        new RoadPath(source).length,
        v -> {
          station = v / new RoadPath(source).length;
          if (tab == 2 && decalId != null) decalPreview = true;
          if (tab == 3) ensureCrossing();
        });
  }

  public void placementPreview(double at) {
    if (decalPreview && Math.abs(station - at) < 1e-9) return;
    station = at;
    decalPreview = true;
    safePreview();
  }

  private void loadDecal(RoadArtwork.Decal d) {
    decalId = d.id();
    symbol = d.symbol();
    lane = d.lane();
    station = d.station();
    scale = d.scale();
    color = d.color();
    rotation = d.rotation();
    lateral = d.lateral();
    spacing = d.spacing();
    reverse = d.reverse();
    text = d.text();
    vertical = d.vertical();
    allowClipping = d.allowClipping();
    decalPreview = true;
  }

  private void loadCrossing(RoadArtwork.Crossing c) {
    crossingId = c.id();
    crossingStyle = c.style();
    station = c.station();
    firstLane = c.firstLane();
    lastLane = c.lastLane();
    depth = c.depth();
    stripe = c.stripe();
    gap = c.gap();
    rotation = c.rotation();
    color = c.color();
    stopLine = c.stopLine();
    setback = c.setback();
    reverse = c.reverse();
    crossingPreview = true;
  }

  @Override
  protected void contents() {
    if (tab == 5) {
      row(
          "Open Decoration Roller…",
          () -> {
            commitLocal();
            minecraft.setScreen(new DecorationScreen(source, this, draft));
          });
      return;
    }
    if (tab != 2)
      row(
          "Selected lane: " + (lane + 1) + " / " + source.settings().maxLanes(),
          () -> {
            commitLocal();
            lane = (lane + 1) % source.settings().maxLanes();
            // Shoulder access belongs to the selected outside lane, never to stale UI
            // state.
            surfaceTarget = 0;
            coatRgb = -1;
            coatId = UUID.randomUUID();
            decalId = null;
            color = sampleColor(draft, lane, station);
          });
    if (tab == 0) {
      if (source.settings().surface().asphalt()) {
        row("Copy Material…", this::copyAsphaltMaterial);
        if (!draft.asphaltMaterial().isEmpty())
          row("Reset material (" + draft.asphaltMaterial() + ")",
              () -> draft = draft.withAsphaltMaterial(""));
      }
      row(
          "Paint target: "
              + (surfaceTarget == 0
                  ? "LANE"
                  : surfaceTarget == 1 ? "LEFT SHOULDER" : "RIGHT SHOULDER"),
          () -> {
            commitLocal();
            surfaceTarget = (surfaceTarget + 1) % 3;
            if (surfaceTarget == 1 && lane != source.settings().maxLanes() - 1) surfaceTarget = 2;
            if (surfaceTarget == 2 && lane != 0) surfaceTarget = 0;
          });
      palette();
      row(
          "Stage selected color",
          () -> {
            coatPreview = surfaceTarget == 0;
            if (surfaceTarget != 0) draft = draft.withShoulder(surfaceTarget == 1 ? 1 : -1, color);
          });
      row(
          "Paint whole anchor segment",
          () -> {
            from = 0;
            to = 1;
            coatPreview = true;
            coatId = UUID.randomUUID();
          });
      row(
          "Pick Point A then Point B…",
          () -> {
            commitLocal();
            PavementRoller.rangeScreen = this;
            PavementRoller.rangeStart = null;
            coatId = UUID.randomUUID();
            minecraft.setScreen(null);
            RoadController.status = "Choose paint start A on this road; then B. Backspace cancels.";
          });
      double length = new RoadPath(source).length;
      number(
          "Start (blocks)",
          from * length,
          0,
          length,
          v -> {
            from = v / length;
            coatPreview = true;
          });
      number(
          "End (blocks)",
          to * length,
          0,
          length,
          v -> {
            to = v / length;
            coatPreview = true;
          });
      row("Copy selected lane style", this::copyStyle);
      row(
          "Paste lane style",
          () -> {
            if (clipboard == null) throw new IllegalArgumentException("Copy a lane style first.");
            pasteStyle(clipboard);
          });
      row(
          "Reset selected lane paint",
          () -> {
            coatPreview = false;
            var a = draft.artwork();
            draft =
                draft
                    .withLaneColor(lane, -1)
                    .withArtwork(
                        new RoadArtwork(
                            a.coats().stream().filter(c -> c.lane() != lane).toList(),
                            a.decals(),
                            a.crossings()));
          });
    } else if (tab == 1) {
      for (int id : BoundaryMeshBuilder.ids(source.settings()))
        row(
            (boundaries.contains(id) ? "✓ " : "○ ")
                + BoundaryMeshBuilder.label(id, source.settings()),
            () -> {
              boundaryId = id;
              if (!boundaries.add(id)) boundaries.remove(id);
              line = draft.boundary(id, source.settings());
            });
      row(
          "Pattern: " + line.pattern(),
          () ->
              editLine(
                  new RoadPaint.Boundary(
                      RoadPaint.Pattern.values()[
                          (line.pattern().ordinal() + 1) % RoadPaint.Pattern.values().length],
                      line.rgb(),
                      line.width(),
                      line.dash(),
                      line.gap(),
                      line.separation(),
                      line.reverse(),
                      line.visible())));
      palette();
      row(
          "Use palette line color",
          () ->
              editLine(
                  new RoadPaint.Boundary(
                      line.pattern(),
                      RoadPaint.color(color) & 0xffffff,
                      line.width(),
                      line.dash(),
                      line.gap(),
                      line.separation(),
                      line.reverse(),
                      line.visible())));
      textField(
          String.format("%06X", line.rgb()),
          v -> {
            try {
              if (!v.matches("[0-9a-fA-F]{6}")) return;
              editLine(
                  new RoadPaint.Boundary(
                      line.pattern(),
                      Integer.parseInt(v, 16),
                      line.width(),
                      line.dash(),
                      line.gap(),
                      line.separation(),
                      line.reverse(),
                      line.visible()));
            } catch (Exception e) {
              notice = "Use six hexadecimal color digits.";
            }
          },
          6);
      number(
          "Stripe width",
          line.width(),
          .03,
          .5,
          v ->
              editLine(
                  new RoadPaint.Boundary(
                      line.pattern(),
                      line.rgb(),
                      v,
                      line.dash(),
                      line.gap(),
                      line.separation(),
                      line.reverse(),
                      line.visible())));
      number(
          "Dash length",
          line.dash(),
          .1,
          32,
          v ->
              editLine(
                  new RoadPaint.Boundary(
                      line.pattern(),
                      line.rgb(),
                      line.width(),
                      v,
                      line.gap(),
                      line.separation(),
                      line.reverse(),
                      line.visible())));
      number(
          "Dash spacing",
          line.gap(),
          .1,
          32,
          v ->
              editLine(
                  new RoadPaint.Boundary(
                      line.pattern(),
                      line.rgb(),
                      line.width(),
                      line.dash(),
                      v,
                      line.separation(),
                      line.reverse(),
                      line.visible())));
      number(
          "Double separation",
          line.separation(),
          .03,
          1,
          v ->
              editLine(
                  new RoadPaint.Boundary(
                      line.pattern(),
                      line.rgb(),
                      line.width(),
                      line.dash(),
                      line.gap(),
                      v,
                      line.reverse(),
                      line.visible())));
      row(
          "Reverse mixed stripe: " + line.reverse(),
          () ->
              editLine(
                  new RoadPaint.Boundary(
                      line.pattern(),
                      line.rgb(),
                      line.width(),
                      line.dash(),
                      line.gap(),
                      line.separation(),
                      !line.reverse(),
                      line.visible())));
      row(
          "Visible: " + line.visible(),
          () ->
              editLine(
                  new RoadPaint.Boundary(
                      line.pattern(),
                      line.rgb(),
                      line.width(),
                      line.dash(),
                      line.gap(),
                      line.separation(),
                      line.reverse(),
                      !line.visible())));
      row(
          "Delete selected marking sets",
          () ->
              editLine(
                  new RoadPaint.Boundary(
                      RoadPaint.Pattern.NONE,
                      line.rgb(),
                      line.width(),
                      line.dash(),
                      line.gap(),
                      line.separation(),
                      line.reverse(),
                      false)));
      row(
          "Reset selected marking sets",
          () -> {
            var b = new LinkedHashMap<>(draft.boundaries());
            boundaries.forEach(b::remove);
            draft = draft.withBoundaries(b);
            line = draft.boundary(boundaryId, source.settings());
          });
    } else if (tab == 2) {
      galleryControls();
      gallery();
      row(
          "New sticker at selected position",
          () -> {
            commitLocal();
            decalId = UUID.randomUUID();
            decalPreview = true;
          });
      if (decalId != null) {
        row("Editing: " + symbol.label(), () -> decalPreview = true);
        row(
            "Place / move on road…",
            () -> {
              stagedPaint();
              PavementRoller.placementScreen = this;
              safePreview();
              minecraft.setScreen(null);
              RoadController.status =
                  "Aim along the selected lane; click to stage, R to return. Backspace cancels.";
            });
        row(
            "Placement snap: " + (placementStep == 0 ? "Free" : placementStep + " blocks"),
            () -> placementStep = next(placementStep, .5, 1, 0));
        if (symbol.lettering())
          row(
              "Text layout: " + (vertical ? "VERTICAL" : "HORIZONTAL"),
              () -> {
                vertical = !vertical;
                decalPreview = true;
              });
        row(
            "Allow clipping: " + allowClipping,
            () -> {
              allowClipping = !allowClipping;
              decalPreview = true;
            });
        row(
            "Duplicate sticker",
            () -> {
              commitLocal();
              decalId = UUID.randomUUID();
              decalPreview = true;
            });
        row(
            "Align copies across all lanes",
            () -> {
              var art = stagedPaint().artwork();
              var d =
                  art.decals().stream()
                      .filter(v -> v.id().equals(decalId))
                      .findFirst()
                      .orElseThrow();
              for (int i = 0; i < source.settings().maxLanes(); i++)
                if (i != lane) art = art.withDecal(d.at(UUID.randomUUID(), i, station));
              draft = draft.withArtwork(art);
              decalPreview = true;
            });
        palette();
        position();
        if (symbol.lettering()) textField(text, v -> text = v, 64);
        number(
            "Scale",
            scale,
            .25,
            2,
            v -> {
              scale = v;
              decalPreview = true;
            });
        number(
            "Rotation (degrees)",
            rotation,
            -180,
            180,
            v -> {
              rotation = v;
              decalPreview = true;
            });
        number(
            "Side offset",
            lateral,
            -8,
            8,
            v -> {
              lateral = v;
              decalPreview = true;
            });
        if (symbol.lettering())
          number(
              "Character spacing",
              spacing,
              0,
              2,
              v -> {
                spacing = v;
                decalPreview = true;
              });
        row(
            "Reverse travel alignment: " + reverse,
            () -> {
              reverse = !reverse;
              decalPreview = true;
            });
        row(
            "Delete this sticker",
            () -> {
              draft = draft.withArtwork(draft.artwork().without(decalId));
              decalId = null;
              decalPreview = false;
            });
      }
    } else if (tab == 3) {
      row(
          "Style: " + crossingStyle.name().replace('_', ' '),
          () -> {
            crossingStyle = RoadArtwork.CrossingStyle.values()[(crossingStyle.ordinal() + 1) % 4];
            ensureCrossing();
          });
      row(
          "New crosswalk at selected position",
          () -> {
            commitLocal();
            crossingId = UUID.randomUUID();
            crossingPreview = true;
          });
      row(
          "Crossing lanes: " + (firstLane + 1) + "–" + (lastLane + 1),
          () -> {
            firstLane = firstLane == 0 ? lane : 0;
            lastLane = firstLane == 0 ? source.settings().maxLanes() - 1 : lane;
            ensureCrossing();
          });
      row(
          "First lane: " + (firstLane + 1),
          () -> {
            firstLane = (firstLane + 1) % (lastLane + 1);
            ensureCrossing();
          });
      row(
          "Last lane: " + (lastLane + 1),
          () -> {
            lastLane = lastLane + 1 >= source.settings().maxLanes() ? firstLane : lastLane + 1;
            ensureCrossing();
          });
      palette();
      position();
      number(
          "Crossing depth",
          depth,
          1,
          8,
          v -> {
            depth = v;
            ensureCrossing();
          });
      number(
          "Stripe width",
          stripe,
          .1,
          2,
          v -> {
            stripe = v;
            ensureCrossing();
          });
      number(
          "Stripe gap",
          gap,
          .1,
          3,
          v -> {
            gap = v;
            ensureCrossing();
          });
      number(
          "Rotation (degrees)",
          rotation,
          -45,
          45,
          v -> {
            rotation = v;
            ensureCrossing();
          });
      row(
          "Stop line: " + stopLine,
          () -> {
            stopLine = !stopLine;
            ensureCrossing();
          });
      number(
          "Stop line setback",
          setback,
          .5,
          16,
          v -> {
            setback = v;
            ensureCrossing();
          });
      row(
          "Stop approach side: " + (reverse ? "B" : "A"),
          () -> {
            reverse = !reverse;
            ensureCrossing();
          });
      if (crossingId != null)
        row(
            "Delete this crossing + stop line",
            () -> {
              draft = draft.withArtwork(draft.artwork().without(crossingId));
              crossingId = null;
              crossingPreview = false;
            });
    } else {
      row("Preset name", () -> {});
      textField(presetName, v -> presetName = v, 32);
      row(
          "Save current lane style + templates",
          () -> {
            var data = preset();
            PaintPresets.save(presetName, data)
                .whenComplete(
                    (v, e) ->
                        minecraft.execute(
                            () ->
                                notice =
                                    e == null
                                        ? "Preset saved."
                                        : "Could not save"
                                            + " preset: "
                                            + e.getCause().getMessage()));
          });
      row(
          "Load named preset into preview",
          () ->
              PaintPresets.load(presetName)
                  .whenComplete(
                      (v, e) ->
                          minecraft.execute(
                              () -> {
                                if (minecraft.screen != this) return;
                                if (e != null) notice = "Could not load" + " preset.";
                                else {
                                  try {
                                    pasteStyle(v);
                                    rebuildWidgets();
                                    safePreview();
                                  } catch (Exception x) {
                                    notice = x.getMessage();
                                  }
                                }
                              })));
      row("Copy selected lane style", this::copyStyle);
      row(
          "Paste lane style",
          () -> {
            if (clipboard == null) throw new IllegalArgumentException("Copy a lane first.");
            pasteStyle(clipboard);
          });
      row(
          "Reset this editing session",
          () -> {
            draft = source.paint();
            coatPreview = decalPreview = crossingPreview = false;
          });
      row(
          "Redo last Roller edit",
          () -> {
            FourTools.history("REDO");
            onClose();
          });
    }
  }

  private void editLine(RoadPaint.Boundary value) {
    if (boundaries.isEmpty()) throw new IllegalArgumentException("Select a marking set first.");
    line = value;
    var b = new LinkedHashMap<>(draft.boundaries());
    for (int id : boundaries) b.put(id, value);
    draft = draft.withBoundaries(b);
  }

  private void ensureCrossing() {
    if (crossingId == null) crossingId = UUID.randomUUID();
    crossingPreview = true;
  }

  public void rangePreview(double a, double b) {
    if (Math.abs(a - b) < 1e-6) return;
    from = Math.min(a, b);
    to = Math.max(a, b);
    coatPreview = true;
    surfaceTarget = 0;
    safePreview();
  }

  private CompoundTag preset() {
    var t = new CompoundTag();
    t.put("paint", RoadCodec.paint(stagedPaint()));
    t.put("settings", RoadCodec.settings(source.settings()));
    t.putInt("lane", lane);
    t.putInt("lanes", source.settings().maxLanes());
    t.putDouble("station", station);
    t.putInt("color", color);
    t.putInt(
        "rgb",
        stagedPaint()
                .laneColor(lane, RoadMeshBuilder.surfaceColor(source.settings().surface()), station)
            & 0xffffff);
    return t;
  }

  private void copyStyle() {
    clipboard = preset();
    notice = "Copied lane surface and its two boundaries; decorations excluded.";
  }

  private void pasteStyle(CompoundTag data) {
    commitLocal();
    var paint = RoadCodec.paint(data.getCompound("paint"));
    int other = data.getInt("lane"), n = data.getInt("lanes");
    if (other < 0 || other >= n || n > 10)
      throw new IllegalArgumentException("Invalid lane preset.");
    color = sampleColor(paint, other, data.getDouble("station"));
    coatRgb = data.contains("rgb") ? data.getInt("rgb") : -1;
    coatId = UUID.randomUUID();
    from = 0;
    to = 1;
    coatPreview = true;
    var b = new LinkedHashMap<>(draft.boundaries());
    int[] src = {other == 0 ? -2 : other, other + 1 == n ? -1 : other + 1};
    int[] dst = {lane == 0 ? -2 : lane, lane + 1 == source.settings().maxLanes() ? -1 : lane + 1};
    for (int i = 0; i < 2; i++) {
      var style =
          paint.boundary(
              src[i],
              data.contains("settings")
                  ? RoadCodec.settings(data.getCompound("settings"))
                  : RoadSettings.defaults());
      b.put(dst[i], style);
    }
    draft = draft.withBoundaries(b);
    // Templates are intentionally separate from paint application; select them in their tabs.
    if (!paint.artwork().decals().isEmpty()) {
      var d = paint.artwork().decals().getLast();
      symbol = d.symbol();
      text = d.text();
      vertical = d.vertical();
      allowClipping = d.allowClipping();
      scale = d.scale();
      spacing = d.spacing();
      vertical = d.vertical();
      allowClipping = d.allowClipping();
    }
    if (!paint.artwork().crossings().isEmpty()) {
      var c = paint.artwork().crossings().getLast();
      crossingStyle = c.style();
      depth = c.depth();
      stripe = c.stripe();
      gap = c.gap();
      setback = c.setback();
    }
  }

  private void galleryControls() {
    int y = 42 + (rows++ - scroll) * 24;
    if (y >= 42 && y + 21 < height - 84) {
      int half = (panelW - 22) / 2;
      button(
          panelX + 10,
          y,
          half,
          21,
          "Lane " + (lane + 1) + "/" + source.settings().maxLanes(),
          () -> {
            commitLocal();
            lane = (lane + 1) % source.settings().maxLanes();
            surfaceTarget = 0;
            coatRgb = -1;
            coatId = UUID.randomUUID();
            decalId = null;
            color = sampleColor(draft, lane, station);
          });
      button(
          panelX + 12 + half,
          y,
          half,
          21,
          "Category: " + new String[] {"All", "Arrows", "Lettering", "Symbols"}[category],
          () -> {
            category = (category + 1) % 4;
            page = 0;
            scroll = 0;
          });
    }
    y = 42 + (rows++ - scroll) * 24;
    if (y >= 42 && y + 21 < height - 84) {
      var field =
          new EditBox(
              font, panelX + 12, y + 2, panelW - 86, 18, Component.literal("Search stickers"));
      field.setMaxLength(32);
      field.setValue(query);
      field.setResponder(v -> query = v);
      addRenderableWidget(field);
      button(
          panelX + panelW - 68,
          y,
          58,
          21,
          "Search",
          () -> {
            page = 0;
            scroll = 0;
          });
    }
  }

  private void gallery() {
    var choices =
        Arrays.stream(RoadArtwork.Symbol.values())
            .filter(
                s ->
                    category == 0
                        || category == 1 && s.arrow()
                        || category == 2 && s.lettering()
                        || category == 3 && !s.arrow() && !s.lettering())
            .filter(s -> s.label().contains(query.toUpperCase(java.util.Locale.ROOT)))
            .toList();
    // Put paging before the cards: it stays reachable even at GUI scale 4 / 1080p.
    var layout = GalleryLayout.fit(height, rows + 1, choices.size());
    int pages = layout.pageCount(), pageSize = layout.pageSize();
    page = Math.clamp(page, 0, pages - 1);
    int pagerY = 42 + (rows++ - scroll) * 24;
    if (pagerY >= 42 && pagerY + 21 < height - 84) {
      button(
          panelX + 10,
          pagerY,
          25,
          21,
          "<",
          () -> {
            page = (page + pages - 1) % pages;
            scroll = 0;
          });
      button(
          panelX + 37,
          pagerY,
          panelW - 74,
          21,
          "Gallery page " + (page + 1) + "/" + pages,
          () -> {
            page = (page + 1) % pages;
            scroll = 0;
          });
      button(
          panelX + panelW - 35,
          pagerY,
          25,
          21,
          ">",
          () -> {
            page = (page + 1) % pages;
            scroll = 0;
          });
    }
    if (choices.isEmpty()) {
      row("No matching stickers", () -> {});
      row(
          "Clear search",
          () -> {
            query = "";
            page = 0;
            scroll = 0;
          });
      return;
    }
    int base = rows;
    rows += ((pageSize + 2) / 3) * layout.rowUnits();
    int w = (panelW - 20) / 3;
    for (int i = page * pageSize; i < Math.min(choices.size(), page * pageSize + pageSize); i++) {
      var choice = choices.get(i);
      int at = i - page * pageSize,
          x = panelX + 10 + at % 3 * w,
          y = 42 + (base + at / 3 * layout.rowUnits() - scroll) * 24;
      if (y < 42 || y + layout.tileHeight() >= height - 84) continue;
      addRenderableWidget(
          new SymbolTile(
              x,
              y,
              w - 3,
              layout.tileHeight(),
              choice,
              () -> {
                commitLocal();
                symbol = choice;
                allowClipping = false;
                decalId = UUID.randomUUID();
                decalPreview = true;
                if (symbol == RoadArtwork.Symbol.NUMBER && !text.matches("[0-9]{1,16}"))
                  text = "25";
                if (symbol == RoadArtwork.Symbol.TEXT && text.equals("25")) text = "STOP";
                rebuildWidgets();
                safePreview();
              }));
    }
  }

  private final class SymbolTile extends Button {
    private final RoadArtwork.Symbol choice;

    SymbolTile(int x, int y, int w, int h, RoadArtwork.Symbol choice, Runnable action) {
      super(
          x,
          y,
          w,
          h,
          Component.literal(choice.label()),
          b -> {
            try {
              action.run();
            } catch (IllegalArgumentException e) {
              notice = e.getMessage();
            }
          },
          DEFAULT_NARRATION);
      this.choice = choice;
    }

    @Override
    protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
      g.fill(
          getX(),
          getY(),
          getX() + width,
          getY() + height,
          choice == symbol ? 0xff376d90 : isHoveredOrFocused() ? 0xff2a4b64 : 0xff192b3a);
      int iconHeight = Math.max(12, height - 25);
      int iconWidth = Math.min(24, Math.max(8, iconHeight / 2));
      try {
        for (var r :
            PavementAtlas.shape(
                choice,
                choice == symbol
                    ? text
                    : choice == RoadArtwork.Symbol.NUMBER
                        ? "25"
                        : choice == RoadArtwork.Symbol.TEXT ? "TEXT" : "",
                choice == symbol ? spacing : .2,
                choice == symbol && vertical))
          g.fill(
              getX() + width / 2 - iconWidth / 2 + (int) Math.round(r.x() * iconWidth),
              getY() + 4 + (int) Math.round(r.y() * iconHeight),
              getX() + width / 2 - iconWidth / 2 + (int) Math.ceil((r.x() + r.width()) * iconWidth),
              getY() + 4 + (int) Math.ceil((r.y() + r.height()) * iconHeight),
              0xfff4f4ed);
      } catch (IllegalArgumentException ignored) {
      }
      var label = font.split(Component.literal(choice.label()), width - 4);
      int y = getY() + height - 18;
      for (var l : label) {
        g.drawCenteredString(font, l, getX() + width / 2, y, 0xffe4edf5);
        y += 8;
      }
    }
  }

  @Override
  public void render(GuiGraphics g, int x, int y, float pt) {
    super.render(g, x, y, pt);
    for (var s : swatches) {
      g.fill(s.x(), s.y(), s.x() + 16, s.y() + 14, s.rgb());
      if (s.selected()) g.drawString(font, "✓", s.x() + 3, s.y() + 2, 0xff000000, false);
    }
  }

  @Override
  protected void apply() {
    validators.forEach(Runnable::run);
    var paint = stagedPaint();
    paint.artwork().fits(source.settings().maxLanes());
    for (var d : paint.artwork().decals())
      if (!d.allowClipping()) {
        String invalid = DecalPlacement.invalid(source, d);
        if (!invalid.isBlank()) throw new IllegalArgumentException(invalid);
      }
    var command = new CompoundTag();
    command.putString("op", "TOOL_EDIT");
    command.putString("action", "PAINT");
    command.putUUID("id", source.id());
    command.putLong("revision", source.revision());
    command.put("paint", RoadCodec.paint(paint));
    FourTools.send(command);
    onClose();
  }

  @Override
  protected void undo() {
    FourTools.history("UNDO");
    onClose();
  }

  @Override
  public void onClose() {
    PavementRoller.placementScreen = null;
    PavementRoller.rangeScreen = null;
    PavementRoller.rangeStart = null;
    super.onClose();
  }
}
