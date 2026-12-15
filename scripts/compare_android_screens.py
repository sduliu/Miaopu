#!/usr/bin/env python3
# SPDX-License-Identifier: GPL-3.0-only
"""Compare unscaled Android captures only after checking their sampling conditions."""

import argparse
import hashlib
import json
from pathlib import Path

from PIL import Image, ImageChops, ImageDraw, ImageFont, ImageStat

MATCH_FIELDS = (
    "device_id", "android_api", "density_dpi", "font_scale", "theme", "locale",
    "navigation_mode", "orientation", "login_state", "screen", "content_id", "scroll_marker",
)
REQUIRED_FIELDS = MATCH_FIELDS + ("package_name", "version_name", "version_code")


def validate_conditions(official, miaopu):
    for label, info in (("official", official), ("miaopu", miaopu)):
        missing = [key for key in REQUIRED_FIELDS if key not in info or info[key] is None or info[key] == ""]
        if missing:
            raise ValueError(f"{label}: missing metadata: {', '.join(missing)}")
    mismatches = [key for key in MATCH_FIELDS if official[key] != miaopu[key]]
    if mismatches:
        raise ValueError(f"Sampling conditions differ: {', '.join(mismatches)}")


def region_metrics(difference, regions):
    result = {}
    width, height = difference.size
    for name, box in regions.items():
        if (len(box) != 4 or any(type(n) is not int for n in box)
                or not (0 <= box[0] < box[2] <= width and 0 <= box[1] < box[3] <= height)):
            raise ValueError(f"Invalid native-pixel region {name}: {box}")
        crop = difference.crop(box)
        pixels = crop.width * crop.height
        changed = sum(1 for rgb in crop.getdata() if any(rgb))
        result[name] = {
            "bounds_px": list(box), "pixels": pixels,
            "changed_pixels": changed, "changed_percent": 100 * changed / pixels,
            "mean_absolute_rgb_error": sum(ImageStat.Stat(crop).mean) / 3,
        }
    return result


def compare(official_path, miaopu_path, official_info, miaopu_info, output, regions=None, font_path=None):
    validate_conditions(official_info, miaopu_info)
    with Image.open(official_path) as source:
        official = source.convert("RGB")
    with Image.open(miaopu_path) as source:
        miaopu = source.convert("RGB")
    if official.size != miaopu.size:
        raise ValueError(f"Capture dimensions differ: {official.size} vs {miaopu.size}; never resize to fit")
    difference = ImageChops.difference(official, miaopu)
    metrics = region_metrics(difference, {"full_image": (0, 0, *official.size)})
    fixed = region_metrics(difference, regions or {})
    output = Path(output)
    sources = (Path(official_path), Path(miaopu_path))
    for name in ("overlay.png", "difference.png", "side-by-side.png", "metrics.json"):
        target = output / name
        if any(target.resolve() == source.resolve()
               or (target.exists() and target.samefile(source)) for source in sources):
            raise ValueError(f"Output would overwrite a source screenshot: {target}")
    source_hashes = {label: hashlib.sha256(Path(path).read_bytes()).hexdigest()
                     for label, path in (("official", official_path), ("miaopu", miaopu_path))}
    output.mkdir(parents=True, exist_ok=True)
    Image.blend(official, miaopu, 0.5).save(output / "overlay.png")
    difference.save(output / "difference.png")

    # Keep the source pixels intact: the frame never scales or crops a capture.
    width, height = official.size
    panel = Image.new("RGB", (width * 2 + 104, height + 148), "white")
    draw = ImageDraw.Draw(panel)
    def font(size):
        return ImageFont.truetype(str(font_path), size) if font_path else ImageFont.load_default(size=size)
    draw.text((40, 40), "Android layout comparison (native pixels)", fill="black", font=font(20))
    for x, label, capture in ((40, "Official reference", official), (64 + width, "Miaopu implementation", miaopu)):
        draw.text((x, 76), label, fill="#666666", font=font(14))
        panel.paste(capture, (x, 108))
        draw.rectangle((x - 1, 107, x + width, 108 + height), outline="#E0E0E0", width=1)
    panel.save(output / "side-by-side.png")

    report = {
        "note": "Pixel differences are not a pass/fail verdict; inspect dynamic content separately.",
        "size_px": list(official.size), "official": official_info, "miaopu": miaopu_info,
        "source_sha256": source_hashes,
        "full_image": metrics["full_image"], "fixed_regions": fixed,
    }
    (output / "metrics.json").write_text(json.dumps(report, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")
    return report


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("official", type=Path)
    parser.add_argument("miaopu", type=Path)
    parser.add_argument("--official-info", required=True, type=Path)
    parser.add_argument("--miaopu-info", required=True, type=Path)
    parser.add_argument("--regions", type=Path, help='JSON native-pixel boxes, e.g. {"toolbar": [0, 60, 1080, 200]}')
    parser.add_argument("--font", type=Path, help="Inter medium TTF if available")
    parser.add_argument("--output", required=True, type=Path)
    args = parser.parse_args()
    def read(path):
        return json.loads(path.read_text(encoding="utf-8"))
    try:
        compare(args.official, args.miaopu, read(args.official_info), read(args.miaopu_info),
                args.output, read(args.regions) if args.regions else None, args.font)
    except (OSError, ValueError, TypeError) as error:
        parser.error(str(error))


if __name__ == "__main__":
    main()
