#!/usr/bin/env bash
# publish-public.sh: put the app's source, as committed at HEAD, into a checkout of the public repo.
#   stage   replace the checkout's files and run the name gate   ·   push   stage, commit, push
# Only what a stranger needs to read and build the app goes over. The plans stay here.
# JSON on stdout, errors carry a fix, exits 0/2/3/4.
set -euo pipefail

TOOL="publish-public"; VERSION="2.0.0"
now() { date -Iseconds; }
die() { # exit code, error, fix
  printf '{"status":"error","tool":"%s","version":"%s","ts":"%s","error":"%s","fix":"%s"}\n' \
    "$TOOL" "$VERSION" "$(now)" "$2" "$3"; exit "$1"; }

REPO="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
PUB="${PHOSPHOR_PUBLIC_CHECKOUT:-$REPO/../phosphor-mobil3-public}"

# The three section-02 pages are build inputs: the root helper's identity hashes them.
SHIP=(app rust root-helper dev/pm3 gradle gradlew gradlew.bat build.gradle.kts settings.gradle.kts
  gradle.properties LICENSE PRIVACY.md .gitignore docs/screenshots docs/ARCHITECTURE.md
  docs/plans/mobile-expansion/section-02-helper-contract.md
  docs/plans/mobile-expansion/section-02-root-product.md
  docs/plans/mobile-expansion/section-02-stereo-probe.md
  scripts/bootstrap-android.sh scripts/env.sh scripts/check-release-provenance.sh)

MODE="${1:-stage}"
case "$MODE" in
  schema)
    printf '{"status":"ok","tool":"%s","version":"%s","ts":"%s","schema":{"usage":"publish-public.sh [stage|push|schema]","checkout":"PHOSPHOR_PUBLIC_CHECKOUT or ../phosphor-mobil3-public","readme":"docs/public/README.md","exits":{"0":"ok","2":"bad usage","3":"name gate tripped","4":"environment missing"}}}\n' "$TOOL" "$VERSION" "$(now)"
    exit 0 ;;
  stage|push) ;;
  *) die 2 "unknown subcommand: $MODE" "use stage, push, or schema" ;;
esac
git -C "$PUB" remote get-url origin 2>/dev/null | grep -Eq 'RamenFast/phosphor-mobil3(\.git)?$' || \
  die 4 "no checkout of the public repo at $PUB" "git clone https://github.com/RamenFast/phosphor-mobil3.git there, or set PHOSPHOR_PUBLIC_CHECKOUT"
[ -z "$(git -C "$REPO" status --porcelain)" ] || die 4 "this tree has uncommitted changes" "commit them first; only HEAD is published"

git -C "$PUB" rm -rqf --ignore-unmatch .
git -C "$REPO" archive HEAD "${SHIP[@]}" | tar -x -C "$PUB"
git -C "$REPO" show HEAD:docs/public/README.md >"$PUB/README.md"
git -C "$PUB" add -A

GATE='100\.66\.|100\.114\.|100\.102\.|thinkcenter|interserve|Nexus|codex|2bmillerb|AGENTS\.md|HANDOFF'
if HITS=$(git -C "$PUB" grep --cached -nIE "$GATE"); then
  printf '%s\n' "$HITS" >&2
  die 3 "name gate tripped ($(printf '%s\n' "$HITS" | wc -l) lines, on stderr)" "fix the lines here, commit, and run again"
fi

CHANGED=$(git -C "$PUB" diff --cached --name-only | wc -l)
if [ "$MODE" = push ]; then
  git -C "$PUB" commit -q -m "sync from phosphor-mobil3-dev $(git -C "$REPO" rev-parse --short HEAD)"
  git -C "$PUB" push -q origin HEAD:main
fi
printf '{"status":"ok","tool":"%s","version":"%s","ts":"%s","action":"%s","changed_files":%s,"public":"%s"}\n' \
  "$TOOL" "$VERSION" "$(now)" "$MODE" "$CHANGED" "$PUB"
