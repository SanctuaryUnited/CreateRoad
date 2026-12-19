package dev.jonny.createroads.hybrid.client;

import dev.jonny.createroads.hybrid.*;
import net.minecraft.client.gui.*;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;

/** Native widgets over the retained dark bottom-toolbar/sidebar visual language. */
public final class HybridScreen extends Screen {
  private final boolean paint;
  private final BlockPos target;
  private EditBox lanes, length, name;
  private PrefabPlan.Spec spec;
  private DyeColor color = DyeColor.GRAY, primary = DyeColor.GRAY, ink = DyeColor.WHITE;
  private HybridBlocks.Pattern pattern = HybridBlocks.Pattern.SOLID;
  private boolean secondary, connected, setColor, originalCustom;
  private String family = "asphalt";
  private int rotation;

  public HybridScreen(BlockPos target, boolean paint) {
    super(Component.literal(paint ? "Paint Roller • Modular Roads" : "Road Prefab Tool"));
    this.target = target;
    this.paint = paint;
    spec = HybridSettings.prefab;
    if (paint && net.minecraft.client.Minecraft.getInstance().level != null) {
      var l = net.minecraft.client.Minecraft.getInstance().level;
      var state = l.getBlockState(target);
      if (state.getBlock() instanceof HybridBlocks.Marking) state = l.getBlockState(target.below());
      if (state.getBlock() instanceof HybridBlocks.Surface s) {
        family = s.family;
        color = state.getValue(HybridBlocks.COLOR);
        originalCustom = state.getValue(HybridBlocks.CUSTOM);
        primary = color;
      }
      var m = l.getBlockState(baseTarget().above());
      if (m.getBlock() instanceof HybridBlocks.Marking) {
        ink = m.getValue(HybridBlocks.COLOR);
        pattern = m.getValue(HybridBlocks.PATTERN);
        rotation = m.getValue(HybridBlocks.FACING).get2DDataValue();
      }
    }
  }

  public boolean painting() {
    return paint;
  }

  public BlockPos targetBlock() {
    return baseTarget();
  }

  public DyeColor previewColor() {
    return color;
  }

  public boolean marking() {
    return secondary;
  }

  public int previewRotation() {
    return rotation;
  }

  public String previewTexture() {
    return secondary
        ? "mark_" + pattern.getSerializedName()
        : (family.equals("asphalt") || family.equals("shoulder") ? "asphalt" : "concrete");
  }

  private BlockPos baseTarget() {
    var l = net.minecraft.client.Minecraft.getInstance().level;
    return l != null && l.getBlockState(target).getBlock() instanceof HybridBlocks.Marking
        ? target.below()
        : target;
  }

  private double scale() {
    return Math.min(1, Math.min(width / 540d, height / 360d));
  }

  private int x() {
    return ((int) (width / scale()) - 520) / 2;
  }

  private int y() {
    return ((int) (height / scale()) - 340) / 2;
  }

  private Button button(String text, int x, int y, int w, Runnable action) {
    return addRenderableWidget(
        Button.builder(
                Component.literal(text),
                b -> {
                  if (!paint
                      && lanes != null
                      && length != null
                      && !text.equals("Cancel")
                      && !text.equals("Cancel job")) {
                    if (!read()) return;
                  }
                  action.run();
                })
            .bounds(x, y, w, 20)
            .build());
  }

  private void spec(
      PrefabPlan.Kind kind,
      int rot,
      boolean concrete,
      boolean sidewalk,
      boolean median,
      boolean oneWay,
      boolean left) {
    spec =
        new PrefabPlan.Spec(
            kind,
            spec.lanes(),
            spec.length(),
            rot,
            concrete,
            sidewalk,
            median,
            oneWay,
            left,
            concrete != spec.concrete() && !spec.customSurface()
                ? HybridBlocks.defaultColor(concrete ? "concrete" : "asphalt")
                : spec.surface(),
            spec.marking(),
            spec.customSurface());
    rebuildWidgets();
  }

