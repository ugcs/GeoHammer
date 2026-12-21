#!/usr/bin/env bash
# Builds the bundled Python archive for GeoHammer scripts on the current platform, assembly/dist/<os>-<arch>.zip:
# a python-build-standalone CPython with pip, Jep built against it and constraints.txt limiting numpy for the
# packages scripts install later into the user folder. numpy is needed only to build Jep and is not packed.
#
# Usage: assembly/build-python-archive.sh
#
# Runs on macOS arm64, Linux x86_64 and Windows x86_64 (Git Bash). Needs network, JAVA_HOME of a JDK 21 with
# include/jni.h and a C compiler: the Xcode command line tools, gcc or MSVC.
# On macOS, CODESIGN_IDENTITY set to a Developer ID in the keychain signs every binary for notarization.

set -euo pipefail

# NOTICE.txt and THIRD-PARTY-LICENSES.txt list the bundled components: update them when the versions change
PBS_RELEASE="20261215"
CPYTHON_VERSION="3.14.11"
BUILD_NUMPY_VERSION="2.5.4"
JEP_VERSION="4.4.0"
NUMPY_CONSTRAINT="numpy>=2.5,<3"

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
DIST_DIR="$SCRIPT_DIR/dist"
RELEASE_URL="https://github.com/astral-sh/python-build-standalone/releases/download/${PBS_RELEASE}"

step() {
    echo "==> $*"
}

fail() {
    echo "error: $*" >&2
    exit 1
}

[[ $# -eq 0 ]] || fail "unexpected arguments: $* (usage: $0)"

case "$(uname -s)-$(uname -m)" in
    Darwin-arm64)
        PLATFORM="macos-aarch64"
        PBS_TRIPLE="aarch64-apple-darwin"
        ;;
    Linux-x86_64)
        PLATFORM="linux-x86_64"
        PBS_TRIPLE="x86_64-unknown-linux-gnu"
        ;;
    MINGW64_NT*-x86_64 | MSYS_NT*-x86_64)
        PLATFORM="windows-x86_64"
        PBS_TRIPLE="x86_64-pc-windows-msvc"
        ;;
    *)
        fail "unsupported platform: $(uname -s) $(uname -m)"
        ;;
esac

if [[ -z "${JAVA_HOME:-}" || ! -f "$JAVA_HOME/include/jni.h" ]]; then
    fail "JAVA_HOME must point to a JDK 21 with include/jni.h (found '${JAVA_HOME:-}')"
fi

sha256() {
    if command -v sha256sum > /dev/null; then
        sha256sum "$1" | cut -d ' ' -f 1
    else
        shasum -a 256 "$1" | cut -d ' ' -f 1
    fi
}

work_dir="$(mktemp -d)"
trap 'rm -rf "$work_dir"' EXIT
HOME_DIR="$work_dir/$PLATFORM"
PBS_ARCHIVE="cpython-${CPYTHON_VERSION}+${PBS_RELEASE}-${PBS_TRIPLE}-install_only_stripped.tar.gz"

step "Downloading $PBS_ARCHIVE"
curl -fsSL -o "$work_dir/$PBS_ARCHIVE" "$RELEASE_URL/${PBS_ARCHIVE//+/%2B}"
curl -fsSL -o "$work_dir/SHA256SUMS" "$RELEASE_URL/SHA256SUMS"

step "Checking SHA256"
expected="$(grep " ${PBS_ARCHIVE}\$" "$work_dir/SHA256SUMS" | cut -d ' ' -f 1)"
[[ -n "$expected" ]] || fail "$PBS_ARCHIVE is not listed in SHA256SUMS"
[[ "$expected" == "$(sha256 "$work_dir/$PBS_ARCHIVE")" ]] || fail "SHA256 mismatch for $PBS_ARCHIVE"

step "Unpacking CPython $CPYTHON_VERSION"
mkdir -p "$HOME_DIR"
tar -xzf "$work_dir/$PBS_ARCHIVE" -C "$HOME_DIR" --strip-components 1

if [[ "$PLATFORM" == windows-* ]]; then
    PYTHON="$HOME_DIR/python.exe"
    STDLIB_DIR="$HOME_DIR/Lib"
    JEP_LIBRARY="jep.dll"
else
    PYTHON="$HOME_DIR/bin/python3.14"
    STDLIB_DIR="$HOME_DIR/lib/python3.14"
    JEP_LIBRARY="libjep.so"
    [[ "$PLATFORM" == macos-* ]] && JEP_LIBRARY="libjep.jnilib"
fi
SITE_DIR="$STDLIB_DIR/site-packages"
JEP_DIR="$SITE_DIR/jep"

step "Installing build dependencies"
"$PYTHON" -m pip install --disable-pip-version-check --quiet "numpy==$BUILD_NUMPY_VERSION" setuptools wheel

step "Building Jep $JEP_VERSION"
# the build's own LIBDIR points to /install/lib, so libpython is passed explicitly
case "$PLATFORM" in
    macos-*)
        LDFLAGS="-L$HOME_DIR/lib" "$PYTHON" -m pip install --disable-pip-version-check --quiet \
            --no-build-isolation "jep==$JEP_VERSION"
        for library in "$JEP_DIR/$JEP_LIBRARY" "$JEP_DIR"/jep.cpython-*-darwin.so; do
            install_name_tool -add_rpath "@loader_path/../../.." "$library"
            codesign --force --sign - "$library"
        done
        ;;
    linux-*)
        # $ORIGIN is for the dynamic linker: libjep.so finds libpython in lib/ of the unpacked home
        LDFLAGS="-L$HOME_DIR/lib -Wl,-rpath,\$ORIGIN/../../.." "$PYTHON" -m pip install \
            --disable-pip-version-check --quiet --no-build-isolation "jep==$JEP_VERSION"
        ;;
    windows-*)
        "$PYTHON" -m pip install --disable-pip-version-check --quiet --no-build-isolation "jep==$JEP_VERSION"
        ;;
