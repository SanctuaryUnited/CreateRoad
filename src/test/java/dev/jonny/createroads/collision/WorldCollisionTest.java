package dev.jonny.createroads.collision;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import org.junit.jupiter.api.Test;

class WorldCollisionTest {
  @Test
  void enteringRailIsNewButTouchingItIsNotPenetration() {
    var rail = Shapes.create(new AABB(1, 0, 0, 1.2, 1, 4));
    var before = new AABB(.4, .1, 1, 1, 1.9, 1.6);
    assertFalse(RoadCollisionAccess.entersNewShape(List.of(rail), before, before));
    assertTrue(RoadCollisionAccess.entersNewShape(List.of(rail), before, before.move(.1, 0, 0)));
  }

  @Test
  void existingOverlapAllowsLeavingAndDistantDeckIsNotNewCollision() {
    var rail = Shapes.create(new AABB(1, 0, 0, 1.2, 1, 4));
    var before = new AABB(.9, .1, 1, 1.5, 1.9, 1.6);
    assertFalse(RoadCollisionAccess.entersNewShape(List.of(rail), before, before.move(-.8, 0, 0)));
    var upper = Shapes.create(new AABB(0, 8, 0, 10, 8.22, 10));
    assertFalse(RoadCollisionAccess.entersNewShape(List.of(upper), before, before.move(.2, 0, 0)));
  }

  @Test
  void deckEntryIsRejectedAndSeparateSideRemainsOpen() {
    var deck = Shapes.create(new AABB(0, -.22, 0, 4, 0, 4));
    var before = new AABB(1, .1, 1, 1.6, 1.9, 1.6);
    assertTrue(RoadCollisionAccess.entersNewShape(List.of(deck), before, before.move(0, -.2, 0)));
    assertFalse(RoadCollisionAccess.entersNewShape(List.of(deck), before, before.move(5, -.2, 0)));
  }
}
