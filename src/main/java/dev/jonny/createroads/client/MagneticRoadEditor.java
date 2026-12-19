package dev.jonny.createroads.client;

import dev.jonny.createroads.magnetic.MagneticTrack;
import java.util.*;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.magnetic.MagneticNetwork;
import net.minecraft.world.item.DyeColor;

import net.minecraft.client.Minecraft;

final class MagneticRoadEditor {
  private final ConstructionScreen screen;
  private final MagneticTools.Tool tool;
  private final MagneticTools.Pick pick;
  private final MagneticTrack track;
  private MagneticTrack.Port start,end;
  private boolean startAnchor = true;
  private double width, from,to, trimFrom,trimTo;
  private int lanes, color, boost, endLanes, alignment;
  private double taper;
  private int boostMask, boostCursor;
  private MagneticTrack lastInset;
  private long lastInsetRevision = -1;
  final List<RoadModule> decorations;
  private boolean dividers, legacy, extraForward;
  private MagneticTrack.Marking medianMarking, dividerMarking;
  private double shoulder;
  private boolean grated;
  private int gratingColor, markingBandColor;
  private int edgeColor, medianColor, dividerColor, shoulderEdgeColor, shoulderSteelColor;

  MagneticRoadEditor(ConstructionScreen screen, MagneticTools.Tool tool, MagneticTools.Pick pick) {
    this.screen = screen;
    this.tool = tool;
    this.pick = pick;
    track = pick.track();
    start = track.start;
    end = track.end;
    width = track.width;
    shoulder = track.style.shoulder();
    lanes = track.style.lanes();
    endLanes = track.style.endLanes();
    alignment = track.style.alignment();
    taper = track.style.taper();
    decorations = new ArrayList<>(track.style.decorations());
    color = track.style.color();
    grated = track.style.grated();
    gratingColor = track.style.colors().grating();
    markingBandColor = track.style.colors().markingBands();
    edgeColor = track.style.colors().edge();
    shoulderEdgeColor = track.style.colors().shoulderEdge();
    shoulderSteelColor = track.style.colors().shoulderSteel();
    medianColor = track.style.colors().median();
    dividerColor = track.style.colors().divider();
    dividers = track.style.dividers();
    extraForward = track.style.extraForward();
    medianMarking = track.style.medianMarking();
    dividerMarking = track.style.dividerMarking();
    legacy = track.style.legacyBoost();
    var pad = track.style.boost();
    boost = pad == null ? -2 : pad.lane();
    boostMask = pad == null ? 0 : pad.laneMask();
    from = pad == null ? 0 : pad.from();
    to = pad == null ? 1 : pad.to();
    trimFrom = track.trimFrom;
    trimTo = track.trimTo;
  }

  record Palette(int deck, MagneticTrack.Colors colors) {}

  UUID roadId() { return track.id; }

  Palette palette() { return new Palette(color, staged().style.colors()); }

  void palette(Palette palette) {
    var colors = palette.colors();
    regularColors(palette.deck(), colors.shoulderSteel(), colors.median(), colors.divider(), colors.edge());
    shoulderEdgeColor = colors.shoulderEdge();
    gratingColor = colors.grating();
    markingBandColor = colors.markingBands();
  }

  void regularColors(int deck,int steel,int median,int divider,int edge) {
    color = deck;
    shoulderSteelColor = steel;
    medianColor = median;
    dividerColor = divider;
    edgeColor = edge;
  }

  String summary() {
    return String.format(Locale.ROOT,"Magnetic road · %.1f m · %d lane(s)",track.length,lanes);
  }

  void contents() {
    switch(tool) {
      case HAMMER -> hammer();
      case WAND -> {
        if (screen.tab == 0) {
          screen.row("Delete selected link…", () -> MagneticTools.confirmDelete(track,screen));
        } else {
          screen.row("Copy magnetic style", () -> { MagneticTools.copy(track); screen.notice = "Magnetic style copied."; });
          screen.row("Paste style to selected link", () -> { MagneticTools.paste(track); screen.onClose(); });
        }
      }
      case AXE -> {
        if (screen.tab == 1) remove();
        else {
          screen.row("Trim start here · " + percent(trimFrom), () -> trimFrom = absolute(pick.unit()));
          screen.row("Trim end here · " + percent(trimTo), () -> trimTo = absolute(pick.unit()));
          screen.row("Reset trim", () -> { trimFrom = 0; trimTo = 1; });
        }
      }
      case ROLLER -> {
        screen.row("Divider lines: " + (dividers ? "On" : "Off"), () -> dividers = !dividers);
        screen.row("Deck tint: " + (color < 0 ? "Steel" : DyeColor.byId(color).getName()),
            () -> color = color == 15 ? -1 : color + 1);
      }
    }
  }

