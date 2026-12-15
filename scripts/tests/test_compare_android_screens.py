# SPDX-License-Identifier: GPL-3.0-only
import importlib.util
import json
import os
from pathlib import Path
import tempfile
import unittest

from PIL import Image

SPEC = importlib.util.spec_from_file_location("compare", Path(__file__).parents[1] / "compare_android_screens.py")
compare = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(compare)


class CompareScreensTest(unittest.TestCase):
    def setUp(self):
        self.temp = tempfile.TemporaryDirectory()
        self.addCleanup(self.temp.cleanup)
        self.root = Path(self.temp.name)
        self.official = self.root / "official.png"
        self.miaopu = self.root / "miaopu.png"
        Image.new("RGB", (4, 4), "white").save(self.official)
        Image.new("RGB", (4, 4), "white").save(self.miaopu)
        self.info = {key: "fixture" for key in compare.REQUIRED_FIELDS}
        self.info.update(font_scale=1.0, density_dpi=420, android_api=35)

    def run_compare(self, **kwargs):
        return compare.compare(self.official, self.miaopu, self.info, self.info,
                               self.root / "output", **kwargs)

    def test_identical_images_and_unscaled_panel(self):
        report = self.run_compare()
        self.assertEqual(0, report["full_image"]["changed_pixels"])
        self.assertEqual(0, report["full_image"]["mean_absolute_rgb_error"])
        with Image.open(self.root / "output" / "side-by-side.png") as panel:
            self.assertEqual((112, 152), panel.size)
            self.assertEqual(list(Image.open(self.official).getdata()),
                             list(panel.crop((40, 108, 44, 112)).getdata()))
        self.assertTrue((self.root / "output" / "overlay.png").is_file())
        self.assertEqual(report, json.loads((self.root / "output" / "metrics.json").read_text()))

    def test_dynamic_content_can_be_reported_separately_from_fixed_region(self):
        with Image.open(self.miaopu) as image:
            image.putpixel((3, 3), (0, 0, 0))
            image.save(self.miaopu)
        report = self.run_compare(regions={"toolbar": [0, 0, 4, 1], "dynamic": [0, 1, 4, 4]})
        self.assertEqual(1, report["full_image"]["changed_pixels"])
        self.assertEqual(6.25, report["full_image"]["changed_percent"])
        self.assertEqual(15.9375, report["full_image"]["mean_absolute_rgb_error"])
        self.assertEqual(0, report["fixed_regions"]["toolbar"]["changed_pixels"])
        self.assertEqual(1, report["fixed_regions"]["dynamic"]["changed_pixels"])

    def test_different_conditions_and_missing_metadata_are_rejected(self):
        for key in compare.MATCH_FIELDS:
            with self.subTest(key=key), self.assertRaisesRegex(ValueError, key):
                compare.validate_conditions(self.info, dict(self.info, **{key: "different"}))
        with self.assertRaisesRegex(ValueError, "missing metadata"):
            compare.validate_conditions({}, self.info)

    def test_different_app_versions_are_expected(self):
        other = dict(self.info, package_name="dev.kiritoxd.miaopu.debug", version_name="2.4.4-debug", version_code=51)
        compare.validate_conditions(self.info, other)

    def test_different_dimensions_are_never_resized(self):
        Image.new("RGB", (8, 4), "white").save(self.miaopu)
        with self.assertRaisesRegex(ValueError, "dimensions differ"):
            self.run_compare()
        self.assertFalse((self.root / "output").exists())

    def test_out_of_bounds_or_empty_regions_are_rejected(self):
        for box in ([0, 0, 5, 4], [0, 0, 0, 1], [-1, 0, 1, 1], [0, 0, 1.5, 1]):
            with self.subTest(box=box), self.assertRaisesRegex(ValueError, "Invalid native-pixel"):
                self.run_compare(regions={"invalid": box})
        self.assertFalse((self.root / "output").exists())

    def test_outputs_cannot_overwrite_either_source(self):
        for name in ("overlay.png", "side-by-side.png", "difference.png", "metrics.json"):
            with self.subTest(name=name), tempfile.TemporaryDirectory() as directory:
                output = Path(directory)
                source = output / name
                source.write_bytes(self.official.read_bytes())
                original = source.read_bytes()
                with self.assertRaisesRegex(ValueError, "overwrite a source"):
                    compare.compare(source, self.miaopu, self.info, self.info, output)
                self.assertEqual(original, source.read_bytes())

    def test_symlink_and_hardlink_output_aliases_are_rejected(self):
        for link in (os.symlink, os.link):
            with self.subTest(link=link.__name__), tempfile.TemporaryDirectory() as directory:
                output = Path(directory)
                link(self.miaopu, output / "overlay.png")
                original = self.miaopu.read_bytes()
                with self.assertRaisesRegex(ValueError, "overwrite a source"):
                    compare.compare(self.official, self.miaopu, self.info, self.info, output)
                self.assertEqual(original, self.miaopu.read_bytes())


if __name__ == "__main__":
    unittest.main()
