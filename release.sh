#!/usr/bin/env bash
# Publie une nouvelle version de Qwix sur GitHub Releases (l'app propose ensuite la mise à jour).
#
# Avant : augmenter versionCode et versionName dans app/build.gradle.kts, puis committer.
# Usage : ./release.sh            (notes de version générées depuis les commits)
#         ./release.sh "Notes"    (notes de version personnalisées)
set -euo pipefail
cd "$(dirname "$0")"

if [ ! -f keystore.properties ]; then
    echo "keystore.properties introuvable : impossible de signer l'APK de release." >&2
    exit 1
fi
if [ -n "$(git status --porcelain)" ]; then
    echo "Des modifications ne sont pas committées. Committe-les d'abord." >&2
    exit 1
fi

VERSION=$(sed -n 's/.*versionName = "\(.*\)".*/\1/p' app/build.gradle.kts)
TAG="v$VERSION"
if git rev-parse "$TAG" >/dev/null 2>&1; then
    echo "Le tag $TAG existe déjà : augmente versionName (et versionCode) dans app/build.gradle.kts." >&2
    exit 1
fi

if ! command -v java >/dev/null 2>&1; then
    export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"
fi

echo "Tests et build de $TAG…"
./gradlew testDebugUnitTest assembleRelease -q

APK="build-release/Qwix-$TAG.apk"
mkdir -p build-release
cp app/build/outputs/apk/release/app-release.apk "$APK"

git push origin HEAD
if [ $# -ge 1 ]; then
    gh release create "$TAG" "$APK" --title "Qwix $TAG" --notes "$1"
else
    gh release create "$TAG" "$APK" --title "Qwix $TAG" --generate-notes
fi
echo "Publié : https://github.com/Alum1n1um1/Qwix/releases/tag/$TAG"
