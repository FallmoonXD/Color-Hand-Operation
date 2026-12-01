"""Exercise the ADB helper against WindowManager dumps without connecting to a phone."""
import importlib.util
import os
from pathlib import Path
import unittest
from unittest.mock import patch

helper = Path(__file__).resolve().parents[2] / "tools" / "device.py"
spec = importlib.util.spec_from_file_location("display_size_device_fixture", helper)
device = importlib.util.module_from_spec(spec)
with patch.dict(os.environ, {"EDGEFLOW_SERIAL": "fixture"}), patch(
    "subprocess.check_output", return_value=b"List of devices attached\nfixture\tdevice\n"
):
    spec.loader.exec_module(device)


class PrimaryDisplaySizeTest(unittest.TestCase):
    def read(self, dump):
        with patch.object(device, "sh", return_value=dump):
            return device.current_display_size()

    def test_projection_listed_first(self):
        self.assertEqual(self.read(
            "  Display: mDisplayId=5 (organized)\r\n    cur=720x1584\r\n"
            "  Display: mDisplayId=0 (organized)\r\n    cur=1264x2780\r\n"
        ), (1264, 2780))

    def test_primary_landscape_listed_first(self):
        self.assertEqual(self.read(
            "Display: mDisplayId=0\n  init=1264x2780 560dpi cur=2780x1264\n"
            "Display: mDisplayId=10\n  cur=1584x720\n"
        ), (2780, 1264))

    def test_single_unlabelled_display(self):
        self.assertEqual(self.read("init=1264x2780 cur=1080x2376 app=1080x2200"), (1080, 2376))

    def test_missing_or_ambiguous_primary(self):
        for dump in (
            "Display: mDisplayId=10\n  cur=720x1584",
            "Display: mDisplayId=0\nDisplay: mDisplayId=5\n  cur=720x1584",
            "cur=720x1584\ncur=1264x2780", "cur=0x2780", "",
        ):
            with self.subTest(dump=dump), self.assertRaises(RuntimeError):
                self.read(dump)


if __name__ == "__main__":
    unittest.main()
