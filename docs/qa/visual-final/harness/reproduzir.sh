#!/usr/bin/env bash
set -euo pipefail
here="$(cd "$(dirname "$0")" && pwd)"
root="$(cd "$here/../../../.." && pwd)"
lab="$(mktemp -d "${TMPDIR:-/tmp}/amazingtrophies-visual.XXXXXXXX")"
printf 'Laboratório descartável: %s\n' "$lab"
cp -a "$root"/{src,build.gradle,settings.gradle,gradle.properties,gradlew,gradle,LICENSE,THIRD_PARTY_NOTICES.md} "$lab/"
cp "$here/VisualLab.java.txt" "$lab/src/main/java/com/typeomega/amazingtrophies/client/VisualLab.java"
mkdir -p "$lab/lab/config/amazingtrophies" "$lab/lab/qa"
cp -a "$here/fixtures/." "$lab/lab/config/amazingtrophies/"
cat >> "$lab/build.gradle" <<'GRADLE'
legacyForge.runs.client {
    gameDirectory = file('lab')
    programArguments.addAll('--width','1400','--height','800')
}
GRADLE
printf 'version:3465\nonboardAccessibility:false\nmipmapLevels:0\nrenderDistance:4\nsimulationDistance:5\nguiScale:2\nrenderClouds:false\nentityShadows:false\n' > "$lab/lab/options.txt"
cd "$lab"
mkdir -m 700 runtime-qa
display="${QA_DISPLAY:-226}"
export XDG_SESSION_TYPE=x11 XDG_RUNTIME_DIR="$lab/runtime-qa" GDK_BACKEND=x11 QT_QPA_PLATFORM=xcb SDL_VIDEODRIVER=x11
export LIBGL_ALWAYS_SOFTWARE=true __GLX_VENDOR_LIBRARY_NAME=mesa ALSOFT_DRIVERS=null
unset WAYLAND_DISPLAY WAYLAND_SOCKET
xvfb-run -n "$display" -e "$lab/xvfb.log" -s '-screen 0 1440x900x24 +extension GLX -nolisten tcp' \
  ./gradlew runClient --no-daemon --console=plain 2>&1 | tee "$lab/cliente.log"
test -s lab/qa/01-mundo-ber.png && test -s lab/qa/02-itens-bewlr.png
sha256sum lab/qa/*.png
