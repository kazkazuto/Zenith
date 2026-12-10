# Zenith

Fabric client mod for Minecraft 26.1.2, made for the DragSim server. Java, Gradle, mixins.
The game names are unobfuscated. Mixins that might not find their target use `require = 0`,
because a failed injection crashes the game on startup.

## Branches
- `dev`: where all work happens. Only dev holds staff-notes.md, the gametest, check.yml, this file and tools/.
- `check`: CI. `git push -f origin dev:check` builds the mod and runs the gametest, which
  launches the game and takes screenshots. Screenshots and latest.log go to the `shots` branch.
- `main` and `release`: written only by tools/release.sh. Never edit them by hand.

## Releasing
Release ONLY when the user says "release".
1. Bump the version in gradle.properties (`mod_version`), Changelog.java (`VERSION`, plus a new
   `Release` entry), release-notes.md and .github/workflows/check.yml (the jar name).
2. Put only the new version in release-notes.md. Discord posts only the newest release.
3. Put staff-only changes ONLY in staff-notes.md, under a "## Zenith X.Y.Z" header. Replace the whole file each release (like release-notes.md): the staff Discord post sends the whole file, so
   older versions in it get reposted. They must never
   appear in release-notes.md, Changelog.java or the README.
4. Commit on dev, check that CI passes, then run `tools/release.sh`.
5. The publish workflow posts to Discord. Check it with `gh run list --workflow publish.yml`.
6. Give the user the changelog in a copy-paste code block.

## Rules
- Staff-only features are gated by `Staff.is()`. Freecam, player ESP, 0-ping terminals, anti-debuff,
  fmap edit and scan, /follow and its noclip are all staff-only.
- Discord webhook URLs are repo secrets. Never put them in the repo.
- Never credit Lazarus or Lauchy.
- American spelling. Describe features clearly, in Zenith's own words.
