package dev.jonny.createroads.mixin;

import java.util.List;
import java.util.Set;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;
import org.spongepowered.asm.service.MixinService;

/** Signature-gate optional hybrid-server and Immersive Vehicles collision hooks. */
public final class CreateRoadsMixinPlugin implements IMixinConfigPlugin {
  @Override
  public void onLoad(String mixinPackage) {}

  @Override
  public String getRefMapperConfig() {
    return null;
  }

  @Override
  public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
    if (mixinClassName.endsWith("TunnelSoundPhysicsMixin")) {
      try {
        var target=MixinService.getService().getBytecodeProvider().getClassNode(targetClassName);
        return target.methods.stream().anyMatch(m->m.name.equals("evaluateEnvironment")
            && (m.desc.equals("(IDDDLnet/minecraft/sounds/SoundSource;Ljava/lang/String;Z)Lnet/minecraft/world/phys/Vec3;")
                || m.desc.equals("(IDDDLnet/minecraft/sounds/SoundSource;Lnet/minecraft/resources/ResourceLocation;F)Lnet/minecraft/world/phys/Vec3;")));
      } catch (Exception missing) {
        return false;
      }
    }
    if (mixinClassName.endsWith("CreateTrackGraphMixin")
        || mixinClassName.endsWith("CreateRailwayManagerMixin")) {
      try {
        var target = MixinService.getService().getBytecodeProvider().getClassNode(targetClassName);
        return target != null
            && target.methods.stream()
                .anyMatch(
                    m ->
                        m.name.equals(
                                mixinClassName.endsWith("CreateTrackGraphMixin")
                                    ? "connectNodes"
                                    : "putGraph")
                            && m.desc.endsWith(")V"));
      } catch (Exception missing) {
        return false;
      }
    }
    if (mixinClassName.endsWith("YouerMovementMixin")) {
      try {
        var target = MixinService.getService().getBytecodeProvider().getClassNode(targetClassName);
        return target != null
            && target.methods.stream()
                .anyMatch(
                    m ->
                        m.name.equals("hasNewCollision")
                            && m.desc.equals(
                                "(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/entity/Entity;Lnet/minecraft/world/phys/AABB;Lnet/minecraft/world/phys/AABB;)Z"));
      } catch (Exception unavailable) {
        return false;
      }
    }
    if (!mixinClassName.endsWith("ImmersiveVehiclesWorldMixin")) return true;
    try {
      ClassNode target =
          MixinService.getService().getBytecodeProvider().getClassNode(targetClassName);
      if (target == null) return false;
      String args =
          "(Lminecrafttransportsimulator/baseclasses/BoundingBox;"
              + "Lminecrafttransportsimulator/baseclasses/Point3D;";
      boolean compatible =
          target.methods.stream()
                  .anyMatch(
                      m ->
                          m.name.equals("updateBoundingBoxCollisions")
                              && m.desc.equals(args + "Z)V"))
              && target.methods.stream()
                  .anyMatch(
                      m -> m.name.equals("checkForCollisions") && m.desc.equals(args + "ZZ)Z"))
              && target.methods.stream()
                  .anyMatch(
                      m ->
                          m.name.equals("getBlockHardness")
                              && m.desc.equals(
                                  "(Lminecrafttransportsimulator/baseclasses/Point3D;)F"))
              && target.methods.stream()
                  .anyMatch(
                      m ->
                          m.name.equals("isBlockLiquid")
                              && m.desc.equals(
                                  "(Lminecrafttransportsimulator/baseclasses/Point3D;)Z"))
              && target.fields.stream()
                  .anyMatch(
                      f ->
                          f.name.equals("world")
                              && f.desc.equals("Lnet/minecraft/world/level/Level;"));
      if (!compatible)
        org.slf4j.LoggerFactory.getLogger("CreateRoads/IV")
            .warn("IV collision integration disabled: unsupported world-wrapper signatures.");
      return compatible;
    } catch (Exception missing) {
      return false;
    }
  }

  @Override
  public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

  @Override
  public List<String> getMixins() {
    return null;
  }

  @Override
  public void preApply(
      String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

  @Override
  public void postApply(
      String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