  private void hammer() {
    switch(screen.tab) {
      case 0 -> {
        var hammer = (ConstructionScreen) screen;
        screen.row("Road type · Magnetic", () -> screen.notice = "Connecting ground and magnetic anchors adds a transition.");
        hammer.number("Lane count", lanes, 1, 16, 1, value -> {
          double laneWidth = width / lanes;
          int count = (int)Math.round(value);
          if (endLanes == lanes) endLanes = count;
          lanes = count;
          width = Math.max(2, lanes * laneWidth);
          if (boost >= Math.max(lanes,endLanes)) boost = Math.max(lanes,endLanes)-1;
        });
        hammer.number("Lane width", width / lanes, 2, 6, .25, value -> width = lanes * value);
        if (lanes == endLanes && lanes > 1 && lanes % 2 == 1)
          screen.row("Extra lane: " + (extraForward ? "A → B" : "B → A"), () -> extraForward = !extraForward);
        hammer.number("Shoulder width", shoulder, 0, 3, .25, value -> shoulder = value);
        hammer.number("End lanes", endLanes, 1, 16, 1, value -> {
          endLanes = (int)Math.round(value);
          if (boost >= Math.max(lanes,endLanes)) boost = Math.max(lanes,endLanes)-1;
        });
        if (endLanes != lanes) {
          screen.row("Lane alignment: " + (alignment == -2 ? "Left" : alignment == 2 ? "Right" : "Centered"),
              () -> alignment = alignment == 1 ? -2 : alignment == -2 ? 2 : 1);
          screen.row("Transition length: " + taper, () -> taper = ToolPanelScreen.next(taper, 12, 24, 32, 48, 64, 96));
        }
        boolean editingBuilt = track.id.getLeastSignificantBits() != 0 || track.id.getMostSignificantBits() != 0;
        if (editingBuilt) remove();
        var linked = editingBuilt ? MagneticNetwork.exits(Minecraft.getInstance().level, track).stream()
            .map(exit -> exit.track()).distinct().toList() : List.<MagneticTrack>of();
        for (int i = 0; i < linked.size(); i++) {
          var target = linked.get(i);
          screen.row("Edit connected segment " + (i + 1), () ->
              Minecraft.getInstance().setScreen(HammerScreen.forMagnetic(new MagneticTools.Pick(target, .5, 0))));
        }
      }
      case 1 -> {
        screen.row("Deck finish: " + (grated ? "Steel grating" : "Solid steel"), () -> grated = !grated);
        if (grated) {
          swatch("Grating steel",gratingColor,"Default",dye -> gratingColor = dye);
          swatch("Marking bands",markingBandColor,"Default",dye -> markingBandColor = dye);
        } else swatch("Deck tint",color,"Steel",dye -> color = dye);
        swatch(shoulder > 0 ? "Lane edge LEDs" : "Edge LEDs",edgeColor,"Cyan",dye -> edgeColor = dye);
        if (shoulder > 0) {
          swatch("Shoulder edge LEDs",shoulderEdgeColor,"Cyan",dye -> shoulderEdgeColor = dye);
          swatch("Shoulder steel",shoulderSteelColor,"Dark steel",dye -> shoulderSteelColor = dye);
        }
        screen.row("Reset colors", () -> color = edgeColor = medianColor = dividerColor = shoulderEdgeColor = shoulderSteelColor = gratingColor = markingBandColor = -1);
        screen.row("Boost: " + (legacy ? "Existing automatic bands"
            : boostMask != 0 ? Integer.bitCount(boostMask) + " lanes selected"
            : boost == -2 ? "Off" : boost == -1 ? "Full width" : "Lane " + (boost+1)), () -> {
          legacy = false;
          boostMask = 0;
          boost = boost == -2 ? -1 : -2;
        });
        int count = Math.max(lanes,endLanes);
        boostCursor = Math.min(boostCursor,count-1);
        screen.row("Select boost lane " + (boostCursor+1), () -> boostCursor = (boostCursor+1)%count);
        screen.row("Toggle lane " + (boostCursor+1), () -> {
          legacy = false;
          if (boostMask == 0 && boost >= 0) boostMask = 1 << boost;
          boostMask ^= 1 << boostCursor;
          boost = boostMask != 0 ? -1 : -2;
        });
        if (boost >= -1) {
          screen.row("Start " + percent(from) + " · pick on deck", () -> choose(true));
          screen.row("End " + percent(to) + " · pick on deck", () -> choose(false));
          screen.row("Full segment", () -> {from = 0; to = 1;});
        }
      }
      case 2 -> {
        if (Math.max(lanes,endLanes) > 1) {
          swatch("Median color",medianColor,"Yellow",dye -> medianColor = dye);
          if (Math.max(lanes,endLanes) > 2)
            swatch("Divider color",dividerColor,"White",dye -> dividerColor = dye);
          screen.row("Lane markings: " + (dividers ? "On" : "Off"), () -> dividers = !dividers);
          if (dividers) {
            screen.row("Median: " + medianMarking.label, () -> medianMarking = medianMarking.next());
            if (Math.max(lanes,endLanes) > 2)
              screen.row("Dividers: " + dividerMarking.label, () -> dividerMarking = dividerMarking.next());
          }
        }
      }
      default -> {}
    }
  }

