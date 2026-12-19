package dev.jonny.createroads.client;

import dev.jonny.createroads.module.*;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/** Staged native editor; only Apply sends a single atomic road + module edit. */
public final class RoadDetailsScreen extends Screen {
  private final RoadSpline selected = RoadController.selectedRoad();
  private RoadSettings staged = RoadController.settings;
  private boolean arrows = staged.junctionMarkings().arrows(),
      stops = staged.junctionMarkings().stopLines(),
      crosswalks = staged.junctionMarkings().crosswalks();
  private int laneChild;
  private int page, x, y, w, panelHeight, rowStep, controlsTop, notesTop;
  private int trafficRadius = 64;

  public RoadDetailsScreen() {
    super(Component.literal("Road Details"));
  }

  private boolean canModule() {
    return selected != null && RoadController.draft.isEmpty();
  }

  private static double next(double v, double... values) {
    for (int i = 0; i < values.length; i++)
      if (values[i] == v) return values[(i + 1) % values.length];
    return values[0];
  }

  private static String on(boolean b) {
    return b ? "On" : "Off";
  }

  private void button(int row, int col, String text, Runnable action, boolean active) {
    int bw = (w - 30) / 2;
    var b =
        Button.builder(
                Component.literal(text),
                b0 -> {
                  action.run();
                  rebuildWidgets();
                })
            .bounds(x + 10 + col * (bw + 10), y + controlsTop + row * rowStep, bw, 20)
            .build();
    b.active = active;
    addRenderableWidget(b);
  }

  @Override
  public boolean isPauseScreen() {
    return false;
  }

  @Override
  protected void init() {
    w = Math.min(460, width - 12);
    x = (width - w) / 2;
    panelHeight = Math.min(276, height - 8);
    y = Math.max(4, (height - panelHeight) / 2);
    rowStep = height < 290 ? 20 : 26;
    controlsTop = height < 290 ? 54 : 64;
    notesTop = Math.min(174, panelHeight - 98);
    String[] tabs = {"Paint", "Attachments", "Lane group", "Traffic"};
    int[] pages = {0, 1, 3, 4};
    for (int i = 0; i < tabs.length; i++) {
      final int n = pages[i];
      addRenderableWidget(
          Button.builder(
                  Component.literal(tabs[i]),
                  b -> {
                    page = n;
                    rebuildWidgets();
                  })
              .bounds(x + 10 + i * ((w - 20) / 4), y + 30, (w - 24) / 4, 20)
              .build());
    }
    if (page == 0) {
      button(0, 0, "Lane arrows: " + on(arrows), () -> arrows = !arrows, true);
      button(0, 1, "White stop lines: " + on(stops), () -> stops = !stops, true);
      button(1, 0, "Zebra crossings: " + on(crosswalks), () -> crosswalks = !crosswalks, true);
    } else if (page == 4) {
      button(
          0,
          0,
          "Traffic: "
              + (staged.trafficSide() == RoadSettings.TrafficSide.RIGHT
                  ? "Right-hand"
                  : "Left-hand"),
          () ->
              staged =
                  staged.withTrafficSide(
                      staged.trafficSide() == RoadSettings.TrafficSide.RIGHT
                          ? RoadSettings.TrafficSide.LEFT
                          : RoadSettings.TrafficSide.RIGHT),
          !RoadController.pending);
      button(
          0,
          1,
          "Radius: " + trafficRadius + " blocks",
          () -> trafficRadius = (int) next(trafficRadius, 16, 32, 64, 128),
          !RoadController.pending);
      button(
          1,
          0,
          "Convert nearby splines",
          () -> RoadController.bulkTraffic(staged.trafficSide(), trafficRadius),
          !RoadController.conversionPending && RoadController.draft.isEmpty());
      button(
          1,
          1,
          "Cancel conversion",
          RoadController::cancelQueued,
          RoadController.conversionPending);
      button(
          2,
          0,
          "HUD progress: " + on(RoadController.showJobHud),
          () -> RoadController.showJobHud = !RoadController.showJobHud,
          true);
      button(
          2,
          1,
          "Flow: " + (staged.flow() == 0 && staged.lanes() > 1 ? "Two-way" : "One-way"),
          () ->
              staged =
                  staged.withProfile(
                      staged.flow() == 0 ? 1 : 0, staged.lanes(), staged.transitionLength()),
          !RoadController.pending);
      button(
          3,
          0,
          "Reverse one-way direction",
          () ->
              staged =
                  staged.withProfile(
                      staged.flow() == -1 ? 1 : -1, staged.endLanes(), staged.transitionLength()),
          !RoadController.pending);
    } else {
      button(
          0,
          0,
          "Lanes: " + staged.lanes(),
          () -> {
            var s = staged;
            staged =
                new RoadSettings(
                        (int) next(s.lanes(), 2, 4, 6, 8),
                        s.laneWidth(),
                        s.shoulder(),
                        s.surface(),
                        s.centerMarkings(),
                        s.edgeMarkings(),
                        s.grid(),
                        s.yawStep(),
                        s.verticalGrid(),
                        s.elevation(),
                        s.speedLimit(),
                        s.junctionMarkings(),
                        s.trafficSide())
                    .withProfile(
                        s.flow(),
                        s.transitioning() ? s.endLanes() : (int) next(s.lanes(), 2, 4, 6, 8),
                        s.transitionLength());
          },
          true);
    }
    if (page == 3) {
      int count = selected == null ? staged.lanes() : selected.settings().maxLanes();
      laneChild = Math.clamp(laneChild, 0, count - 1);
      button(
          0,
          1,
          "Child lane: " + (laneChild + 1),
          () -> laneChild = (laneChild + 1) % count,
          selected != null);
      button(
          1, 1, "Merge / Split…", () -> minecraft.setScreen(new MergeSplitScreen()), canModule());
      button(
          2,
          0,
          "Select next stacked deck",
          () -> {
            RoadController.cycleDeck();
            minecraft.setScreen(null);
          },
          selected != null);
    }
    addRenderableWidget(
        Button.builder(
                Component.literal("Apply"),
                b -> {
                  staged = staged.withJunctionMarkings(new RoadMarkings(arrows, stops, crosswalks));
                  RoadController.applySettings(staged);
                  minecraft.setScreen(null);
                })
            .bounds(x + 10, y + panelHeight - 34, (w - 40) / 3, 20)
            .build());
    addRenderableWidget(
        Button.builder(Component.literal("Cancel"), b -> onClose())
            .bounds(x + 20 + (w - 40) / 3, y + panelHeight - 34, (w - 40) / 3, 20)
            .build());
    addRenderableWidget(
        Button.builder(
                Component.literal("Reset"),
                b -> {
                  arrows = stops = crosswalks = true;
                  staged = staged.withTrafficSide(RoadSettings.TrafficSide.RIGHT);
                  trafficRadius = 64;
                  rebuildWidgets();
                })
            .bounds(x + 30 + 2 * ((w - 40) / 3), y + panelHeight - 34, (w - 40) / 3, 20)
            .build());
  }

