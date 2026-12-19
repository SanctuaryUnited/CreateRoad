import com.sanctuary.roads.core.DrivingPhysics;

public final class DrivingCheck {
  public static void main(String[] args) {
    var tuning = DrivingPhysics.Handling.COUPE;
    var moving = new DrivingPhysics.State(0, 0, 0);
    for (int i = 0; i < 200; i++)
      moving = DrivingPhysics.step(moving, new DrivingPhysics.Input(1, 0, false), tuning, 1, true);
    require(moving.vz() > .5 && moving.vz() <= tuning.maxForward(), "Forward acceleration caps at top speed");
    require(Math.abs(moving.vx()) < 1e-12, "Straight throttle tracks the vehicle heading");
    var turning = DrivingPhysics.step(moving, new DrivingPhysics.Input(1, 1, false), tuning, 1, true);
    require(turning.yaw() > moving.yaw(), "Steering rotates the vehicle");
    for (int i = 0; i < 100; i++)
      turning = DrivingPhysics.step(turning, new DrivingPhysics.Input(0, 0, true), tuning, 1, true);
    require(Math.hypot(turning.vx(), turning.vz()) < .02, "Handbrake brings the vehicle to a stop");
    System.out.println("PASS: rebuild vehicle dynamics accelerate, steer and brake.");
  }

  private static void require(boolean condition, String message) {
    if (!condition) throw new AssertionError(message);
  }
}
