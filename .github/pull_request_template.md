## What and why

<!-- What does this change, and what problem does it solve? Link any issue: Fixes #123 -->

## Version bump

<!-- Pick one and say why. See CONTRIBUTING.md. -->
- [ ] MAJOR: breaking. Protocol or save-schema change, removed content, or changed defaults. Upgrade steps are below.
- [ ] MINOR: new backward-compatible feature
- [ ] PATCH: backward-compatible bug fix
- [ ] None: docs, CI or tests only

**Upgrade steps (MAJOR only):**

## Checklist

- [ ] `CHANGELOG.md` has an entry under `## [Unreleased]` (unless the bump is None)
- [ ] `./gradlew build` passes (unit tests and archive verification)
- [ ] `./gradlew runGameTestServer` passes, or failures are explained below
- [ ] Save schema / network protocol unchanged, or the change is called out above
- [ ] `docs/SERVER_COMPATIBILITY.md` records what was and wasn't tested (for gameplay or sync changes)

## Testing

<!-- What you ran, and on which environments (stock NeoForge, Youer, real client, shaders...). Say what you could not test. -->
