# Shadow wiring (cybernhl fork)

This fork keeps upstream Element X code as-is and mounts our own code from
`cybernhl/element-x-android-shadow` as the `shadow/` submodule.

Stages:
1. Shadow wiring: server token login entry points (a11237aefa).
2. CMP stage 1: JetBrains Compose Multiplatform build setup + shadow-ui (7f2e58a7ec).
3. CI verification: Actions enabled on the fork; this note triggers the first
   APK Build run on develop to verify assembleDebug with the wiring above.
4. Quality + login CMP extraction: Ktlint/Konsist/Detekt/lint/Compose and
   screenshot tests green; login password View/Presenter/State/Event moved to
   shadow-ui commonMain, Appyx Node shell stays in the fork. Known fork-only
   failures: Enterprise APKs, forbidden patterns and Codecov upload need
   secrets this fork does not have.
