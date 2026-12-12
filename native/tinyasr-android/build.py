#!/usr/bin/env python
"""Reproducible Android build for Telegram tinyasr (GPL-3.0-or-later).

Builds libdsh_tinyasr.so for arm64-v8a, armeabi-v7a and x86_64 using Rust + Android NDK,
and stages the compressed en-ru-uk model, silero_vad.onnx.gz and GPL-3.0 notice into
android/app/src/main/{jniLibs,assets}.
"""
from __future__ import annotations

import hashlib
import os
import shutil
import subprocess
import sys
from pathlib import Path

REPOSITORY = "https://github.com/dkaraush/tinyasr"
COMMIT = "074a32767c4e9a1088355399156372b38ee09354"
MODEL_FILE = "en-ru-uk.tzf.gz"
VAD_FILE = "silero_vad.onnx.gz"
ANDROID_API = 26

TARGETS = [
    ("aarch64-linux-android", "arm64-v8a", f"aarch64-linux-android{ANDROID_API}-clang.cmd", "CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER"),
    ("armv7-linux-androideabi", "armeabi-v7a", f"armv7a-linux-androideabi{ANDROID_API}-clang.cmd", "CARGO_TARGET_ARMV7_LINUX_ANDROIDEABI_LINKER"),
    ("x86_64-linux-android", "x86_64", f"x86_64-linux-android{ANDROID_API}-clang.cmd", "CARGO_TARGET_X86_64_LINUX_ANDROID_LINKER"),
]


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    with path.open("rb") as f:
        for chunk in iter(lambda: f.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def find_ndk_bin() -> Path:
    candidates: list[Path] = []
    for env_key in ("ANDROID_NDK_HOME", "ANDROID_NDK_ROOT"):
        val = os.environ.get(env_key)
        if val:
            candidates.append(Path(val))
    for sdk_key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        val = os.environ.get(sdk_key)
        if val:
            ndk_dir = Path(val) / "ndk"
            if ndk_dir.is_dir():
                candidates.extend(sorted(ndk_dir.iterdir(), reverse=True))
    local_app = os.environ.get("LOCALAPPDATA")
    if local_app:
        ndk_dir = Path(local_app) / "Android" / "Sdk" / "ndk"
        if ndk_dir.is_dir():
            candidates.extend(sorted(ndk_dir.iterdir(), reverse=True))
    for root in candidates:
        bin_dir = root / "toolchains" / "llvm" / "prebuilt" / "windows-x86_64" / "bin"
        if bin_dir.is_dir():
            return bin_dir
        bin_linux = root / "toolchains" / "llvm" / "prebuilt" / "linux-x86_64" / "bin"
        if bin_linux.is_dir():
            return bin_linux
    raise RuntimeError("Android NDK not found. Install NDK in Android SDK or set ANDROID_NDK_HOME.")


def run(cmd: list[str], cwd: Path, env: dict[str, str] | None = None) -> None:
    print("+", subprocess.list2cmdline(cmd), flush=True)
    subprocess.run(cmd, cwd=cwd, check=True, env=env, timeout=1800)


def ensure_source(source: Path, here: Path) -> None:
    local_cache = Path(os.environ.get("TINYASR_LOCAL_SOURCE", "")) if os.environ.get("TINYASR_LOCAL_SOURCE") else None
    if not (source / ".git").is_dir():
        source.parent.mkdir(parents=True, exist_ok=True)
        if local_cache and (local_cache / ".git").is_dir():
            run(["git", "clone", "--no-checkout", str(local_cache), str(source)], here)
        else:
            run(["git", "clone", "--filter=blob:none", "--no-checkout", REPOSITORY, str(source)], here)
    try:
        run(["git", "checkout", "--force", COMMIT], source)
    except subprocess.CalledProcessError:
        run(["git", "fetch", "--depth", "1", "origin", COMMIT], source)
        run(["git", "checkout", "--force", COMMIT], source)


def main() -> int:
    here = Path(__file__).resolve().parent
    repo_root = here.parent.parent
    source = here / "build" / "src"
    ensure_source(source, here)

    ndk_bin = find_ndk_bin()
    is_win = os.name == "nt"
    cargo_bin = Path.home() / ".cargo" / "bin"
    env = dict(os.environ)
    if cargo_bin.is_dir():
        env["PATH"] = str(cargo_bin) + os.pathsep + env.get("PATH", "")

    jni_root = repo_root / "android" / "app" / "src" / "main" / "jniLibs"
    assets_root = repo_root / "android" / "app" / "src" / "main" / "assets" / "tinyasr"
    licenses_root = repo_root / "android" / "app" / "src" / "main" / "assets" / "tinyasr-licenses"
    assets_root.mkdir(parents=True, exist_ok=True)
    licenses_root.mkdir(parents=True, exist_ok=True)

    cargo_exe = str(cargo_bin / ("cargo.exe" if is_win else "cargo")) if (cargo_bin / ("cargo.exe" if is_win else "cargo")).is_file() else "cargo"
    for rust_target, abi, clang_name, linker_env in TARGETS:
        clang = ndk_bin / (clang_name if is_win else clang_name.removesuffix(".cmd"))
        if not clang.is_file():
            raise RuntimeError(f"NDK clang not found: {clang}")
        build_env = dict(env)
        build_env[linker_env] = str(clang)
        # 16 KB page alignment required for Android 15+/16+ devices; NEON is mandatory on API 26+ ARMv7.
        extra_flags = "-C link-arg=-Wl,-z,max-page-size=16384"
        if rust_target == "armv7-linux-androideabi":
            extra_flags += " -C target-feature=+neon"
        build_env["RUSTFLAGS"] = (build_env.get("RUSTFLAGS", "") + " " + extra_flags).strip()
        run([cargo_exe, "build", "--release", "--target", rust_target], here, build_env)
        built = here / "target" / rust_target / "release" / "libdsh_tinyasr.so"
        dest_dir = jni_root / abi
        dest_dir.mkdir(parents=True, exist_ok=True)
        dest = dest_dir / "libdsh_tinyasr.so"
        shutil.copy2(built, dest)
        print(f"STAGED {abi}: {dest.stat().st_size / 1024:.1f} KB sha256={sha256(dest)}")

    for asset in (MODEL_FILE, VAD_FILE):
        src_asset = source / "models" / asset
        dst_asset = assets_root / asset
        shutil.copy2(src_asset, dst_asset)
        print(f"ASSET {asset}: {dst_asset.stat().st_size / (1024 * 1024):.2f} MB sha256={sha256(dst_asset)}")

    shutil.copy2(source / "LICENSE", licenses_root / "GPL-3.0.txt")
    (licenses_root / "NOTICE.txt").write_text(
        f"DSH Mobile includes tinyasr (on-device speech recognition) and its en-ru-uk / Silero VAD models.\n"
        f"Source: {REPOSITORY}/tree/{COMMIT}\n"
        f"License: GNU General Public License v3.0 or later (GPL-3.0-or-later).\n",
        encoding="utf-8",
    )
    print("TINYASR_ANDROID_BUILD_PASS")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
