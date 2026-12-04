# LiveWatchFace

Two Wear OS watch faces, each in its own folder with its own Gradle project and workflow.

| Folder | Face | Format | Workflow | Release tag |
|---|---|---|---|---|
| `watchsky/` | WatchSky | Jetpack Kotlin (legacy) | `build-watchsky.yml` | `watchsky-v*` |
| `spiralis/` | Spiralis | Watch Face Format 5 (XML) | `build-spiralis.yml` | `spiralis-v*` |

Each workflow runs only when its own folder changes. Releases are published when you push a
matching tag, for example `git tag spiralis-v2.0 && git push origin spiralis-v2.0`.

Note: since January 2026, Wear OS requires the Watch Face Format for installing watch faces.
WatchSky is still a Jetpack Kotlin face, so it needs to be ported to WFF before it will install
on current devices. See `watchsky/README.md`.
