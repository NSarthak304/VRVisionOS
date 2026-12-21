# Testing

| What | How |
|---|---|
| Core logic | `./run-core-tests.sh` (no Android SDK needed) |
| Lint, APK, AAB, emulator smoke test | `.github/workflows/build.yml` (`ci/smoke.sh`) |
| Android apps: real pairing, helper and windows | `.github/workflows/native-e2e.yml` (`ci/native-e2e/run.sh`) |
| Phone screens: setup and tabs | `.github/workflows/phone-ui.yml` (`ci/phone-ui/run.sh`) |
| Platform calls used by Android apps | `.github/workflows/native-probe.yml`; its Android 12 job fails by design of the check |

Releases are made only from `main`, after the build and smoke jobs pass. The end-to-end test is a
separate workflow and does not block a release by itself.

The README's "What has been tested" table says what each result does and does not show.
