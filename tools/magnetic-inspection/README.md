# Magnetic fixture exporter

MagneticMeshExport.java runs with Java 21 and the normal NeoForge development runtime classpath for this source tree. Compile it with annotation processing disabled. Launch dev.jonny.createroads.magnetic.MagneticMeshExport on that classpath from a scratch directory. It writes runtime-generated render faces and lane/turnout polylines under renders. Pass reference to export only the straight asset. The fixtures use arranged anchor poses and the same MagneticDeckMesh.networkMesh method called by the client renderer.

The inspection archive includes the exported CSVs. Each face row has the part, material, decimal RGB, four 3D points in Minecraft axes, and four UV pairs. Triangles repeat the last point. Lane CSVs contain a line identifier and ordered XYZ samples. Each separate fixture uses block units and its own origin.

The source tests are available through the ordinary build and runGameTestServer Gradle tasks. The Blender intersection audit is a surface-triangle check. It does not cover decorative overlays, vehicle physics or every shell face.
