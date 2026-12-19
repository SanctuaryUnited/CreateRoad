package com.sanctuary.roads.vehicle;

import dev.jonny.createroads.collision.RoadCollisionAccess;
import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.road.*;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;

record RoadContact(float pitch, float offset) {
  static RoadSettings.Surface surface(RoadNetwork network, V3 point) {
    RoadSpline selected = null;
    double best = 1;
    for (var road : network.roads()) {
      if (!network.connections.nearRay(road, point, new V3(0, 1, 0), 0)) continue;
      var hit = road.nearest(point, network.connections.samples(road));
      if (hit == null || hit.position().sub(point).horizontal() > road.settings().maxWidth() / 2) continue;
      double dy = Math.abs(hit.position().y() + RoadMeshBuilder.SURFACE_OFFSET - point.y());
      if (dy < best) {
        best = dy;
        selected = road;
      }
    }
    return selected == null ? null : selected.settings().surface();
  }

  static RoadContact sample(RoadVehicle vehicle) {
    var model = vehicle.model();
    double front = model.frontAxle(), rear = model.rearAxle();
    double yaw = Math.toRadians(vehicle.getYRot());
    double x = -Math.sin(yaw), z = Math.cos(yaw);
    double depth = Math.max(front, -rear) * .45 + .5;
    double a = ground(vehicle, vehicle.position().add(x * front, 0, z * front), depth, depth);
    double b = ground(vehicle, vehicle.position().add(x * rear, 0, z * rear), depth, depth);
    if (!Double.isFinite(a) || !Double.isFinite(b)) return null;
    double grade = (a - b) / (front - rear);
    if (Math.abs(grade) > .65) return null;
    double center = b - grade * rear;
    return new RoadContact((float) -Math.toDegrees(Math.atan(grade)),
        (float) Math.clamp(center - vehicle.getY(), -1.5, .35));
  }

  static double ground(RoadVehicle vehicle, Vec3 position, double drop, double rise) {
    double x = position.x, z = position.z;
    var start = position.add(0, rise, 0);
    var end = position.add(0, -drop, 0);
    var level = vehicle.level();
    var block = level.clip(new ClipContext(start, end, ClipContext.Block.COLLIDER,
        ClipContext.Fluid.NONE, vehicle));
    double height = block.getType() == HitResult.Type.BLOCK
        ? block.getLocation().y : Double.NEGATIVE_INFINITY;
    var bounds = new AABB(x - .002, end.y, z - .002, x + .002, start.y, z + .002);
    for (var shape : RoadCollisionAccess.query(level, bounds, vehicle)) {
      var hit = shape.clip(start, end, net.minecraft.core.BlockPos.ZERO);
      if (hit != null) height = Math.max(height, hit.getLocation().y);
    }
    return height;
  }
}
