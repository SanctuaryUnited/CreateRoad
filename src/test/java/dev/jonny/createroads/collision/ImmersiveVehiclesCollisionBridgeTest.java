package dev.jonny.createroads.collision;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.junit.jupiter.api.Test;

class ImmersiveVehiclesCollisionBridgeTest {
  public static class Point {
    public double x, y, z;

    public Point(double x, double y, double z) {
      this.x = x;
      this.y = y;
      this.z = z;
    }
  }

  public static class Box {
    public final Point globalCenter = new Point(.5, 1.2, .5);
    public final Point currentCollisionDepth = new Point(0, 0, 0);
    public final List<Object> collidingBlockPositions = new ArrayList<>();
    public double widthRadius = .2, heightRadius = .25, depthRadius = .2;
  }

  static VoxelShape road(double top) {
    return Shapes.box(0, top - .22, 0, 1, top, 1);
  }

  @Test
  void fallingWheelGetsSignedDepthAndGroundContact() throws Exception {
    var b = new Box();
    ImmersiveVehiclesCollisionBridge.merge(List.of(road(1)), b, new Point(0, -.1, 0), false);
    assertEquals(-.05, b.currentCollisionDepth.y, 1e-9);
    assertEquals(0, b.currentCollisionDepth.x);
    assertEquals(1, b.collidingBlockPositions.size());
  }

  @Test
  void deeperNativeBlockContactIsPreserved() throws Exception {
    var b = new Box();
    b.currentCollisionDepth.y = -.2;
    Object nativeContact = new Point(-1, 0, 0);
    b.collidingBlockPositions.add(nativeContact);
    ImmersiveVehiclesCollisionBridge.merge(List.of(road(1)), b, new Point(0, -.5, 0), false);
    assertEquals(-.2, b.currentCollisionDepth.y);
    assertSame(nativeContact, b.collidingBlockPositions.getFirst());
  }

  @Test
  void clampedCorrectionCannotExceedRequestedMotion() throws Exception {
    var b = new Box();
    ImmersiveVehiclesCollisionBridge.merge(List.of(road(1)), b, new Point(.02, -.01, -.03), true);
    assertEquals(.02, b.currentCollisionDepth.x, 1e-9);
    assertEquals(-.01, b.currentCollisionDepth.y, 1e-9);
    assertEquals(-.03, b.currentCollisionDepth.z, 1e-9);
  }

  @Test
  void undersideContactUsesPositiveCorrection() throws Exception {
    var b = new Box();
    b.globalCenter.y = .6;
    ImmersiveVehiclesCollisionBridge.merge(List.of(road(1)), b, new Point(0, .1, 0), false);
    assertEquals(.07, b.currentCollisionDepth.y, 1e-9);
  }

  @Test
  void stackedRoadsUseHighestIntersectingDeck() throws Exception {
    var b = new Box();
    ImmersiveVehiclesCollisionBridge.merge(
        List.of(road(1), road(1.1), road(4)), b, new Point(0, -.5, 0), false);
    assertEquals(-.15, b.currentCollisionDepth.y, 1e-9);
  }

  @Test
  void touchingSurfaceAndZeroMotionDoNotInventContacts() throws Exception {
    var b = new Box();
    b.globalCenter.y = 1.25;
    ImmersiveVehiclesCollisionBridge.merge(List.of(road(1)), b, new Point(0, -.1, 0), false);
    assertTrue(b.collidingBlockPositions.isEmpty());
    b.globalCenter.y = 1.2;
    ImmersiveVehiclesCollisionBridge.merge(List.of(road(1)), b, new Point(0, 0, 0), false);
    assertTrue(b.collidingBlockPositions.isEmpty());
  }
}
