# Audio Clips: Spectrogram Prototype

Experimental Patchbay mod for **original macOS Bitwig Studio 6.1.7**. It displays source frequency energy inside audio clip waveform bounds. See [VALIDATION.md](VALIDATION.md) for tested behavior and pending checks.

![Spectrogram view of two audio clips in the Bitwig arranger, with frequency rulers](images/spectrogram.png)

## Install and update

Use a separate Bitwig 6.1.7 application and a disposable project for testing. The installed **Bitwig-Spectrogram** launcher prepares the local mod on the next start. Quit Bitwig before using it.

For a GitHub release, publish the manifest at `spectrogram-clips/mod.json` and attach `spectrogram-clips-<version>.zip`. The ZIP must contain a top-level `spectrogram-clips/` folder with the manifest, helper JAR and registration files inside it. Patchbay Launcher validates this folder structure.

Patchbay stores preferences for this mod ID. Updating the ZIP with **Add Mod** preserves those saved choices. A future Bitwig, Patchbay, or mod version needs its own compatibility and behavior checks; compatibility is not automatic.

The installed local launcher picks up the new build the next time Bitwig is started through it. For a first test, import a short PCM WAV, use an unstretched forward-playing clip, and enlarge its track. Analysis runs asynchronously. Source spectra and fade-adjusted variants use separate bounded caches, so redraws, pans, and zooms can reuse completed analysis. Fade timing comes from original local/source segment pairs, not pixel-rounded visible bounds.

## Display controls

Hover over a label or control on the **Spectrogram** page for an explanation. Preset tooltips also explain inheritance.

In **Settings → Spectrogram**, choose the default clip view and appearance:

- **Default audio clip view:** Spectrogram or Waveform.
- **Time detail (horizontal):** FFT hops of 512, 256, 128, 64, or 32 samples. A shorter hop makes another measurement sooner. The default is 256. Long files can use a wider effective hop to cap memory and analysis time.
- **Frequency detail (vertical):** FFT sizes of 2,048, 4,096, 8,192, 16,384, or 32,768, with 96 to 1,536 log-frequency bands. A larger FFT separates nearby frequencies better but spreads short attacks in time. The default is 4,096.
- **Clip top bar** offers **Full size** (default) and **Standard**. Full size extends the spectrum behind the clip name and outlines the text. Standard keeps the native title area above the audio in the arranger and launcher.
- The Hz ruler follows the actual clip start. Scrolling past the start takes the ruler offscreen. A partial repaint, loop or source slice cannot create a new anchor. In Auto, narrow clips and thin overview strips omit labels. Right-click a clip or selected audio events and choose **Spectrogram → Hz readout → Show / Hide / Inherit**. Show still requires enough space to fit the text.
- Narrow bass bands sample between FFT bins to draw smoother kick tails at the chosen detail setting.
- **Range:** Full, Bass, Low / mid, Mid, or High. Bass displays about 20–250 Hz. Range changes the displayed bands without analysing again.
- **Extra bass detail:** uses a longer FFT window below about 250 Hz. It keeps the mid and treble analysis window at the selected FFT size. The additional FFT can increase analysis time.
- **Colour palette:** Warm (default), Cool, Viridis, Grayscale, or Track colour. Track colour keeps the background dark, uses the track hue for strong energy, and fades the brightest peaks towards white.
- **Background darkness:** 0%, 25%, 50%, 75%, or 100%.
- **Sensitivity:** −12, −6, 0 (default), +6, or +12 dB. This remaps displayed level brightness; it does not change audio or FFT data.
- **Stereo display:** Combined (default, mean channel power), Left, Right, or Follow Bitwig (automatic stereo). Automatic stereo follows Bitwig's mono/stereo lane layout; combined lanes use mean channel power.

The global action **Toggle Waveform/Spectrogram (Default View)** switches the default view and can be assigned a keyboard shortcut through Bitwig's action/shortcut controls. **Reset Spectrogram Appearance** restores Warm, 0% darkness, 0 dB sensitivity, Combined stereo, and 256-sample hop / 4,096-point FFT. The settings and shortcut still need live verification in the next build.

Select one audio clip in the arranger or launcher and press **Shift+W** to switch between its waveform and spectrogram. The same command appears directly in the clip context menu. To reassign it, search **Switch Waveform / Spectrogram** in Bitwig’s shortcut settings. A keymap with an existing Shift+W assignment keeps it. **Spectrogram → Use project defaults** clears the selected clip’s view, preset, colour and ruler overrides. Per-clip overrides last for the current session and are not saved in the project; linked clips can share the same audio-event override.

