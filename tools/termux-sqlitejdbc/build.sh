#!/data/data/com.termux/files/usr/bin/bash
# Build the sqlite-jdbc JNI bridge for Termux (bionic/aarch64).
#
# Room 2.6's compile-time query verifier loads org.xerial:sqlite-jdbc, whose
# bundled Linux native library is glibc-only and cannot be dlopen'ed on Termux.
# This script compiles the same JNI wrapper against Termux's libsqlite3 and
# installs it to ~/tools/sqlite-jdbc, where ~/.gradle/init.d picks it up.
#
# Run once per JDK/sqlite upgrade:  bash tools/termux-sqlitejdbc/build.sh
set -euo pipefail

VERSION="3.41.2.2"
PREFIX="${PREFIX:-/data/data/com.termux/files/usr}"
DEST="${HOME:-/data/data/com.termux/files/home}/tools/sqlite-jdbc"
WORK="${TMPDIR:-/data/local/tmp}/zenora-sqlitejdbc-$VERSION"
BASE="https://repo1.maven.org/maven2/org/xerial/sqlite-jdbc/$VERSION"

if [[ -n "${JAVA_HOME:-}" ]]; then
    JDK_INCLUDE="$JAVA_HOME/include"
else
    JAVAC_PATH="$(command -v javac)"
    JDK_INCLUDE="$(dirname "$(dirname "$(readlink -f "$JAVAC_PATH")")")/include"
fi

rm -rf "$WORK"
mkdir -p "$WORK/org/sqlite/core" "$WORK/hdr" "$WORK/classes"
cd "$WORK"

curl -fsSL -o sqlite-jdbc.jar "$BASE/sqlite-jdbc-$VERSION.jar"
curl -fsSL -o sqlite-jdbc-sources.jar "$BASE/sqlite-jdbc-$VERSION-sources.jar"
unzip -o -q sqlite-jdbc-sources.jar "org/sqlite/core/NativeDB.c" \
    "org/sqlite/core/NativeDB.java"

javac -h hdr -cp sqlite-jdbc.jar -d classes org/sqlite/core/NativeDB.java
cp hdr/org_sqlite_core_NativeDB.h org/sqlite/core/NativeDB.h

clang -shared -fPIC -O2 \
    -I"$PREFIX/include" \
    -I"$JDK_INCLUDE" \
    -I"$JDK_INCLUDE/linux" \
    -o libsqlitejdbc.so \
    org/sqlite/core/NativeDB.c \
    -L"$PREFIX/lib" -lsqlite3 \
    -Wl,-rpath,"$PREFIX/lib"

mkdir -p "$DEST"
cp libsqlitejdbc.so "$DEST/libsqlitejdbc.so"
echo "Installed $DEST/libsqlitejdbc.so"
echo "Gradle loads it via ~/.gradle/init.d/termux-sqlite-jdbc.gradle"
