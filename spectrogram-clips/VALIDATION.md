# Validation for 0.3.0-dev.12

The native shortcut uses the clip-selection context shared by arranger and launcher, the Shift modifier and the W key. The existing user keymap was inspected for this combination. The mod skips existing assignments and checks the focused project’s current selection at invocation. Settings help uses the same native widget property that Bitwig reads when the mouse rests over a control. Live key delivery and tooltip presentation still need checking in Bitwig.

# Validation for 0.3.0-dev.11

The Hz regression simulates horizontal scrolls in both directions, 13-pixel redraw strips and a zoom that changes the projected clip start. It compares the result pixel-for-pixel with a full repaint and checks that the underlying audio bitmap contains no labels. The clip start comes from the native clip model, or the left edge of a launcher slot. The waveform paint supplies metadata. The parent widget composites the ruler after presenting the child.

Bass analysis is tested against a direct windowed Fourier sum around a 53 Hz tone. A before/after render used the same 1.25 seconds of the D CHROMA BASS KICK source at the same time and frequency settings. Live zoom and the Full size and Standard top bars in Bitwig still need visual verification.

# Validation for 0.3.0-dev.8

Ruler regression coverage includes a sliced lane with pending tiles, repeated clip runs across large gaps, and a large raster split into tiles. Per-clip Show and Hide and distinct frequency ranges remain covered. The lane's ruler positions are calculated before raster tiling. Live in-app zoom still needs checking.

# Validation for 0.3.0-dev.7

The Java layout regression covers closely spaced slices with one shared ruler, hiding automatic rulers in the thin overview, explicit Show and Hide overrides, and separate rulers for different ranges. Live checks remain for the audio-event context menu and the sliced project view.

# Validation for 0.3.0-dev.6

The Java suite and Patchbay offline preparation passed. Added checks cover transparent gaps and complete rows during the cheaper drag render, plus frequency label size at different clip heights.

An isolated 1440 × 240 raster benchmark with high-resolution spectra measured approximately 9.9 ms for the full render and 1.1 ms for the interactive render. This measures bitmap generation and excludes Bitwig's draw and upload overhead. Live slip-drag feel, popup repainting, and submenu placement remain to be checked inside Bitwig.

# Validation for 0.3.0-dev.5

The Java suite compares tiled renders with full-file analysis, including for a faded clip and at tile boundaries. It checks persistent tile and overview data, preservation of brief energy peaks when zoomed out, and the separate bass FFT without a changed mid-frequency value.

A read-only benchmark on one 271-second stereo WAV from the test project measured approximately 170 ms to decode the shared PCM, 0.12 s to calculate an eight-second tile, 0.10 s for the overview, and 2.5 s for the comparable full-source FFT using four workers. A saved tile took 6 ms to read. These are source-analysis timings, not project launch or playback timings.

Live Bitwig checks remain for the settings layout, live example, frequency labels, track recolouring, native-onset classifications in real clips, scrolling and playback under load, and the full test project's cold and warm startup. Earlier build notes below are historical.

# Validation for 0.3.0-dev.4

Verified with the Java regression suite and Patchbay offline preparation for stock macOS Bitwig 6.1.7.

- Trimmed hit, loop and sustained sections from a single stereo fixture classify independently.
- A long cold source publishes a coarse preview, then full analysis. Concurrent variants share a single PCM decode.
- Cached original and faded spectra reopen byte for byte with no PCM decode or fade FFT. Cached type decisions also survive a reopen.
- One, two, four and ten workers produce identical FFT output in the offline benchmark.
- Earlier fade, stereo, high-resolution, timeline mapping, and raster coverage tests pass.
- The track colour refresh hook passes offline verification. Live Bitwig checks remain for track recolouring, preset menu and settings, reopening the full test project, and CPU headroom during playback.

A read-only benchmark used one 271.2-second stereo WAV from the test project at default resolution. Times to complete spectrum were 9.71 s with one worker, 5.15 s with two, 2.84 s with four, and 1.93 s with ten. The saved spectrum loaded in 117 ms, with zero PCM decodes. This is an isolated analysis benchmark, not a measurement of Bitwig project loading or playback.