  void traffic() {
    screen.row("Magnetic junctions", () -> screen.notice = "Use the Hammer to connect another branch to a shared anchor.");
    screen.row("Median crossing", () -> screen.notice = "Vehicles may change lanes within their current travel direction.");
  }

  private void swatch(String label, int dye, String fallback, java.util.function.IntConsumer select) {
    screen.row(label + ": " + (dye < 0 ? fallback : DyeColor.byId(dye).getName()), () ->
        Minecraft.getInstance().setScreen(new RoadPaletteScreen(screen,dye,true,value -> {
          select.accept(value);
          changed();
        })));
  }

  private void remove() { screen.row("Remove magnetic link…", () -> MagneticTools.confirmDelete(track,screen)); }

  private void orient(int yaw,int pitch,int roll) {
    var p = startAnchor ? start : end;
    var next = new MagneticTrack.Port(p.anchor(), p.mount(), (p.yaw()+yaw)%360,
        Math.clamp(p.pitch()+pitch,-90,90),Math.clamp(p.roll()+roll,-720,720),p.magnetic());
    if (startAnchor) start = next;
    else end = next;
  }

  private void choose(boolean first) {
    MagneticTools.chooseStation(track.id, unit -> {
      if (first) from = Math.min(unit, to-.01);
      else to = Math.max(unit, from+.01);
      Minecraft.getInstance().setScreen(screen);
    });
  }

  private static String percent(double unit) { return Math.round(unit*100)+"%"; }
  private double absolute(double unit) { return track.trimFrom + unit * (track.trimTo - track.trimFrom); }

  double defaultLaneWidth() { return width/Math.max(1,lanes); }

  MagneticTrack.Style defaultStyle() {
    return staged().style;
  }

  private MagneticTrack staged() {
    int selected = boostMask & ((1 << Math.max(lanes,endLanes))-1);
    var pad = boost < -1 || boostMask != 0 && selected == 0 ? null
        : new MagneticTrack.Boost(from,to,boost,selected);
    return track.update(start,end,width,new MagneticTrack.Style(lanes, color, dividers, pad, legacy, endLanes,
        alignment, taper, decorations, shoulder, medianMarking, dividerMarking, extraForward,
        new MagneticTrack.Colors(edgeColor,medianColor,dividerColor,shoulderEdgeColor,shoulderSteelColor,gratingColor,markingBandColor),grated),
        trimFrom,trimTo);
  }

  void changed() {
    try {
      var draft = staged();
      boolean edited = !start.equals(track.start) || !end.equals(track.end) || width != track.width
          || trimFrom != track.trimFrom || trimTo != track.trimTo || !draft.style.equals(track.style);
      if (tool == MagneticTools.Tool.HAMMER && edited
          && (!start.equals(track.start) || !end.equals(track.end) || width != track.width
              || lanes != track.style.lanes() || endLanes != track.style.endLanes() || taper != track.style.taper()
              || shoulder != track.style.shoulder()))
        dev.jonny.createroads.magnetic.MagneticGeometry.validateSpan(draft);
      MagneticTools.preview(edited ? draft : null);
      if (tool == MagneticTools.Tool.HAMMER) {
        long revision = MagneticNetwork.clientRevision(Minecraft.getInstance().level);
        if (lastInset == null || lastInsetRevision != revision
            || !draft.start.equals(lastInset.start) || !draft.end.equals(lastInset.end)
            || draft.width != lastInset.width || draft.trimFrom != lastInset.trimFrom
            || draft.trimTo != lastInset.trimTo || !draft.style.equals(lastInset.style)) {
          screen.geometry(MagneticNetwork.previewMesh(Minecraft.getInstance().level,draft,MagneticRenderer::approach),
              List.of(draft.frames.getFirst().position(),draft.frames.getLast().position()));
          lastInset = draft;
          lastInsetRevision = revision;
        }
      }
      screen.notice = "";
    } catch (IllegalArgumentException invalid) {
      MagneticTools.preview(null);
      screen.notice = invalid.getMessage();
    }
  }

  void apply() {
    if (tool == MagneticTools.Tool.WAND) { screen.onClose(); return; }
    var draft = staged();
    if (track.id.equals(new UUID(0, 0))) { MagneticBuild.apply(draft); return; }
    MagneticTools.edit(track, draft);
    screen.onClose();
  }

  void undo() { MagneticTools.history(false); screen.onClose(); }

  void close() {
    MagneticTools.preview(null);
    if (track.id.equals(new UUID(0, 0))) MagneticBuild.cancel();
  }
}
