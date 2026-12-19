# Exact Youer GameTest fixture

Use only a disposable local server/world. This is QA tooling, not a runtime dependency and not an addon to install on a public server.

The source agent enables the production-disabled NeoForge GameTest registration and prints Minecraft's test-command summary. It does not patch entity movement, collision, protection or mod behavior. A separate normal startup without the agent is also required.

Compile/package with Java 21 from this directory:

```sh
mkdir -p classes
javac --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED -d classes EnableGameTestsAgent.java
```

Write `Premain-Class: EnableGameTestsAgent` plus a final blank line to `MANIFEST.MF`, then:

```sh
jar cfm enable-gametests-agent.jar MANIFEST.MF -C classes .
java --add-exports java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED -javaagent:enable-gametests-agent.jar -Dneoforge.enableGameTest=true -Dneoforge.enabledGameTestNamespaces=create_roads -Dcreate_roads.requireIVTests=true -jar /path/to/youer-server.jar --nogui
```

Install the built mod and separately obtained compatible IV 24.0.0 in the disposable server's mods folder. Use a new flat world (`level-type=minecraft:flat`) so terrain cannot occupy lighting fixture locations outside the small empty test template. After startup, run `execute positioned 0 80 0 run test runall` in the server console. Wait for both the completed test count and required-test success summary; inspect failures and stop normally. No server binaries, IV JAR, compiled QA agent, worlds or accounts are included in this source checkpoint.

Tested exact server/version and evidence are recorded in `docs/SERVER_COMPATIBILITY.md` and `docs/ROADS_2_TEST_RESULTS.md`.
