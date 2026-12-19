package dev.jonny.createroads.client;

import dev.jonny.createroads.network.ToolEdits;
import dev.jonny.createroads.road.GeometryState;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.*;
import net.minecraft.nbt.TagParser;
import net.neoforged.fml.loading.FMLPaths;

/** Portable bounded SNBT blueprints. File I/O runs off the Minecraft client thread. */
public final class BlueprintStore {
  private static final ExecutorService IO =
      Executors.newSingleThreadExecutor(
          r -> {
            var t = new Thread(r, "roads-blueprints");
            t.setDaemon(true);
            return t;
          });

  private static final Map<String,String> BUILT_INS = Map.of(
      "Roads: Roundabout","roundabout","Roads: Diamond","diamond",
      "Roads: Inverted Diamond","inverted_diamond","Roads: Cloverleaf","cloverleaf");

  static boolean builtIn(String name) { return BUILT_INS.containsKey(name); }

  static boolean resizable(String name) {
    return "Roads: Diamond".equals(name) || "Roads: Inverted Diamond".equals(name)
        || "Roads: Cloverleaf".equals(name);
  }

  static GeometryState.Input preset(String name, int lanes) {
    String file=BUILT_INS.get(name);
    if(file==null)throw new IllegalArgumentException("Unknown built-in blueprint.");
    if(resizable(name))file+="_"+lanes;
    try(var input=BlueprintStore.class.getResourceAsStream("/data/create_roads/blueprints/"+file+".snbt")) {
      if(input==null)throw new IllegalArgumentException("Blueprint asset is missing.");
      return ToolEdits.decode(TagParser.parseTag(new String(input.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8)));
    } catch (java.io.IOException | com.mojang.brigadier.exceptions.CommandSyntaxException ex) {
      throw new IllegalArgumentException("Built-in blueprint could not be read.",ex);
    }
  }

  private static Path directory() {
    return FMLPaths.GAMEDIR.get().resolve("create_roads/blueprints");
  }

  private static Path file(String name) {
    if (!name.matches("[\\p{L}\\p{N} _-]{1,48}"))
      throw new IllegalArgumentException("Use 1–48 letters, digits, spaces, _ or -.");
    return directory().resolve(name + ".snbt");
  }

  public static CompletableFuture<List<String>> names() {
    return CompletableFuture.supplyAsync(
        () -> {
          try {
            Files.createDirectories(directory());
            try (var paths = Files.list(directory())) {
              var names = paths
                  .filter(p -> p.getFileName().toString().endsWith(".snbt"))
                  .limit(128)
                  .map(p -> p.getFileName().toString().replaceFirst("\\.snbt$", ""))
                  .sorted()
                  .toList();
              var all=new ArrayList<>(BUILT_INS.keySet().stream().sorted().toList());
              all.addAll(names);
              return List.copyOf(all);
            }
          } catch (Exception e) {
            throw new CompletionException(e);
          }
        },
        IO);
  }

  public static CompletableFuture<Void> save(String name, GeometryState.Input in) {
    return CompletableFuture.runAsync(
        () -> {
          try {
            Path target = file(name);
            Files.createDirectories(directory());
            Path temp = Files.createTempFile(directory(), "blueprint-", ".tmp");
            Files.writeString(temp, ToolEdits.encode(in).toString());
            try {
              Files.move(
                  temp,
                  target,
                  StandardCopyOption.ATOMIC_MOVE,
                  StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
              Files.move(temp, target, StandardCopyOption.REPLACE_EXISTING);
            }
          } catch (Exception e) {
            throw new CompletionException(e);
          }
        },
        IO);
  }

  public static CompletableFuture<GeometryState.Input> load(String name) {
    if(builtIn(name))return CompletableFuture.supplyAsync(()->preset(name,4),IO);
    return CompletableFuture.supplyAsync(
        () -> {
          try {
            var path = file(name);
            if (Files.size(path) > 8 * 1024 * 1024)
              throw new IllegalArgumentException("Blueprint exceeds 8 MiB.");
            return ToolEdits.decode(TagParser.parseTag(Files.readString(path)));
          } catch (Exception e) {
            throw new CompletionException(e);
          }
        },
        IO);
  }

  public static CompletableFuture<Void> delete(String name) {
    return CompletableFuture.runAsync(
        () -> {
          try {
            Files.deleteIfExists(file(name));
          } catch (Exception e) {
            throw new CompletionException(e);
          }
        },
        IO);
  }
}
