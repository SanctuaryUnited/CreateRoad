package dev.jonny.createroads.road;

import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Separate bounded queues prevent client tessellation from starving authoritative edits. */
public final class GeometryWorkers {
  private static ExecutorService pool(String name, int capacity) {
    AtomicInteger count = new AtomicInteger();
    return new ThreadPoolExecutor(
        1,
        1,
        0,
        TimeUnit.MILLISECONDS,
        new ArrayBlockingQueue<>(capacity),
        r -> {
          Thread t = new Thread(r, "CreateRoads-" + name + "-" + count.incrementAndGet());
          t.setDaemon(true);
          return t;
        },
        new ThreadPoolExecutor.AbortPolicy());
  }

  public static final ExecutorService SERVER = pool("ServerGeometry", 16);
  public static final ExecutorService CLIENT = pool("ClientGeometry", 32);
  public static final ExecutorService MESH = pool("ClientMesh", 32);
  public static final ExecutorService PREVIEW = pool("Preview", 4);
}
