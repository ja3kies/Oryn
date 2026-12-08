#!/bin/sh
# Shared gate for the candidate and already-published APK workflows.
set -eu

if [ "$#" -ne 3 ]; then
    echo "Usage: $0 required|legacy-marker seed|verify STATE_JSON" >&2
    exit 2
fi

case "$2" in
    seed|verify) ;;
    *) echo "Invalid library gate phase: $2" >&2; exit 2 ;;
esac
case "$1" in
    required) ;;
    legacy-marker) echo "Library fixture not required for this legacy baseline ($2)."; exit 0 ;;
    *) echo "Invalid library gate mode: $1" >&2; exit 2 ;;
esac

if [ "$2" = verify ]; then
    test -s "$3"
fi
python3 -E "$(dirname "$0")/verify-preview-library-upgrade.py" "$2" --state="$3"
test -s "$3"
