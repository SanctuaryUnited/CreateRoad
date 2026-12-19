package dev.jonny.createroads;

import static org.junit.jupiter.api.Assertions.*;

import dev.jonny.createroads.math.V3;
import dev.jonny.createroads.module.RoadModule;
import dev.jonny.createroads.road.*;
import java.util.*;
import net.minecraft.nbt.*;
import org.junit.jupiter.api.Test;

class PersistenceTest {
  @Test
  void roadRoundTripPreservesGeometryOwnershipAndSettings() {
    var road = GeometryTest.straight(80);
    assertEquals(road, RoadCodec.road(RoadCodec.road(road)));
  }

  @Test
  void junctionAndModuleRoundTripKeepExactParametricAttachment() {
    UUID a = UUID.randomUUID(), b = UUID.randomUUID();
    var j =
        new RoadJunction(
            UUID.randomUUID(),
            new V3(0.5, 70, 13.125),
            List.of(new RoadJunction.Attachment(a, 3, 0.37), new RoadJunction.Attachment(b, 0, 0)),
            "Y",
            Set.of("no_u_turn"),
            "future_signal");
    assertEquals(j, RoadCodec.junction(RoadCodec.junction(j)));
    var m =
        new RoadModule(UUID.randomUUID(), "tunnel", List.of(a), Map.of("height", "6"))
            .withTunnelStyle(RoadModule.TunnelStyle.ARCHED);
    assertEquals(m, RoadCodec.module(RoadCodec.module(m)));
    assertEquals(List.of(a), m.withTunnelStyle(RoadModule.TunnelStyle.CIRCULAR).roads());
  }

  @Test
  void savedNetworkRestoresRoadsAndRebuildsCollisionIndex() {
    RoadNetwork network = new RoadNetwork();
    var road = GeometryTest.straight(80);
    network.put(road);
    CompoundTag tag = network.save(new CompoundTag(), null);
    RoadNetwork restored = RoadNetwork.load(tag, null);
    assertEquals(road, restored.road(road.id()));
    assertFalse(restored.isDirty());
    assertFalse(
        restored.collisions.query(new net.minecraft.world.phys.AABB(0, 79, 5, 1, 82, 6)).isEmpty());
  }

  @Test
  void existingSchemaOneJunctionRegeneratesAndDeletionRemovesItsCollision() {
    var f = JunctionMeshTest.fixture(270, 0, 0);
    RoadNetwork network = new RoadNetwork();
    network.put(f.parent());
    network.put(f.child());
    network.put(f.junction());
    CompoundTag saved = network.save(new CompoundTag(), null);
    saved.putInt("schema", 1); // Existing exact-anchor worlds remain supported.
    for (Tag value : saved.getList("junctions", Tag.TAG_COMPOUND))
      for (Tag attachment : ((CompoundTag) value).getList("attachments", Tag.TAG_COMPOUND))
        ((CompoundTag) attachment).remove("offset");
    RoadNetwork restored = RoadNetwork.load(saved, null);
    assertEquals(1, restored.geometry.patches().size());
    var corner = new net.minecraft.world.phys.AABB(4.2, 64, 4.2, 4.4, 64.1, 4.4);
    assertFalse(restored.collisions.query(corner).isEmpty());
    restored.removeJunction(f.junction().id());
    restored.refreshGeometry();
    assertTrue(restored.geometry.patches().isEmpty());
    assertTrue(
        restored.collisions.query(corner).isEmpty(),
        "Removing the junction must remove its infill collision");
  }

  @Test
  void unreadableEntriesAreKeptInTheSaveInsteadOfDeleted() {
    RoadNetwork network = new RoadNetwork();
    var road = GeometryTest.straight(80);
    network.put(road);
    CompoundTag saved = network.save(new CompoundTag(), null);
    var garbage = new CompoundTag();
    garbage.putString("id", "not-a-uuid");
    garbage.putString("marker", "keep-me");
    saved.getList("roads", Tag.TAG_COMPOUND).add(garbage.copy());
    saved.getList("junctions", Tag.TAG_COMPOUND).add(garbage.copy());
    saved.getList("modules", Tag.TAG_COMPOUND).add(garbage.copy());

    RoadNetwork restored = RoadNetwork.load(saved, null);
    assertEquals(road, restored.road(road.id()));
    assertNull(restored.readOnlyReason());
    CompoundTag resaved = restored.save(new CompoundTag(), null);
    for (String list : List.of("roads", "junctions", "modules"))
      assertTrue(
          resaved.getList(list, Tag.TAG_COMPOUND).contains(garbage),
          list + " entry that failed to load must be written back unchanged");
    assertEquals(2, resaved.getList("roads", Tag.TAG_COMPOUND).size());
  }

  @Test
  void newerSchemaLoadsReadOnlyAndSavesTheOriginalUnchanged() {
    RoadNetwork network = new RoadNetwork();
    var road = GeometryTest.straight(80);
    network.put(road);
    CompoundTag saved = network.save(new CompoundTag(), null);
    saved.putInt("schema", RoadNetwork.SCHEMA + 1);
    saved.putString("fieldFromTheFuture", "keep-me");

    RoadNetwork restored = RoadNetwork.load(saved, null);
    assertEquals(road, restored.road(road.id()), "Roads still load for rendering and collision");
    assertNotNull(restored.readOnlyReason());
    assertEquals(saved, restored.save(new CompoundTag(), null));
    assertThrows(
        IllegalArgumentException.class,
        () -> restored.install(null),
        "Edits must be refused on a save written by a newer schema");
  }
}