  private int wasPending;

  @Override
  public void tick() {
    super.tick();
    int state = (RoadController.pending ? 1 : 0) | (RoadController.conversionPending ? 2 : 0);
    if (wasPending != state) {
      wasPending = state;
      rebuildWidgets();
    }
  }

  @Override
  public void onClose() {
    minecraft.setScreen(new HammerScreen(RoadController.selectedRoad()));
  }

  @Override
  public void render(GuiGraphics g, int mx, int my, float partial) {
    renderBackground(g, mx, my, partial);
    g.fill(x, y, x + w, y + panelHeight - 4, 0xee181c22);
    g.fill(x, y, x + w, y + 3, 0xffc9a35c);
    g.drawString(font, "CREATE: ROADS / DETAILS", x + 12, y + 12, 0xffedcf8d);
    String[] notes =
        page == 0
            ? new String[] {
              "Automatic paint follows connected approaches.",
              "Switches affect this road at its intersections.",
              "Stop bars precede crossings on incoming lanes."
            }
            : page == 1
                ? new String[] {
                  "Tunnel and overpass settings are in the Paint Roller.",
                  "Configure roadside and tunnel lights there too.",
                  "Existing attachments keep their saved settings."
                }
                : page == 2
                    ? new String[] {
                      "Structural deck; place rails with the Paint Roller.",
                      "Piers avoid roads and use measured terrain.",
                      "Lower and elevated roads remain separate."
                    }
                    : page == 4
                        ? new String[] {
                          "Apply changes this road or future construction.",
                          "Nearby converts whole splines touching the radius.",
                          "Only your roads, or all eligible roads for an operator.",
                          "Cancel keeps already completed batches."
                        }
                        : new String[] {
                          staged.lanes() >= 2
                              ? "1 center parent + " + staged.lanes() + " lane children"
                              : "Single-lane road follows its center spline.",
                          "Parent edits move every lane child together.",
                          "Child IDs and travel directions persist.",
                          "K cycles overlapping decks along your view."
                        };
    for (int i = 0; i < notes.length; i++)
      g.drawString(font, notes[i], x + 12, y + notesTop + i * 13, 0xffb8c7ca);

    if (page == 4)
      g.drawString(
          font,
          RoadController.conversionStatus.length() > 65
              ? RoadController.conversionStatus.substring(0, 65)
              : RoadController.conversionStatus,
          x + 12,
          y + notesTop - 17,
          0xff81d9cb);
    for (var widget : renderables) widget.render(g, mx, my, partial);
  }
}
