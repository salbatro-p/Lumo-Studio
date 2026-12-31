"""LM-001/006. Verify the private device runner without accessing a phone in CI."""
import argparse
import importlib.util
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch
import zipfile

FILE = Path(__file__).resolve().parents[1] / "Lumo2/test/android/device_check.py"
SPEC = importlib.util.spec_from_file_location("device_check", FILE)
device = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(device)


class DeviceCheck(unittest.TestCase):
    def test_requires_explicit_phase_result(self):
        self.assertTrue(device.passed("playback", "LM-001 PASS\n"))
        self.assertTrue(device.passed("saved", "\nStudio saved PASS\n"))
        for result in ("", "INSTRUMENTATION_CODE: 0", "Studio FAIL", "Studio other PASS",
                       "Studio saved PASS\nProcess crashed", "prefix Studio saved PASS"):
            self.assertFalse(device.passed("saved", result))

    def test_kit_members_and_tamper_detection(self):
        with tempfile.TemporaryDirectory() as temporary:
            folder = Path(temporary)
            for name, _, _ in device.TESTS.values():
                (folder / name).write_text("test", encoding="utf-8")
            (folder / "private.txt").write_text("excluded", encoding="utf-8")
            kit = folder / "kit.zip"
            device.package(folder, kit)
            with zipfile.ZipFile(kit) as archive:
                self.assertEqual(set(archive.namelist()), {
                    "LM-001-replay.apk", "LUMO-2.1-quality.apk",
                    "device_check.py", "DEVICE-AR.md", "SHA256SUMS",
                })
                archive.extract("SHA256SUMS", folder)
            args = argparse.Namespace(folder=folder, group="all", check_only=True)
            with patch("builtins.print"), patch("subprocess.run") as adb:
                device.run(args)
                (folder / "LUMO-2.1-quality.apk").write_bytes(b"short")
                with self.assertRaises(ValueError):
                    device.run(args)
                adb.assert_not_called()


if __name__ == "__main__":
    unittest.main()
