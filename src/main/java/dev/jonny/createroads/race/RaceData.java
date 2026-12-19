package dev.jonny.createroads.race;

import java.util.*;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

final class RaceData extends SavedData {
  record Series(String name, UUID owner, List<String> rounds, List<Integer> points, String grid, boolean swaps,
                int sky, double skySpeed) {}
  record Best(UUID player, String driver, long ticks) {}
  final Map<String, RaceCourse> courses = new LinkedHashMap<>();
  final Map<String, Series> series = new LinkedHashMap<>();
  final Map<String, List<Best>> records = new LinkedHashMap<>();

  static RaceData get(ServerLevel level) {
    return level.getDataStorage().computeIfAbsent(new Factory<>(RaceData::new, RaceData::load),
        "create_roads_racing");
  }

  boolean record(RaceCourse course, UUID player, String name, long ticks) {
    String key = RaceCourse.key(course.name());
    var times = new ArrayList<>(records.getOrDefault(key, List.of()));
    if (times.stream().anyMatch(b -> b.player.equals(player) && b.ticks <= ticks)) return false;
    times.removeIf(best -> best.player.equals(player));
    times.add(new Best(player, name, ticks));
    times.sort(Comparator.comparingLong(Best::ticks));
    if (times.size() > 32) times.removeLast();
    records.put(key, List.copyOf(times));
    setDirty();
    return true;
  }

  private static RaceData load(CompoundTag root, HolderLookup.Provider registries) {
    var result = new RaceData();
    for (var raw : root.getList("courses", Tag.TAG_COMPOUND)) {
      var course = RaceCourse.load((CompoundTag) raw);
      result.courses.put(RaceCourse.key(course.name()), course);
    }
    for (var raw : root.getList("series", Tag.TAG_COMPOUND)) {
      var tag = (CompoundTag)raw;
      var rounds = tag.getList("rounds", Tag.TAG_STRING).stream().map(Tag::getAsString).toList();
      var points = Arrays.stream(tag.getIntArray("points")).boxed().toList();
      var series = new Series(tag.getString("name"), tag.getUUID("owner"), rounds, points,
          tag.getString("grid"), tag.getBoolean("swaps"), tag.contains("sky")?tag.getInt("sky"):-1,
          tag.contains("skySpeed")?tag.getDouble("skySpeed"):1);
      result.series.put(RaceCourse.key(series.name), series);
    }
    var records = root.getCompound("records");
    for (String key : records.getAllKeys()) {
      var best = new ArrayList<Best>();
      for (var row : records.getList(key, Tag.TAG_COMPOUND)) {
        var tag = (CompoundTag)row;
        best.add(new Best(tag.getUUID("player"), tag.getString("driver"), tag.getLong("ticks")));
      }
      result.records.put(key, List.copyOf(best));
    }
    return result;
  }

  @Override public CompoundTag save(CompoundTag root, HolderLookup.Provider registries) {
    var courseList = new ListTag();
    for (var course : courses.values()) courseList.add(course.save());
    root.put("courses", courseList);
    var seriesList = new ListTag();
    for (var s : series.values()) {
      var tag = new CompoundTag();
      tag.putString("name", s.name);
      tag.putUUID("owner", s.owner);
      var rounds = new ListTag();
      s.rounds.forEach(name -> rounds.add(StringTag.valueOf(name)));
      tag.put("rounds", rounds);
      tag.putIntArray("points", s.points.stream().mapToInt(Integer::intValue).toArray());
      tag.putString("grid", s.grid);
      tag.putBoolean("swaps", s.swaps);
      tag.putInt("sky", s.sky);
      tag.putDouble("skySpeed",s.skySpeed);
      seriesList.add(tag);
    }
    root.put("series", seriesList);
    var recordTag = new CompoundTag();
    records.forEach((key, times) -> {
      var group = new ListTag();
      for (var time : times) {
        var row = new CompoundTag();
        row.putUUID("player", time.player);
        row.putString("driver", time.driver);
        row.putLong("ticks", time.ticks);
        group.add(row);
      }
      recordTag.put(key, group);
    });
    root.put("records", recordTag);
    return root;
  }
}