  protected void init() {
    int x = x(), y = y();
    if (paint) {
      button(
          "Channel: " + (secondary ? "Marking" : "Surface"),
          x + 12,
          y + 38,
          210,
          () -> {
            if (secondary) ink = color;
            else primary = color;
            secondary = !secondary;
            color = secondary ? ink : primary;
            rebuildWidgets();
          });
      button(
          "Family: " + family,
          x + 12,
          y + 64,
          210,
          () -> {
            String[] a = {"asphalt", "concrete", "shoulder", "sidewalk", "curb", "median"};
            family = a[(java.util.Arrays.asList(a).indexOf(family) + 1) % a.length];
            if (!setColor && !originalCustom) color = HybridBlocks.defaultColor(family);
            rebuildWidgets();
          });
      button(
          "Marking: " + pattern.name(),
          x + 12,
          y + 90,
          210,
          () -> {
            do {
              pattern =
                  HybridBlocks.Pattern.values()[
                      (pattern.ordinal() + 1) % HybridBlocks.Pattern.values().length];
            } while (pattern == HybridBlocks.Pattern.ARROW
                || pattern == HybridBlocks.Pattern.LEFT
                || pattern == HybridBlocks.Pattern.RIGHT
                || pattern == HybridBlocks.Pattern.STRAIGHT_LEFT
                || pattern == HybridBlocks.Pattern.STRAIGHT_RIGHT);
            if (!secondary) {
              primary = color;
              color = ink;
            }
            secondary = true;
            rebuildWidgets();
          });
      button(
          "Rotation: " + rotation * 90 + "°",
          x + 12,
          y + 116,
          210,
          () -> {
            rotation = (rotation + 1) % 4;
            rebuildWidgets();
          });
      button(
          "Connected family: " + connected,
          x + 12,
          y + 142,
          210,
          () -> {
            connected = !connected;
            rebuildWidgets();
          });
      button(
          "Eyedropper: copy selected tile",
          x + 12,
          y + 168,
          210,
          () -> {
            var l = minecraft.level;
            var s = l.getBlockState(secondary ? baseTarget().above() : baseTarget());
            if (s.hasProperty(HybridBlocks.COLOR)) {
              color = s.getValue(HybridBlocks.COLOR);
              if (!secondary) setColor = true;
            }
            rebuildWidgets();
          });
      button(
          "Remove marking",
          x + 12,
          y + 194,
          210,
          () -> {
            var t = tag("HYBRID_PAINT");
            t.putBoolean("secondary", true);
            t.putBoolean("removeMarking", true);
            HybridClient.send(t);
            onClose();
          });
      button(
          "Copy channel",
          x + 12,
          y + 220,
          100,
          () -> {
            var t = new CompoundTag();
            t.putString("family", family);
            t.putInt("color", color.getId());
            t.putBoolean("secondary", secondary);
            t.putString("pattern", pattern.name());
            t.putInt("rotation", rotation);
            HybridSettings.channelPreset = t.toString();
            HybridSettings.save();
          });
      button(
          "Paste channel",
          x + 122,
          y + 220,
          100,
          () -> {
            try {
              var t = TagParser.parseTag(HybridSettings.channelPreset);
              family = t.getString("family");
              color = DyeColor.byId(t.getInt("color"));
              secondary = t.getBoolean("secondary");
              pattern = HybridBlocks.Pattern.valueOf(t.getString("pattern"));
              rotation = t.getInt("rotation") & 3;
              setColor = !secondary;
              rebuildWidgets();
            } catch (Exception ex) {
              HybridClient.status("Copy a channel first.");
            }
          });
      int index = 0;
      for (var dye : DyeColor.values()) {
        int i = index++;
        button(
            dye.getName(),
            x + 240 + (i % 4) * 66,
            y + 40 + (i / 4) * 28,
            64,
            () -> {
              color = dye;
              if (!secondary) setColor = true;
              rebuildWidgets();
            });
      }
      button(
          "Apply",
          x + 320,
          y + 304,
          90,
          () -> {
            var t = tag("HYBRID_PAINT");
            t.putString("family", family);
            t.putInt("color", color.getId());
            t.putBoolean("setColor", setColor);
            t.putBoolean("secondary", secondary);
            t.putBoolean("connected", connected);
            t.putString("pattern", pattern.name());
            t.putInt("rotation", rotation);
            HybridClient.send(t);
            onClose();
          });
    } else {
      button(
          "Section: " + spec.kind(),
          x + 12,
          y + 38,
          230,
          () ->
              spec(
                  PrefabPlan.Kind.values()[(spec.kind().ordinal() + 1) % 4],
                  spec.rotation(),
                  spec.concrete(),
                  spec.sidewalk(),
                  spec.median(),
                  spec.oneWay(),
                  spec.leftHand()));
      lanes =
          addRenderableWidget(
              new EditBox(font, x + 12, y + 90, 100, 20, Component.literal("Lanes")));
      lanes.setValue("" + spec.lanes());
      length =
          addRenderableWidget(
              new EditBox(font, x + 128, y + 90, 114, 20, Component.literal("Length")));
      length.setValue("" + spec.length());
      button(
          "Material: " + (spec.concrete() ? "Concrete" : "Asphalt"),
          x + 12,
          y + 116,
          230,
          () ->
              spec(
                  spec.kind(),
                  spec.rotation(),
                  !spec.concrete(),
                  spec.sidewalk(),
                  spec.median(),
                  spec.oneWay(),
                  spec.leftHand()));
      button(
          "Flow: "
              + (spec.oneWay() ? "One way" : "Two way")
              + " / "
              + (spec.leftHand() ? "LHT" : "RHT"),
          x + 12,
          y + 142,
          230,
          () -> {
            int n = (spec.oneWay() ? 1 : 0) + (spec.leftHand() ? 2 : 0);
            n = (n + 1) % 4;
            spec(
                spec.kind(),
                spec.rotation(),
                spec.concrete(),
                spec.sidewalk(),
                spec.median(),
                (n & 1) != 0,
                (n & 2) != 0);
          });
      button(
          "Sidewalks: " + spec.sidewalk() + " / Median: " + spec.median(),
          x + 12,
          y + 168,
          230,
          () -> {
            int n = (spec.sidewalk() ? 1 : 0) + (spec.median() ? 2 : 0);
            n = (n + 1) % 4;
            spec(
                spec.kind(),
                spec.rotation(),
                spec.concrete(),
                (n & 1) != 0,
                (n & 2) != 0,
                spec.oneWay(),
                spec.leftHand());
          });
      button(
          "Rotate: " + spec.rotation() * 90 + "°",
          x + 12,
          y + 194,
          230,
          () ->
              spec(
                  spec.kind(),
                  (spec.rotation() + 1) % 4,
                  spec.concrete(),
                  spec.sidewalk(),
                  spec.median(),
                  spec.oneWay(),
                  spec.leftHand()));
      button(
          "Surface dye: " + spec.surface().getName(),
          x + 12,
          y + 220,
          230,
          () -> {
            spec =
                new PrefabPlan.Spec(
                    spec.kind(),
                    spec.lanes(),
                    spec.length(),
                    spec.rotation(),
                    spec.concrete(),
                    spec.sidewalk(),
                    spec.median(),
                    spec.oneWay(),
                    spec.leftHand(),
                    DyeColor.byId((spec.surface().getId() + 1) % 16),
                    spec.marking(),
                    true);
            rebuildWidgets();
          });
      button(
          "Marking dye: " + spec.marking().getName(),
          x + 12,
          y + 246,
          230,
          () -> {
            spec =
                new PrefabPlan.Spec(
                    spec.kind(),
                    spec.lanes(),
                    spec.length(),
                    spec.rotation(),
                    spec.concrete(),
                    spec.sidewalk(),
                    spec.median(),
                    spec.oneWay(),
                    spec.leftHand(),
                    spec.surface(),
                    DyeColor.byId((spec.marking().getId() + 1) % 16),
                    spec.customSurface());
            rebuildWidgets();
          });
      button(
          "Road distance: " + HybridSettings.distance,
          x + 260,
          y + 90,
          248,
          () -> {
            HybridSettings.distance =
                HybridSettings.distance >= 1024 ? 64 : HybridSettings.distance * 2;
            HybridSettings.renderChanged();
            rebuildWidgets();
          });
      button(
          "LOD: " + HybridSettings.lod,
          x + 260,
          y + 116,
          120,
          () -> {
            HybridSettings.lod = !HybridSettings.lod;
            HybridSettings.renderChanged();
            rebuildWidgets();
          });
      button(
          "Asphalt: " + (HybridSettings.cleanAsphalt ? "Clean" : "Classic"),
          x + 388,
          y + 116,
          120,
          () -> {
            HybridSettings.cleanAsphalt = !HybridSettings.cleanAsphalt;
            // Texture-only swap: keep expensive spline/decoration GPU geometry cached.
            HybridSettings.save();
            rebuildWidgets();
          });
      name =
          addRenderableWidget(
              new EditBox(font, x + 260, y + 142, 248, 20, Component.literal("Preset name")));
      name.setValue("road");
      button(
          "Save preset",
          x + 260,
          y + 168,
          120,
          () -> {
            if (read()) {
              HybridSettings.presets.put(name.getValue(), spec.save().toString());
              HybridSettings.save();
            }
          });
      button(
          "Load preset",
          x + 388,
          y + 168,
          120,
          () -> {
            try {
              var value = HybridSettings.presets.get(name.getValue());
              if (value != null) {
                spec = PrefabPlan.Spec.load(TagParser.parseTag(value));
                rebuildWidgets();
              }
            } catch (Exception ex) {
              HybridClient.status(ex.getMessage());
            }
          });
      button(
          "Copy preset",
          x + 260,
          y + 194,
          120,
          () -> {
            if (read()) minecraft.keyboardHandler.setClipboard(spec.save().toString());
          });
      button(
          "Paste preset",
          x + 388,
          y + 194,
          120,
          () -> {
            try {
              spec =
                  PrefabPlan.Spec.load(
                      TagParser.parseTag(minecraft.keyboardHandler.getClipboard()));
              rebuildWidgets();
            } catch (Exception ex) {
              HybridClient.status("Invalid prefab preset");
            }
          });
      button(
          "Delete preset",
          x + 260,
          y + 220,
          120,
          () -> {
            HybridSettings.presets.remove(name.getValue());
            HybridSettings.save();
          });
      button(
          "Connect spline",
          x + 388,
          y + 220,
          120,
          () -> {
            HybridClient.send(tag("HYBRID_ADAPT"));
            onClose();
          });
      button("Undo prefab", x + 260, y + 246, 120, () -> HybridClient.send(tag("HYBRID_UNDO")));
      button("Cancel job", x + 388, y + 246, 120, () -> HybridClient.send(tag("HYBRID_CANCEL")));
      button(
          "Preview",
          x + 220,
          y + 304,
          90,
          () -> {
            if (read()) {
              HybridClient.beginPreview(target, spec);
              onClose();
            }
          });
      button(
          "Place",
          x + 320,
          y + 304,
          90,
          () -> {
            if (read()) {
              var t = tag("HYBRID_PLACE");
              t.put("spec", spec.save());
              HybridClient.send(t);
              onClose();
            }
          });
    }
    button("Cancel", x + 418, y + 304, 90, this::onClose);
  }

