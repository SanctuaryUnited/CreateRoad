package dev.jonny.createroads.paint;

import static dev.jonny.createroads.paint.RoadArtwork.*;

import java.util.*;
import net.minecraft.nbt.*;

public final class ArtworkCodec {
  private ArtworkCodec() {}

  public static CompoundTag write(RoadArtwork art) {
    var t = new CompoundTag();
    var coats = new ListTag();
    var decals = new ListTag();
    var crosses = new ListTag();
    for (var c : art.coats()) {
      var v = new CompoundTag();
      v.putUUID("id", c.id());
      v.putInt("lane", c.lane());
      v.putDouble("from", c.from());
      v.putDouble("to", c.to());
      v.putInt("color", c.color());
      v.putInt("rgb", c.rgb());
      coats.add(v);
    }
    for (var d : art.decals()) {
      var v = new CompoundTag();
      v.putUUID("id", d.id());
      v.putString("symbol", d.symbol().name());
      v.putInt("lane", d.lane());
      v.putDouble("station", d.station());
      v.putDouble("scale", d.scale());
      v.putInt("color", d.color());
      v.putDouble("rotation", d.rotation());
      v.putDouble("lateral", d.lateral());
      v.putDouble("spacing", d.spacing());
      v.putBoolean("reverse", d.reverse());
      v.putString("text", d.text());
      v.putBoolean("vertical", d.vertical());
      v.putBoolean("allowClipping", d.allowClipping());
      decals.add(v);
    }
    for (var c : art.crossings()) {
      var v = new CompoundTag();
      v.putUUID("id", c.id());
      v.putString("style", c.style().name());
      v.putDouble("station", c.station());
      v.putInt("first", c.firstLane());
      v.putInt("last", c.lastLane());
      v.putDouble("depth", c.depth());
      v.putDouble("stripe", c.stripe());
      v.putDouble("gap", c.gap());
      v.putDouble("rotation", c.rotation());
      v.putInt("color", c.color());
      v.putBoolean("stop", c.stopLine());
      v.putDouble("setback", c.setback());
      v.putBoolean("reverse", c.reverse());
      crosses.add(v);
    }
    t.put("coats", coats);
    t.put("decals", decals);
    t.put("crossings", crosses);
    return t;
  }

  public static RoadArtwork read(CompoundTag t) {
    var a = t.getList("coats", 10);
    var b = t.getList("decals", 10);
    var c = t.getList("crossings", 10);
    if (a.size() > 64 || b.size() > 64 || c.size() > 16)
      throw new IllegalArgumentException("Too many paint objects.");
    var coats = new ArrayList<Coat>();
    var decals = new ArrayList<Decal>();
    var crossings = new ArrayList<Crossing>();
    for (var x : a) {
      var v = (CompoundTag) x;
      coats.add(
          new Coat(
              v.getUUID("id"),
              v.getInt("lane"),
              v.getDouble("from"),
              v.getDouble("to"),
              v.getInt("color"),
              v.contains("rgb") ? v.getInt("rgb") : -1));
    }
    for (var x : b) {
      var v = (CompoundTag) x;
      decals.add(
          new Decal(
              v.getUUID("id"),
              Symbol.valueOf(v.getString("symbol")),
              v.getInt("lane"),
              v.getDouble("station"),
              v.getDouble("scale"),
              v.getInt("color"),
              v.getDouble("rotation"),
              v.getDouble("lateral"),
              v.getDouble("spacing"),
              v.getBoolean("reverse"),
              v.getString("text"),
              v.getBoolean("vertical"),
              !v.contains("allowClipping") || v.getBoolean("allowClipping")));
    }
    for (var x : c) {
      var v = (CompoundTag) x;
      crossings.add(
          new Crossing(
              v.getUUID("id"),
              CrossingStyle.valueOf(v.getString("style")),
              v.getDouble("station"),
              v.getInt("first"),
              v.getInt("last"),
              v.getDouble("depth"),
              v.getDouble("stripe"),
              v.getDouble("gap"),
              v.getDouble("rotation"),
              v.getInt("color"),
              v.getBoolean("stop"),
              v.getDouble("setback"),
              v.getBoolean("reverse")));
    }
    return new RoadArtwork(coats, decals, crossings);
  }
}