Earlier validations follow for historical context.

# Validation for 0.3.0-dev.3

- The macOS 6.1.7 ModKit build, offline Patchbay preparation, and Java regression suite passed.
- The regression suite verifies that changing resolution and source mapping together retains the previous spectrum. It also exercises 32-sample hops and 768 frequency bands, track palette output, and the distinction between pending content and gaps.
- Live Bitwig checks remain pending for track recolouring, zooming during a resolution change, and the formerly blank “Green gained385” clip. Earlier observations below refer to the previous build.

# Validation — 17 November 2026, v0.3.0-dev.2

## Current source and checks

- The source build compiles and hook validation reports 12 hooks, 23 non-public accesses, and 7 rewritten classes. Final package/install review is still in progress.
- Standalone tests pass for spectrum and fade math, stable affine mapping, cache retention/publication, timeline mapping, raster coverage, 45-second streaming decode, palette mapping, and combined stereo power. Short 3s/10s stereo fade outputs match the saved pre-change baseline byte-for-byte.
- A warmed 7-round benchmark of both stereo channels measured 3-second analysis at 168.162 ms before and 85.904 ms after precomputation; 10-second analysis measured 576.920 ms before and 283.995 ms after. This is a standalone benchmark, not a live playback measurement.
- PCM decoding is bounded to 600 seconds or 32 million samples per channel, whichever comes first. Tests decode a 45-second WAV and reject an oversized declared WAV header before reading its audio body.

## Live observations

- The user confirmed that a completed spectrogram stays visible during a fade-handle drag. Logs recorded a four-second hold with counts unchanged at `[5, 4, 0]`; after release, two channel variants completed.
- A current screenshot shows a 48-bar “RAZOR SCRAPS” clip with spectral energy behind a still-legible title band. This is a single visual check, not a general title-overlay validation.
- The “Green gained385” clip remains blank. The active gain investigation is in progress; gain handling is not considered fixed.

## Controls and pending validation

Settings declare the palette, background darkness, sensitivity, stereo display, detail, and default-view choices. Global actions are named **Toggle Waveform/Spectrogram (Default View)** and **Reset Spectrogram Appearance**. Per-clip **Toggle Waveform/Spectrogram** and **Use Default View** remain context-menu actions. The appearance settings and global actions have not yet been verified live in the current build.

The stereo analysis test confirms mean channel power preserves opposite-phase audio, applies gain consistently, and returns a PCM-free display view. Left/Right/Follow Bitwig routing and the Combined default have not yet been verified in the Bitwig UI.

Other outstanding checks: fix and re-test the Green gained clip; verify broader title/header alignment, menus, settings persistence, shortcut assignment, live pan/zoom and track-height behavior, playback stress, and large-project performance. A future Bitwig, Patchbay, or mod version must be revalidated; compatibility is not automatic.

## Known technical limits

- Supports Java Sound sources at 8–192 kHz, mono or stereo. Captured fades and clip gain apply when source mapping is supported. Pitch/stretch processing and track effects are not analyzed.
- Source cache budget is the smaller of 384 MiB or one eighth of the JVM maximum heap. Fade-variant and display budgets are each the smaller of 96 MiB or one thirty-second of maximum heap. Completed frame snapshots share a 128 MiB cap.
- Raster cache holds up to 12 views / 16 million pixels; one view is limited to 8 million pixels. The individual long-source and cap tests do not establish maximum-duration live performance.

## Earlier v0.2.2-dev.1 verification

The earlier build passed Java compilation and hook validation, WAV decoding and frequency checks, multi-clip timeline mapping, and raster coverage across 27 width/height/quality combinations. It was observed in a separate Bitwig 6.1.7 app copy at several horizontal zoom widths; both stereo halves remained filled, and a looped mono clip rendered. These results apply to v0.2.2-dev.1, not as verification of the current appearance controls.

The prior test video is a 28-second sequence of labelled screenshots, not continuous recording or a performance benchmark. The installed `/Applications` Bitwig app is unchanged; the mod does not edit project or audio data.