esac
[[ -f "$JEP_DIR/$JEP_LIBRARY" ]] || fail "$JEP_LIBRARY not found in $JEP_DIR"

step "Removing build dependencies and unused parts"
for name in numpy numpy.libs setuptools pkg_resources wheel packaging _distutils_hack distutils-precedence.pth; do
    rm -rf "${SITE_DIR:?}/$name"
done
rm -rf "$SITE_DIR"/numpy-*.dist-info "$SITE_DIR"/setuptools-*.dist-info "$SITE_DIR"/wheel-*.dist-info \
    "$SITE_DIR"/packaging-*.dist-info
for name in tkinter idlelib turtledemo lib2to3 pydoc_data ensurepip; do
    rm -rf "${STDLIB_DIR:?}/$name"
done
if [[ "$PLATFORM" == windows-* ]]; then
    rm -rf "$HOME_DIR/tcl" "$HOME_DIR/Scripts" "$HOME_DIR/DLLs/_tkinter.pyd" "$HOME_DIR"/DLLs/tcl*.dll \
        "$HOME_DIR"/DLLs/tk*.dll
else
    rm -rf "$HOME_DIR"/lib/tcl* "$HOME_DIR"/lib/tk* "$HOME_DIR"/lib/itcl* "$HOME_DIR"/lib/thread* \
        "$HOME_DIR"/lib/libtcl* "$HOME_DIR"/lib/libtk* "$STDLIB_DIR"/lib-dynload/_tkinter* "$HOME_DIR/share"
    # on Linux it embeds Berkeley DB, whose license requires shipping the source code
    rm -f "$STDLIB_DIR"/lib-dynload/_dbm*
    # console-script wrappers hold the build path; only the interpreter itself is used
    find "$HOME_DIR/bin" -mindepth 1 ! -name python3.14 -exec rm -rf {} +
    # symbolic links are not kept by the ZIP unpacking in the application
    find "$HOME_DIR" -type l -delete
fi
find "$HOME_DIR" -name __pycache__ -type d -prune -exec rm -rf {} +

step "Limiting numpy for script packages"
echo "$NUMPY_CONSTRAINT" > "$HOME_DIR/constraints.txt"

if [[ -n "${CODESIGN_IDENTITY:-}" ]]; then
    [[ "$PLATFORM" == macos-* ]] || fail "CODESIGN_IDENTITY is supported on macOS only"
    step "Signing binaries with $CODESIGN_IDENTITY"
    # the interpreter loads packages installed later into the user folder, signed by other teams
    cat > "$work_dir/entitlements.plist" << 'EOF'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
  <dict>
    <key>com.apple.security.cs.allow-jit</key>
    <true/>
    <key>com.apple.security.cs.allow-unsigned-executable-memory</key>
    <true/>
    <key>com.apple.security.cs.disable-library-validation</key>
    <true/>
    <key>com.apple.security.cs.allow-dyld-environment-variables</key>
    <true/>
  </dict>
</plist>
EOF
    while IFS= read -r -d '' file; do
        description="$(file -b "$file")"
        [[ "$description" == Mach-O* ]] || continue
        if [[ "$description" == *executable* ]]; then
            codesign --force --timestamp --options runtime --entitlements "$work_dir/entitlements.plist" \
                --sign "$CODESIGN_IDENTITY" "$file"
        else
            codesign --force --timestamp --sign "$CODESIGN_IDENTITY" "$file"
        fi
        codesign --verify --strict "$file"
    done < <(find "$HOME_DIR" -type f -print0)
fi

step "Checking the result"
"$PYTHON" -I -c "
import importlib.util
assert importlib.util.find_spec('jep'), 'jep is missing'
assert importlib.util.find_spec('numpy') is None, 'numpy is left in the home'
import ssl, sqlite3, ctypes, zlib
"
[[ -f "$JEP_DIR/$JEP_LIBRARY" ]] || fail "$JEP_LIBRARY not found in $JEP_DIR"
find "$HOME_DIR" -name __pycache__ -type d -prune -exec rm -rf {} +

step "Packing $DIST_DIR/$PLATFORM.zip"
mkdir -p "$DIST_DIR"
rm -f "$DIST_DIR/$PLATFORM.zip"
"$PYTHON" -I -B - "$HOME_DIR" "$DIST_DIR/$PLATFORM.zip" << 'EOF'
import os
import sys
import zipfile

home, archive = sys.argv[1], sys.argv[2]
with zipfile.ZipFile(archive, "w", zipfile.ZIP_DEFLATED, compresslevel=9) as zip_file:
    for directory, directories, files in os.walk(home):
        directories.sort()
        for name in sorted(files):
            path = os.path.join(directory, name)
            zip_file.write(path, os.path.relpath(path, home).replace(os.sep, "/"))
EOF

step "Archive is ready: $DIST_DIR/$PLATFORM.zip ($(du -h "$DIST_DIR/$PLATFORM.zip" | cut -f 1))"
