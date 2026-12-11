import contextlib
import io
import tempfile
import unittest
import zipfile
from pathlib import Path

from verify_apk import verify_native_libraries


class VerifyApkTest(unittest.TestCase):
    def verify(self, entries, required=()):
        with tempfile.TemporaryDirectory() as directory:
            apk = Path(directory, "test.apk")
            with zipfile.ZipFile(apk, "w") as archive:
                for name, data in entries.items():
                    archive.writestr(name, data)
            with contextlib.redirect_stdout(io.StringIO()):
                verify_native_libraries(apk, required)

    @staticmethod
    def elf(machine=40):
        return b"\x7fELF\x01\x01" + bytes(12) + machine.to_bytes(2, "little")

    def test_requires_configured_library(self):
        self.verify({})
        self.verify({"lib/armeabi-v7a/libTest.so": self.elf()}, ["libTest.so"])
        with self.assertRaisesRegex(SystemExit, "ausentes.*libTest.so"):
            self.verify({}, ["libTest.so"])

    def test_rejects_other_abi_or_invalid_elf(self):
        cases = [
            ("lib/x86/libTest.so", self.elf(), "ABI inesperada"),
            ("lib/armeabi-v7a/libTest.so", self.elf(3), "ELF32 ARM"),
        ]
        for name, data, expected in cases:
            with self.subTest(name=name), self.assertRaisesRegex(SystemExit, expected):
                self.verify({name: data})
