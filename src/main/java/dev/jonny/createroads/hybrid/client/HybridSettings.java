package dev.jonny.createroads.hybrid.client;

import com.google.gson.*;
import dev.jonny.createroads.hybrid.*;
import java.nio.file.*;
import java.util.*;
import net.minecraft.client.Minecraft;
import net.minecraft.nbt.TagParser;

/** Client-only construction presets and rendering preferences. */
public final class HybridSettings {
  public static volatile boolean lod = true, cleanAsphalt = true;
  public static volatile int distance = 256;
  public static PrefabPlan.Spec prefab =
      new PrefabPlan.Spec(
          PrefabPlan.Kind.STRAIGHT,
          2,
          24,
          0,
          false,
          false,
          false,
          false,
          false,
          net.minecraft.world.item.DyeColor.GRAY,
          net.minecraft.world.item.DyeColor.WHITE);
  public static String channelPreset = "";
  public static final Map<String, String> presets = new TreeMap<>();

  private static Path file() {
    return Minecraft.getInstance()
        .gameDirectory
        .toPath()
        .resolve("config/create_roads-hybrid.json");
  }

  public static void load() {
    try {
      if (!Files.exists(file())) return;
      var j = JsonParser.parseString(Files.readString(file())).getAsJsonObject();
      lod = !j.has("lod") || j.get("lod").getAsBoolean();
      cleanAsphalt = !j.has("cleanAsphalt") || j.get("cleanAsphalt").getAsBoolean();
      if (j.has("distance")) distance = Math.clamp(j.get("distance").getAsInt(), 32, 1024);
      if (j.has("prefab"))
        prefab = PrefabPlan.Spec.load(TagParser.parseTag(j.get("prefab").getAsString()));
      if (j.has("channelPreset")) channelPreset = j.get("channelPreset").getAsString();
      if (j.has("presets"))
        j.getAsJsonObject("presets")
            .entrySet()
            .forEach(e -> presets.put(e.getKey(), e.getValue().getAsString()));
    } catch (Exception e) {
      dev.jonny.createroads.CreateRoads.LOGGER.warn(
          "Invalid hybrid client configuration; using available defaults", e);
    }
  }

  public static void save() {
    try {
      var j = new JsonObject();
      j.addProperty("lod", lod);
      j.addProperty("cleanAsphalt", cleanAsphalt);
      j.addProperty("distance", distance);
      j.addProperty("prefab", prefab.save().toString());
      j.addProperty("channelPreset", channelPreset);
      var p = new JsonObject();
      presets.forEach(p::addProperty);
      j.add("presets", p);
      Files.createDirectories(file().getParent());
      Files.writeString(file(), new GsonBuilder().setPrettyPrinting().create().toJson(j));
    } catch (Exception e) {
      dev.jonny.createroads.CreateRoads.LOGGER.error("Could not save hybrid client settings", e);
    }
  }

  public static void renderChanged() {
    save();
    dev.jonny.createroads.client.RoadRenderer.clear();
  }
}
