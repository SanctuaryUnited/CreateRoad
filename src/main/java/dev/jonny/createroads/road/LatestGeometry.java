package dev.jonny.createroads.road;

import java.util.concurrent.*;
import java.util.function.Supplier;

/** Main-thread owner: coalesce requests, never publish an obsolete completion, never block. */
public final class LatestGeometry<T> {
  private final ExecutorService executor;
  private Future<T> running;
  private Supplier<T> waiting;
  private long desired, started;

  public LatestGeometry(ExecutorService executor) {
    this.executor = executor;
  }

  public void request(Supplier<T> supplier) {
    waiting = supplier;
    desired++;
    launch();
  }

  private void launch() {
    if (running != null || waiting == null) return;
    try {
      running = executor.submit(waiting::get);
      started = desired;
      waiting = null;
    } catch (RejectedExecutionException busy) {
      /* Retry on the next owner poll. */
    }
  }

  public T poll() {
    T result = null;
    if (running != null && running.isDone()) {
      try {
        T ready = running.get();
        if (started == desired) result = ready;
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
      } catch (ExecutionException e) {
        throw new IllegalStateException("Road geometry failed", e.getCause());
      } finally {
        running = null;
      }
    }
    launch();
    return result;
  }

  public boolean busy() {
    return running != null || waiting != null;
  }

  public void clear() {
    desired++;
    waiting = null;
    if (running != null) running.cancel(true);
    running = null;
  }
}
