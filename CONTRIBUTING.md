# Contributing to Create: Roads

## Building

You need JDK 21. Gradle downloads everything else.

```sh
./gradlew build              # compile, unit tests, verify the JAR
./gradlew runGameTestServer  # GameTests on a headless NeoForge dedicated server
./gradlew runClient          # play-test in a dev client
```

The JAR is written to `build/libs/create_roads-<version>.jar`.

The target is Minecraft 1.21.1 and NeoForge 21.1.248. Don't change the NeoForge
or Minecraft version in a normal pull request.

## Workflow

1. Branch from `main`. Use a short descriptive name such as `fix/anchor-break` or `feat/parking-cap`.
2. Make the change, with tests where possible: unit tests in `src/test`, GameTests in `src/main/java/.../gametest`.
3. Add a line to `CHANGELOG.md` under `## [Unreleased]`, in the right group (Added, Changed, Removed, Fixed, Security or Breaking).
4. Open a pull request and fill in the template, including the version bump it needs.
5. CI must pass before merging. It runs the build and unit tests, and the GameTests.

`main` only changes through pull requests.

## Versioning

Create: Roads follows [Semantic Versioning](https://semver.org). The version is set in one
place, `mod_version` in `gradle.properties`, and generated into `neoforge.mods.toml`.

- **MAJOR**: breaking changes. These include a new network protocol (clients and servers must
  match), a save-schema change older builds can't read, removed items, blocks or commands, or
  changed defaults. Say how to upgrade.
- **MINOR**: backward-compatible features.
- **PATCH**: backward-compatible bug fixes.

## Releasing

1. In a pull request, set `mod_version` in `gradle.properties` to the new version. In
   `CHANGELOG.md`, rename `## [Unreleased]` to `## [X.Y.Z] - YYYY-MM-DD` and add a fresh,
   empty `## [Unreleased]` above it.
2. Merge it, then tag the merge commit and push the tag:
   ```sh
   git tag vX.Y.Z
   git push origin vX.Y.Z
   ```
3. The Release workflow checks that the tag matches `mod_version`. It builds and tests the
   mod, then publishes a GitHub release with the JAR, its SHA-256 and the changelog section.

## Licence

By contributing you agree that your contribution is licensed under the MIT License (`LICENSE`).
