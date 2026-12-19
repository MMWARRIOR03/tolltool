#!/bin/sh
# Assemble experimental fresh or V2 recovery bundles for inspection and tests.
# This script does not connect to or modify a database.
set -eu

mode=recovery
if [ "$#" -eq 2 ] && [ "$1" = "--fresh" ]; then
    mode=fresh
    shift
fi
if [ "$#" -ne 1 ]; then
    printf '%s\n' 'Usage: sh scripts/prepare-recovery-chain.sh [--fresh] <new-output-directory>' >&2
    exit 2
fi

destination=$1
if [ -e "$destination" ] || [ -L "$destination" ]; then
    printf '%s\n' 'The output path already exists; choose a new directory.' >&2
    exit 1
fi
root=$(CDPATH= cd -- "$(dirname -- "$0")/.." && pwd)
umask 077
mkdir "$destination"
destination=$(CDPATH= cd -- "$destination" && pwd)

copy_version() {
    source_dir=$1
    version=$2
    set -- "$source_dir"/"V${version}"__*.sql
    if [ "$#" -ne 1 ] || [ ! -f "$1" ]; then
        printf 'Expected exactly one migration for version %s in %s\n' "$version" "$source_dir" >&2
        exit 1
    fi
    cp "$1" "$destination/"
}

for version in 1 5 6 8 9 10 14 15 16 17 18 19 23 24 25 26 27 28 29; do
    copy_version "$root/src/main/resources/db/migration" "$version"
done
if [ "$mode" = recovery ]; then
    copy_version "$root/src/main/resources/db/migration" 2
fi
for version in 3 4 7 20 21 22; do
    copy_version "$root/src/main/resources/db/recovery" "$version"
done
printf 'Experimental %s bundle prepared. Do not apply it to a real database without a reviewed upgrade plan.\n' "$mode"
