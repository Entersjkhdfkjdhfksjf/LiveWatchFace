# LiveWatchFace

Two Wear OS watch faces, each in its own folder with its own Gradle project and workflow.

| Folder | Face | Format | Workflow | Release tag |
|---|---|---|---|---|
| `watchsky/` | WatchSky | Watch Face Format 1 (XML) | `build-watchsky.yml` | `watchsky-v*` |
| `spiralis/` | Spiralis | Watch Face Format 1 (XML) | `build-spiralis.yml` | `spiralis-v*` |

Each workflow runs only when its own folder changes. Releases are published when you push a
matching tag, for example `git tag spiralis-v2.0 && git push origin spiralis-v2.0`.

Both faces are resource-only WFF 1 bundles (Wear OS 4+, API 33+). Before every build, the workflows run
the official WFF validator on `res/raw/watchface.xml` (`tools/wff-validator.jar`) and
`tools/check-wff-package.py` on the manifest and `res/xml/watch_face_info.xml`.
