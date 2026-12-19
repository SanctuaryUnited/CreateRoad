package dev.jonny.createroads.module;

import static org.junit.jupiter.api.Assertions.*;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

class LightOwnershipTest {
  @Test
  void nodeOwnershipSurvivesReloadWithOriginalAirAndBrightness() {
    var data = new RoadLightManager.Ownership();
    long cave = new BlockPos(-31, 72, 48).asLong(), sky = new BlockPos(64, 120, -65).asLong();
    data.nodes.put(cave, 16 | 12);
    data.nodes.put(sky, 15);
    var loaded = RoadLightManager.Ownership.load(data.save(new CompoundTag(), null), null);
    assertEquals(data.nodes, loaded.nodes);
    assertEquals(12, loaded.nodes.get(cave) & 15);
    assertEquals(1, loaded.nodes.get(cave) >> 4);
    assertEquals(0, loaded.nodes.get(sky) >> 4);
  }
}