  private CompoundTag tag(String op) {
    var t = new CompoundTag();
    t.putString("op", op);
    t.putLong("pos", (paint ? baseTarget() : target).asLong());
    return t;
  }

  private boolean read() {
    if (paint) return true;
    try {
      spec =
          new PrefabPlan.Spec(
              spec.kind(),
              Integer.parseInt(lanes.getValue()),
              Integer.parseInt(length.getValue()),
              spec.rotation(),
              spec.concrete(),
              spec.sidewalk(),
              spec.median(),
              spec.oneWay(),
              spec.leftHand(),
              spec.surface(),
              spec.marking(),
              spec.customSurface());
      HybridSettings.prefab = spec;
      HybridSettings.save();
      return true;
    } catch (Exception e) {
      HybridClient.status("Lanes: 1–10. Length: 1–512. Placement remains bounded to 32768 cells.");
      return false;
    }
  }

  public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
    g.pose().pushPose();
    g.pose().scale((float) scale(), (float) scale(), 1);
    mouseX = (int) (mouseX / scale());
    mouseY = (int) (mouseY / scale());
    int x = x(), y = y();
    g.fill(x, y, x + 520, y + 340, 0xf0182029);
    g.fill(x, y, x + 520, y + 28, 0xff263a4c);
    g.fill(x, y + 336, x + 520, y + 340, 0xff37b8db);
    g.drawString(font, title, x + 12, y + 10, 0xffeff9ff, false);
    if (!paint) {
      g.drawString(font, "Lane count", x + 12, y + 76, 0xffb9c7d3, false);
      g.drawString(font, "Length in blocks", x + 128, y + 76, 0xffb9c7d3, false);
    } else {
      g.drawString(font, "Selected dye: " + color.getName(), x + 240, y + 174, 0xffeff9ff, false);
      g.drawString(
          font, "Surface and marking colors are independent.", x + 240, y + 200, 0xffb9c7d3, false);
    }
    super.render(g, mouseX, mouseY, partial);
    g.pose().popPose();
  }

  public boolean mouseClicked(double x, double y, int b) {
    return super.mouseClicked(x / scale(), y / scale(), b);
  }

  public boolean mouseReleased(double x, double y, int b) {
    return super.mouseReleased(x / scale(), y / scale(), b);
  }

  public boolean mouseDragged(double x, double y, int b, double dx, double dy) {
    return super.mouseDragged(x / scale(), y / scale(), b, dx / scale(), dy / scale());
  }

  public void mouseMoved(double x, double y) {
    super.mouseMoved(x / scale(), y / scale());
  }

  public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
    return super.mouseScrolled(x / scale(), y / scale(), horizontal, vertical);
  }

  public boolean isPauseScreen() {
    return false;
  }
}
