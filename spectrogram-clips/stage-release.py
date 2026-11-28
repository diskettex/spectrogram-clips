#!/usr/bin/env python3
"""Stage the public GitHub checkout and its separate Patchbay release asset."""
import json
import shutil
from pathlib import Path
from zipfile import ZIP_DEFLATED, ZipFile

project = Path(__file__).resolve().parent
mod = project / "build" / "mods" / "spectrogram-clips"
manifest_path = mod / "mod.json"
if not manifest_path.is_file() or not (mod / "helper.jar").is_file():
    raise SystemExit("Build spectrogram-clips before staging a release.")

metadata = json.loads(manifest_path.read_text())["mod"]
release = project / "build" / "release" / metadata["version"]
repo = release / "repo"
source = repo / metadata["id"]
source.mkdir(parents=True, exist_ok=True)

shutil.copy2(manifest_path, source / "mod.json")
for name in ("build.py", "stage-release.py", "README.md", "NOTICE.md", "VALIDATION.md"):
    shutil.copy2(project / name, source / name)
for name in ("src", "test"):
    shutil.copytree(project / name, source / name, dirs_exist_ok=True)
if (project / "images").is_dir():
    shutil.copytree(project / "images", source / "images", dirs_exist_ok=True)
(repo / ".gitignore").write_text("/spectrogram-clips/build/\n.DS_Store\n")
(repo / "README.md").write_text(
    "# Bitwig Spectrogram\n\n"
    "Audio clip spectrograms for Patchbay. Tested with Bitwig Studio 6.1.7 on macOS.\n\n"
    "In Patchbay Launcher, add this GitHub repository under **Sources**, then install "
    "**Audio Clips: Spectrogram Prototype** and its required frameworks from **Mods**. "
    "In Patchbay itself, import the ZIP attached to the GitHub Release.\n\n"
    "The required frameworks are Preferences Composition and Action Menu Composition.\n\n"
    "[Settings and build instructions](spectrogram-clips/README.md) · "
    "[Validation](spectrogram-clips/VALIDATION.md) · "
    "[Credits](spectrogram-clips/NOTICE.md)\n"
)

asset = release / f'{metadata["id"]}-{metadata["version"]}.zip'
with ZipFile(asset, "w", compression=ZIP_DEFLATED) as package:
    for name in ("mod.json", "helper.jar", "actions.properties", "preferences.properties"):
        package.write(mod / name, f'{metadata["id"]}/{name}')
    for name in ("README.md", "NOTICE.md", "VALIDATION.md"):
        package.write(project / name, f'{metadata["id"]}/{name}')
    images = project / "images"
    if images.is_dir():
        for path in sorted(images.rglob("*")):
            if path.is_file():
                package.write(path, f'{metadata["id"]}/images/{path.relative_to(images).as_posix()}')

print(f"GitHub checkout: {repo}")
print(f"GitHub Release asset: {asset}")
