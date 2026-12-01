# Perfetto follow-up — 2026-12-01

## Observations from supplied trace
The ftrace scheduling window is 32.884 s, not the entire capture. In process 26200:
- 675 complete Choreographer frame slices; median 19.71 ms, p95 93.00 ms, maximum 728.4 ms.
- Worst frame: 659.8 ms in measure/layout; 695.1 ms of main-thread scheduled CPU time. RenderThread used 12.4 ms of scheduled CPU time within that interval. This is evidence for a main-thread bottleneck, not proof that GPU is irrelevant.
- 3,314 recomposition events, 2,728 deactivations, 3,407 onForgotten events, 1,460 rememberAsyncImagePainter events, 4,482 TextStringSimpleNode measurement events.
- Process CPU total 70.29 CPU-seconds; Main 23.65, RenderThread 9.76, JIT 4.08. CPU-seconds are additive across cores; overlapping trace slices must not be summed as exclusive times.
- RenderThread detailed slices were not retained in this extraction. No GPU busy percentage, thermal throttling cause or actual present-deadline classification can be inferred from these numbers.

## Changes
- Bounded lazy retention for the library grid, expanded Home grid and Details list; preserve platform defaults on low-RAM devices. Keep default nested rails to avoid multiplying the offscreen workload. No eager catalog composition.
- Preserve fixed thumbnail sizing and fallback in constrained layouts; allocate episode editor state only on demand.
- Outgoing Details collections and scrolling use their active lifecycle; Library scrolling cannot continue on an inactive route.
- Reuse gradient draw caches and placement spring without removing visual effects or changing timing.
- Move host signal mapping off Main; remove repeated per-episode set and per-card metadata allocations.
- Include a small hand-authored profile for UI hot paths and the existing ProfileInstaller in regular builds. R8 is already enabled for official releases; preview workflow disables it deliberately and is not changed. Profile packaging/installation and performance remain unverified.

## Audited but not changed
- Normal bottom-bar rendering already disables Haze; original comparison uses it. No removal of the approved visual modes.
- Coil already shares one loader and bounds bitmap decoding; no change to transfer concurrency, cache budgets, image quality or candidate ordering.
- Artwork service already uses bounded background queues; no artificial pause/delay to first posters or thumbnails.
- SQLite locking and thumbnail lifetime addressed in #560. Do not weaken integrity or file validation.
- No evidence for a specific GPU driver fault or thermal problem. Do not change rendering engine, device settings, hardware decoder or thread priorities without evidence.

Static audit only. No build, CI, emulator, new device test or Macrobenchmark executed. No guarantee of zero lag.

### Additional data-path corrections

- Generated JPEG container validation now reuses the same full-resolution (at most 320 px) decode for visual-quality evidence and registration dimensions, keyed by the exact file revision. If that evidence is unavailable, the original validators run. No quality criterion, frame selection or write durability is removed.
- An already-registered cached thumbnail can use a read-only consistent snapshot when all existing association/cleanup/duration predicates match. First writes and any updates retain the original transaction and recheck. This targets no-op exclusive writes, not the SQLite schema or journal mode.
- Anime-only updates reuse the existing thumbnail revision map when all episode collections retain their identity. The navigation host separately observes the anime count and route string, avoiding shell invalidation from irrelevant scan events or same-route entry changes.

## Cold-start follow-up (second Perfetto, 15:35:54)

Two processes were present. The process already running had a worst cycle of approximately 124 ms; after reopening the app the worst was 1,043.56 ms, including 876 ms in measurement/layout and 958 ms of scheduled CPU on Main. Worker CPU time accumulated across cores (about 4,482 ms), JIT about 198 ms and RenderThread about 6.4 ms in that interval. The new capture is not a matched benchmark; comparisons do not establish the magnitude of a PR improvement.

- Gate buffered metadata/artwork projection refreshes on the first canonical read; do not start a competing full read while the catalog is empty. The artwork services still start and publish without waiting for the UI. Initial reads and projection consumers are not duplicated.
- Initialize artwork/metadata service references from workers and defer only the recovery of missing metadata for already-present artwork until ordinary artwork is idle and the activity is resumed. No image transfer, thumbnail extraction, candidate discovery or visible UI waits for the maintenance gate.
- Remove the redundant full-width per-item grid Box. Preserve grid slots, request sizes, animation and selection. Avoid obtaining Coil for an artwork with no source; reuse resource strings, callbacks and derived navigation booleans instead of redoing broad composition work.
- Preserve invalid/zero duration fallback and all prior appearance/quality settings.

Static review only: no new benchmark, device run, build, Kotlin/JVM run or CI monitoring. The first-frame CPU reduction is not measured yet; GPU-specific changes remain unsupported by the trace.