While the mouse is held or a fade handle is dragged, the last completed spectrogram stays visible and new fade analysis waits until release. Captured clip gain and fades are included when the source-time mapping is supported. During a resolution or mapping change, the renderer can reproject the last available spectrum for the same clip onto the current view. A clip awaiting its first result uses the palette background. If gain/fade mapping is unsupported and there is no prior result, the renderer can show the source-file spectrum.

## Auto presets and faster loading

**Auto by audio** is the default when no assignment preference has been saved. Use **Settings → Mods → Spectrogram → Clip assignment** to switch to Manual. The mod scores short-time energy changes within the source interval the clip uses. It selects **Transient**, **Rhythmic**, **Sustained**, or **Default** when the evidence is weak. It uses Bitwig's onset markers as a secondary rhythmic hint where available. It can classify from PCM when markers are unavailable.

**Transient**, **Rhythmic**, and **Sustained** have their own sections and live examples. Each setting can inherit the global setting. The **Spectrogram** page starts with Clip view, Colour, Hz labels and Detail. Each preset’s live example sits beneath its heading, beside its controls. Scroll down to the tuning sections for individual analysis and display controls. At Balanced, the adaptive preset values are 64 samples / 2,048 FFT for transient, 128 / 4,096 for rhythmic, and 256 / 8,192 for sustained. Saved user selections take precedence. All type palettes inherit by default, so the factory palette remains **Warm**. Right-click an audio clip and open **Spectrogram** for **Preset**, **Hz readout**, or **Colour**. **Colour → Follow Track Colour** works independently of the selected preset. **Follow Preset** clears the colour override. Clip overrides last for the current session.

Track colour is read when painting the clip and changes invalidate the cached raster. Changing palette or track colour does not require new audio analysis.

Completed spectra and type decisions are cached under `~/Library/Caches/Palette/BitwigSpectrogram/v5`. The cache holds up to 512 MiB and 4,096 entries. File path, size and modification time identify source versions. Cached spectra also depend on channel, time/frequency detail, applicable fades/gain, and which source tile is used. The cache contains spectral data and type labels, with no PCM copies. It is safe to clear while Bitwig is closed.

On a cold load, very wide views use a sparse source overview. Closer views request fixed 8-second tiles only where the screen shows that source, with overlap at the edges for zoom sampling and continuous FFT windows. Tiles are shared across clips with matching analysis settings. Overview frames sample high-energy windows in each interval and the raster pools peak levels across the frame footprint of a pixel at intermediate zooms. Detailed zoom interpolates neighbouring frames. Existing results stay visible during replacement analysis when they cover the new view. Interactive drags use a cheaper raster from the same cached data, and release restores full-quality rendering. **Analysis workers** offers 1, 2, 4, or All available. The default is 2. Long transforms split their FFT frames across the same pool, and the number of simultaneous source jobs is capped separately for memory. The fastest setting can contend with playback.

## Limits

- Targets Arranger/Detail Editor audio clips, not Sampler or the browser.
- Java Sound formats at 8–192 kHz, mono or stereo. Maximum source length is 600 seconds or 32 million decoded samples per channel, whichever comes first. Embedded sources and formats Java Sound cannot decode may have no spectral data.
- Pitch/stretch processing and track effects are not analyzed. Use unstretched clips for accurate interpretation.
- Log-frequency display spans 20 Hz to Nyquist; stored brightness levels represent approximately −80 to 0 dB. Combined stereo mode averages channel power, so opposite-phase channels do not cancel.
- The source cache is capped at the smaller of 384 MiB or one eighth of the JVM maximum heap. Fade-variant and display caches are each capped at the smaller of 96 MiB or one thirty-second of maximum heap. Completed frame snapshots have a 128 MiB aggregate limit.
- Raster cache holds up to 12 views / 16 million pixels; large views are tiled into chunks of at most 8 million pixels. Clip selection colours are not incorporated into spectral colours.
- Header underlay is experimental; see validation for current visual evidence.
- The mod does not edit project data, source audio files, or the installed Bitwig application.

## Build

Requires JDK 25, Python 3, and Patchbay 0.36.0-dev.16.

```sh
python3 build.py --bitwig /path/to/original/Contents/Java --patchbay /path/to/Patchbay
```

The local launcher uses `build/mods/spectrogram-clips`.
