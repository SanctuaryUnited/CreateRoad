package dev.jonny.createroads.client;

import java.nio.file.*;
import java.util.concurrent.*;
import net.minecraft.nbt.*;
import net.neoforged.fml.loading.FMLPaths;

/** Small local paint presets. File I/O never blocks the render thread. */
public final class PaintPresets {
  private static final ExecutorService IO =
      Executors.newSingleThreadExecutor(
          r -> {
            var t = new Thread(r, "roads-paint-presets");
            t.setDaemon(true);
            return t;
          });

  private static Path file(String name) {
    if (!name.matches("[\\p{L}\\p{N} _-]{1,32}"))
      throw new IllegalArgumentException("Preset name: 1–32 letters, numbers, spaces, _ or -.");
    return FMLPaths.GAMEDIR.get().resolve("create_roads/paint-presets").resolve(name + ".snbt");
  }

  public static CompletableFuture<Void> save(String name, CompoundTag data) {
    var safe = data.copy();
    return CompletableFuture.runAsync(
        () -> {
          try {
            var target = file(name);
            Files.createDirectories(target.getParent());
            var temp = Files.createTempFile(target.getParent(), "paint-", ".tmp");
            Files.writeString(temp, safe.toString());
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

  public static CompletableFuture<CompoundTag> load(String name) {
    return CompletableFuture.supplyAsync(
        () -> {
          try {
            var path = file(name);
            if (Files.size(path) > 256 * 1024)
              throw new IllegalArgumentException("Paint preset is too large.");
            return TagParser.parseTag(Files.readString(path));
          } catch (Exception e) {
            throw new CompletionException(e);
          }
        },
        IO);
  }
}
