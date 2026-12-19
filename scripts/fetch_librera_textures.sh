#!/usr/bin/env bash
# Best-effort: copy page-background textures from foobnix/LibreraReader into app assets.
# Librera is GPL-3.0. If you distribute an APK containing these files, the app must be GPL-3.0 too.
# Skipped silently if nothing matching is found. The app also has built-in generated textures.
set -u
DEST="app/src/main/assets/textures"
mkdir -p "$DEST"
TREE=$(gh api "repos/foobnix/LibreraReader/git/trees/master?recursive=1" --jq '.tree[] | select(.type=="blob") | .path' 2>/dev/null) || { echo "tree fetch failed"; exit 0; }
echo "$TREE" \
  | grep -Ei '(texture|paper|parchment|wallpaper|background|bg_)[^/]*\.(jpg|jpeg|png|webp)$' \
  | grep -Ei 'assets|res/drawable|res/raw' \
  | grep -Evi 'ic_|icon|launcher|logo|screenshot|banner' \
  | head -24 > /tmp/tex.txt
N=0
while read -r P; do
  [ -z "$P" ] && continue
  B=$(basename "$P")
  if curl -fsSL "https://raw.githubusercontent.com/foobnix/LibreraReader/master/$P" -o "$DEST/librera_$B"; then
    SZ=$(stat -c%s "$DEST/librera_$B")
    # skip tiny glyphs and huge files
    if [ "$SZ" -lt 4000 ] || [ "$SZ" -gt 2500000 ]; then rm -f "$DEST/librera_$B"; else N=$((N+1)); fi
  fi
done < /tmp/tex.txt
echo "Fetched $N Librera textures"
