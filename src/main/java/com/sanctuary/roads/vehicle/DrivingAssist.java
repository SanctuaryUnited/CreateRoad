package com.sanctuary.roads.vehicle;

import dev.jonny.createroads.road.RoadNetwork;
import java.util.UUID;
import net.minecraft.util.Mth;

/** Retains the rebuild's bend and stop-line behavior on the dev4 graph. */
final class DrivingAssist {
  record Advice(boolean drift, float steer, double limit) {}
  private record Stop(UUID road, UUID junction, int approach) {}

  private Stop stopping, released;
  private boolean lifted;
  private int stoppedTicks;

  Advice advise(RoadNetwork network, LaneAssist.Location lane, double speed, float pedal,
      boolean brakeAssist, int autoDrift, boolean manualDrift, double frontOverhang, boolean cruise) {
    var a = lane.forward(lane.distance());
    var b = lane.forward(lane.distance() + lane.direction() * (3 + speed * 12));
    double angle = Mth.wrapDegrees(Math.toDegrees(Math.atan2(-b.x(), b.z()) - Math.atan2(-a.x(), a.z())));
    double bend = Math.abs(angle);
    boolean sharp = bend > 18;
    boolean drift = speed > .12 && bend > 4
        && (autoDrift == 3 || autoDrift == 1 && !sharp || autoDrift == 2 && sharp);
    double limit = brakeAssist && sharp && !drift && !manualDrift ? .24 : Double.POSITIVE_INFINITY;

    Stop active = null;
    double distanceToStop = Double.POSITIVE_INFINITY;
    if (brakeAssist) {
      for (var patch : network.geometry.forRoad(lane.road().id())) {
        for (var approach : patch.approaches()) {
          if (!approach.road().equals(lane.road().id()) || approach.sign() != -lane.direction()
              || !approach.stopVisible() || !approach.incoming().contains(lane.lane())) continue;
          var junction = network.junction(approach.junction());
          if (junction == null) continue;
          for (var attachment : junction.attachments()) {
            if (!attachment.road().equals(lane.road().id())) continue;
            double distance = (lane.path().distance(attachment.segment(), attachment.t())
                - lane.distance()) * lane.direction() - approach.stop() - frontOverhang;
            if (distance < -.8 || distance > Math.max(12, speed * speed / .055 + 4)
                || distance >= distanceToStop) continue;
            active = new Stop(lane.road().id(), approach.junction(), approach.sign());
            distanceToStop = distance;
          }
        }
      }
    }
    if (active == null) {
      stopping = released = null;
      lifted = false;
      stoppedTicks = 0;
    } else if (!active.equals(released)) {
      if (!active.equals(stopping)) {
        stopping = active;
        lifted = false;
        stoppedTicks = 0;
      }
      if (speed < .04) {
        if (cruise && distanceToStop <= .4 && ++stoppedTicks >= 20) released = active;
        if (pedal <= 0) lifted = true;
        else if (lifted) released = active;
      } else stoppedTicks = 0;
      if (!active.equals(released)) {
        limit = Math.min(limit, Math.sqrt(Math.max(0, distanceToStop) * .045));
        drift = false;
      }
    }
    return new Advice(drift, (float) Math.signum(angle), limit);
  }
}
