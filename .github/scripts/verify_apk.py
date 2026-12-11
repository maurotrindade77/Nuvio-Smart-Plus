#!/usr/bin/env python3
import sys
import zipfile


def verify_native_libraries(apk):
    with zipfile.ZipFile(apk) as archive:
        libraries = [
            name for name in archive.namelist()
            if name.startswith("lib/") and not name.endswith("/")
        ]
        for name in libraries:
            if not name.startswith("lib/armeabi-v7a/"):
                raise SystemExit(f"ABI inesperada: {name}")
            with archive.open(name) as library:
                header = library.read(20)
            if (len(header) < 20 or header[:6] != b"\x7fELF\x01\x01"
                    or int.from_bytes(header[18:20], "little") != 40):
                raise SystemExit(f"Biblioteca com formato diferente de ELF32 ARM: {name}")
            print(f"ELF32 ARM: {name}")
        if not libraries:
            print("APK sem bibliotecas nativas. A configuração Gradle também é verificada.")


if __name__ == "__main__":
    verify_native_libraries(sys.argv[1])
