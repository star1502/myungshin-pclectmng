#!/usr/bin/env bash
# desktopApp/icons/app.svg 한 장으로 앱 아이콘 파일을 모두 다시 만든다. (Mac 에서 실행)
#
#   desktopApp/icons/app.ico                      Windows exe 아이콘 (16~256px)
#   desktopApp/icons/app.icns                     macOS 앱 아이콘 (16~1024px)
#   desktopApp/icons/app.png                      Linux 패키지 아이콘 (512px)
#   desktopApp/src/main/resources/app-icon.png    실행 중인 창의 아이콘 (256px)
#
# 준비물: rsvg-convert (brew install librsvg), iconutil(macOS 기본), python3
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
icons="$root/desktopApp/icons"
svg="$icons/app.svg"
[ -f "$svg" ] || { echo "$svg 이 없음" >&2; exit 1; }
command -v rsvg-convert >/dev/null || { echo "rsvg-convert 가 없음 (brew install librsvg)" >&2; exit 1; }

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT

png() { rsvg-convert -w "$1" -h "$1" "$svg" -o "$2"; }

# macOS: iconutil 이 요구하는 이름으로 모은 뒤 icns 로 묶는다
set_dir="$work/app.iconset"
mkdir "$set_dir"
for s in 16 32 128 256 512; do
    png "$s" "$set_dir/icon_${s}x${s}.png"
    png "$((s * 2))" "$set_dir/icon_${s}x${s}@2x.png"
done
iconutil -c icns "$set_dir" -o "$icons/app.icns"

# Windows: 크기별 PNG 를 그대로 담은 ico (Vista 이후 지원)
ico_sizes=(16 20 24 32 40 48 64 128 256)
ico_files=()
for s in "${ico_sizes[@]}"; do png "$s" "$work/ico_$s.png"; ico_files+=("$work/ico_$s.png"); done
python3 - "$icons/app.ico" "${ico_files[@]}" <<'PY'
import struct, sys
out, *files = sys.argv[1:]
images = []
for f in files:
    data = open(f, "rb").read()
    w, h = struct.unpack(">II", data[16:24])  # IHDR
    images.append((w, h, data))
offset = 6 + 16 * len(images)
header = struct.pack("<HHH", 0, 1, len(images))
entries, blobs = b"", b""
for w, h, data in images:
    # 256px 는 0 으로 적는 것이 규칙
    entries += struct.pack("<BBBBHHII", w % 256, h % 256, 0, 0, 1, 32, len(data), offset)
    blobs += data
    offset += len(data)
open(out, "wb").write(header + entries + blobs)
PY

png 512 "$icons/app.png"
png 256 "$root/desktopApp/src/main/resources/app-icon.png"

echo "아이콘을 다시 만듦: $icons, desktopApp/src/main/resources/app-icon.png"
