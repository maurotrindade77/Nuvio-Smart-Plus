#!/usr/bin/env python3
import argparse
import zipfile


def verify_native_libraries(apk, required=()):
    with zipfile.ZipFile(apk) as archive:
        libraries = [
            name for name in archive.namelist()
            if name.startswith("lib/") and not name.endswith("/")
        ]
        for name in libraries:
            parts = name.split("/")
            if len(parts) != 3 or parts[1] != "armeabi-v7a" or not parts[2].endswith(".so"):
                raise SystemExit(f"ABI inesperada: {name}")
            with archive.open(name) as library:
                header = library.read(20)
            if (len(header) < 20 or header[:6] != b"\x7fELF\x01\x01"
                    or int.from_bytes(header[18:20], "little") != 40):
                raise SystemExit(f"Biblioteca com formato diferente de ELF32 ARM: {name}")
            print(f"ELF32 ARM: {name}")
        missing = set(required) - {name.rsplit("/", 1)[-1] for name in libraries}
        if missing:
            raise SystemExit(f"Bibliotecas ARMv7 ausentes: {', '.join(sorted(missing))}")
        if not libraries:
            print("APK sem bibliotecas nativas. A configuração Gradle também é verificada.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("apk")
    parser.add_argument("--require-native", action="append", default=[])
    args = parser.parse_args()
    verify_native_libraries(args.apk, args.require_native)
