# Oryn preview updates

The test updater checks the public GitHub Releases feed for published prereleases
named `oryn-preview-<Android CI run number>`. It downloads the single raw
`oryn-preview.apk` asset directly from GitHub, not a workflow ZIP. Stable/release
builds do not switch to this channel. GitHub Releases assets do not use the
Actions artifact retention window; keep them available for testers.

## Publish from the test channel

1. Review and integrate the intended revision on `release/reading-experience`.
2. Run **Android CI** on that branch with **publish_preview** enabled. Normal
   builds and pull requests cannot publish. Both the build/signature job and the
   Android emulator job must pass first.
3. The publishing job prepares a draft, uploads the previously verified APK,
   confirms GitHub's asset SHA-256, then publishes it as a prerelease. It never
   overwrites an existing preview or changes the stable release. If a failed
   run leaves a draft, inspect it before removing it or running a fresh build.
4. Test migration from the preceding same-signature Oryn build without
   uninstalling: open Settings → App Updates, check, download, confirm in the
   Android installer, and verify that the version or CI build and library data
   survive. Then check again: the app should report that it is up to date.

An already-installed build using the retired Actions ZIP lookup cannot discover
this new channel. Install the first same-signature bridge APK over it once, using
the signed APK supplied for testing. Do not uninstall just to switch updaters.
If Android refuses the upgrade, check the existing signing identity rather than
overriding installer checks.
