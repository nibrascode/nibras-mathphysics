# Nibras Formulas & Calculator

This is a native Android app (Kotlin, Jetpack Compose, Material 3) for offline mathematics and physics. It was developed by **Nibras Code**.
- Package: `com.nibrascode.mathphysics`. The debug build uses the suffix `.debug`.
- minSdk 26 (Android 8.0). target/compileSdk 37.
- It does not use a WebView. The only permission it declares is CAMERA, for the optional AR viewer; it is requested at runtime only when AR (or the scanner's camera button) is used, and the scanner still takes photos through the system camera app or the photo picker. Google ML Kit adds INTERNET/ACCESS_NETWORK_STATE to the merged manifest (disclosed in the privacy policy); the app itself makes no network requests.

## Features
| Area | What is implemented |
|---|---|
| Calculator | Modes: standard, scientific, programmer (HEX/DEC/OCT/BIN, bitwise), fraction (exact rationals, mixed numbers) and complex. Also included: history, memory (MC/MR/M+/M−), `ans`, DEG/RAD/GRAD, and user-defined constants stored in Room plus built-in physical constants. |
| Symbolic/numeric engine | Own parser with correct precedence and implicit multiplication. Exact rational arithmetic and a simplifier. Derivatives with steps. Integrals (symbolic rules plus adaptive Simpson / Gauss–Kronrod style numerics). Limits. Linear/quadratic/cubic/quartic/polynomial and numeric solvers with **explained step-by-step solutions** (linear: move the constant, divide by the coefficient; quadratic: coefficients, discriminant, both roots substituted into the formula, Vieta check and factored form; every real solution is substituted back). Systems (2×2 by Cramer's rule with determinants, larger ones by Gauss–Jordan row operations, followed by a substitution check in every equation), inequalities, ODEs (numeric RK4, plus constant-coefficient closed forms). Matrices (exact determinant, inverse, RREF with row operations, rank, null space, characteristic polynomial, eigenvalues). Vectors, complex numbers, statistics/regression, distributions, number theory, combinatorics, series, triangle solver (including the ambiguous SSA case) and coordinate geometry. Every result is labelled **Exact** or **Approximate**. |
| Graphing | Up to 6 functions. Pinch-zoom and two-finger pan. Touch trace. Automatic roots, extrema and intersections in the visible range, using a sign-change scan plus Brent's method, with poles filtered out. |
| Physics | 185 formulas in 31 topics and 6 modules. The **universal formula solver** solves for any variable: symbolic isolation, with a numeric fallback. It shows steps with substituted SI values, uses unit pickers per quantity, checks dimensional consistency, applies domain constraints (positive / acute angle) with rejected candidates, notes periodic solutions, and gives a plain-language explanation ("if m doubles, F doubles"). |
| Formula calculator | Every one of the 185 formulas solves for **any** of its variables (627 formula/unknown pairs, all covered by a round-trip unit test that enters the knowns in non-SI units). Each input has a unit picker with conversion, inline validation (number, > 0, ≥ 0, 0–90°) and, where it fits, a **table button** that inserts a reference value: CODATA 2022 constants (NIST), and densities, specific and latent heats, resistivities, thermal conductivity and expansion, refractive indices, friction coefficients, speeds of sound and planetary surface gravity. The result has a unit picker and a significant-figures choice (auto/3/4/6/8). Steps show the rearrangement and the substitution. **Open in the equation solver** sends the substituted equation (SI, radians) to the general solver. A searchable **Reference tables** screen copies any value. |
| Quizzes | Per-topic quizzes (maths, physics, chemistry, geometry, mixed) built from generated numeric questions (equations, derivatives, the formula catalogue, molar masses, bond angles, volumes) plus a curated bank, each with four options and an explanation. XP, levels, a daily streak and 11 badges are stored locally (DataStore). |
| AR mode | **View in AR** on the 3D solids and molecules places the current model (with the slider values) on a real horizontal surface using ARCore: plane detection, tap to place, pinch to resize, drag to rotate. Meshes are built at runtime from the app's own geometry (no glTF assets). ARCore is declared *optional*: the button is shown only when ARCore reports the device as supported, and the app installs on every device. |
| Live figures | About 45 formulas show a live figure: projectile, pendulum, spring, lens, circuits, Snell, waves, circular motion, orbits, 3D solids, free fall and blocks/incline. Each known value has a slider. Results and the figure update while you drag. Projectile, pendulum, spring, circular motion, orbits and free fall have a **2D / 3D** switch and open as rotatable 3D scenes; the pyramid formula has a 3D figure too. |
| 3D module | Own software renderer on a Compose Canvas, with no GL or 3D engine: perspective projection, back-face culling and depth sorting, three-point lighting (diffuse, specular, hemisphere ambient, rim) with smooth vertex normals and per-material highlights, soft floor shadows, gradients and haloed labels. Detail drops automatically while a finger is on the view. One finger rotates (with inertia), two fingers zoom and pan; every 3D view has a full-screen button (immersive, any orientation; back gesture exits). Animated scenes play by default with play/pause, solids and surfaces auto-rotate gently when idle, and changed values glide into place. With system animations turned off, scenes start paused and nothing auto-rotates. Contents: 14 solids with live volume, area, lateral/base area, diagonal and slant height from sliders; surfaces z=f(x,y); parametric curves and surfaces; 3D vectors (dot, cross, angle); a force diagram (resultant and direction angles); electric field lines (RK4); Kepler orbits in 3D (animated); a spherical pendulum (RK4, with L_z and energy-drift readout); and a 3D spring. Solids show labelled dimension arrows (a, b, c, r, R, h) that follow the sliders. The projectile simulation and the grapher also have a 3D view (the grapher draws each function as a ribbon with its area wall). |
| Science (3D) | **Chemistry:** 11 rotatable ball-and-stick / space-filling molecules (H₂O, CO₂, CH₄, NH₃, O₂, N₂, HCl, C₂H₅OH, C₆H₆, C₂H₄, C₂H₂) with CPK colours, bond orders, measured bond lengths and angles, shape and molar mass. **Electricity & magnetism:** 3D field lines of up to 5 editable point charges (with a probe for E), magnetic field of a straight wire and of a solenoid (Biot–Savart field lines), a DC circuit calculator (series/parallel, per-resistor V/I/P) and an Ohm's-law calculator (any two of V, I, R, P). **Waves & optics:** a 3D two-source interference surface (instantaneous or amplitude, phase control, maxima/minima counts) and ray diagrams for converging/diverging lenses and concave/convex mirrors with image distance, magnification and image nature. The 3D views use the shared renderer (lighting, materials, shadows, fullscreen, idle auto-rotation for molecules and fields, flowing field-line sparks, play/pause, reduced-motion aware). |
| Simulations | Animated simulations, each with sliders and live outputs: projectile (exact vs RK4 with quadratic drag), free fall (with drag), incline with static/kinetic friction and force arrows, pendulum (RK4, small-angle vs exact AGM period), damped spring (regimes), RC charging and RLC AC with a resonance curve, wave superposition (beats) and standing waves, planetary orbit (velocity-Verlet), and a thin-lens ray diagram. |
| Unit converter | 24 categories, including the 18 required. Uses 34-digit BigDecimal and shows a table of all units. |
| Scanner | Take a photo with the system camera or pick an image. Then rotate, crop with draggable corners, and run **ML Kit Text Recognition (bundled model, on-device, offline)**. The recognised text is editable. OCR clean-up turns superscripts/subscripts, ×, ÷, :, unicode dashes, decimal commas, exercise labels ("1)", "Solve:") and O/0, l/1 confusions into solver syntax. The most likely equation line is pre-selected (every line can be picked as a chip), a quick preview of the solution is shown, two or more equations in several variables can be sent to the system solver, and expressions go to the simplifier. If CAMERA ever ends up in the merged manifest, the scanner asks for it before opening the camera; a denial falls back to the gallery. |
| Favorites & history | Star any formula, math tool, science module, 3D tool, simulation, the converter or the scanner from its top bar. Starred screens appear as quick-access chips on the Math and Physics tabs and in More → Favorites. History is stored locally in Room and can be searched, filtered (calculator, algebra, calculus, physics, other) and re-opened with one tap; equations, systems and expressions re-open with their input filled in, and formula entries re-open the formula. |
| Storage | Room (history and custom constants) and DataStore (theme, angle unit, precision, memory, premium flag, favorites). |
| Export | PDF export of any result with steps (Android `PdfDocument`, RTL-aware), shared via FileProvider. |
| Languages | en, az, ar, tr, ru, fr, de, es, pt, id (`values-in`) and ur. The app has 985 strings per locale. It supports RTL for Arabic and Urdu, while math notation is always shown LTR. The in-app language picker uses per-app locales (AppCompat). |

## Build
```
./gradlew testDebugUnitTest      # 81 JVM tests (engine, physics, simulations, 3D geometry and rendering, UI logic)
./gradlew assembleDebug          # per-ABI + universal debug APKs
./gradlew bundleRelease          # AAB (R8 + resource shrinking)
./gradlew assembleRelease        # per-ABI + universal release APKs
```
Toolchain: JDK 21, Gradle 9.6, AGP 9.5.3 (built-in Kotlin 2.4.20), Compose BOM 2026.11.01.

### Signing
Release signing is read **only** from environment variables:
- `NMP_KEYSTORE_PATH`
- `NMP_KEYSTORE_PASSWORD`
- `NMP_KEY_ALIAS`
- `NMP_KEY_PASSWORD`
- optionally `NMP_VERSION_CODE`

Without them, release outputs are **unsigned**. Before installing an unsigned APK, sign it with `apksigner` (or use Play App Signing for the AAB). No keystore is stored in the repo.

## Premium
- **Always free:** calculators, the equation solver, basic formulas, unit conversion, basic solids, graphs and simulations.
- **Premium:** advanced 3D (torus/ellipsoid/capsule, surfaces, parametric plots, field lines, orbits, spherical pendulum), the 20 premium formulas, unlimited history (free keeps 50) and PDF export.
- **Google Play Billing is not integrated yet.** `BuildConfig.PREMIUM_ENFORCED = false`, so every feature is unlocked and nothing is sold. To ship it, add Play Billing in `PremiumScreen` (marked `TODO(billing)`), call `SettingsRepository.setPremium(true)` on a verified purchase, and flip `PREMIUM_ENFORCED` to `true` in `app/build.gradle.kts`.

## Known limitations (honest list)
- **Symbolic engine.** It is not a full CAS: no symbolic integration by parts/partial fractions for every case, no symbolic eigenvectors, and no general symbolic ODE solving beyond constant-coefficient linear ODEs. In those cases it falls back to numerics, clearly marked *Approximate*. If it fails, it says so; it never returns a fabricated result.
- **Scanner.**
  - It recognises printed text lines. It does **not** understand 2D layout (stacked fractions, exponents written as superscripts, matrices), and handwriting support is limited to what ML Kit's Latin model can read. The user edits the result before solving.
  - The bundled OCR model adds about 7–11 MB of native code per ABI. That is why per-ABI APKs are produced; Google Play serves only one ABI from the AAB.
- **Graph analysis.** It is numeric and limited to the visible range. Tangential roots without a sign change (e.g. x²) are found as extrema, not roots.
- **3D renderer.** It uses the painter's algorithm, so intersecting surfaces can show minor sorting artefacts. It is intentionally lightweight, with no GPU.
- **Simulations.** They are idealised: point masses, no rolling, linear viscous damping, and quadratic drag in the projectile and free-fall models.
- **Translations.** They were written for this project and have not been reviewed by professional native-speaker translators.
- **Billing.** Not integrated (see Premium).

## Licenses
- AndroidX, Jetpack Compose, Room, DataStore, Navigation and Kotlin: Apache License 2.0.
- Google ML Kit Text Recognition: ML Kit Terms of Service.
- The math, physics, simulation and 3D engines were written from scratch for this project. Open-source projects were used only as conceptual references; no code was copied.

## Android 9 / HarmonyOS compatibility (1.0.1)
minSdk is 26, so never use Java/Android APIs newer than that without a version check. 1.0.0 crashed on Android 9 (EMUI 9) and HarmonyOS 4 the first time the calculator engine ran, because `BigInteger.TWO` and `BigInteger.sqrt()` only exist from API 33. Use `engine/core/Compat.kt` (`BIG_TWO`, `isqrt()`); `./gradlew lintRelease` now fails the build on `NewApi` errors and runs in CI.

## Privacy policy consent
On first launch `privacy/PrivacyConsentDialog` asks the user to read and accept the privacy policy (https://m.nibrascode.com/formulas/, localized per app language). Disagree closes the app; Agree is remembered. The policy link is also in Settings and About.
