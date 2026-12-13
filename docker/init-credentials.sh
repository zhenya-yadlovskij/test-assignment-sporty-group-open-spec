#!/bin/sh
set -eu

credentials_root="${CREDENTIALS_ROOT:-/run/credentials}"

fail() {
    printf 'credential initializer: %s\n' "$1" >&2
    exit 1
}

ensure_credential() {
    file="$1"

    if [ -e "$file" ] || [ -L "$file" ]; then
        [ -f "$file" ] && [ ! -L "$file" ] || fail "expected a regular file at $file"
        [ -r "$file" ] || fail "cannot read existing credential at $file"
        size="$(wc -c < "$file")" || fail "cannot inspect existing credential at $file"
        [ "$size" -eq 64 ] || fail "existing credential at $file must contain exactly 64 hexadecimal characters"
        value="$(cat "$file")" || fail "cannot read existing credential at $file"
        case "$value" in
            *[!0123456789abcdef]*|'')
                fail "existing credential at $file must contain exactly 64 hexadecimal characters"
                ;;
        esac
    else
        temporary_file="${file}.tmp.$$"
        value="$(od -An -N32 -tx1 /dev/urandom | tr -d ' \n')" \
            || fail "cannot generate credential for $file"
        [ "${#value}" -eq 64 ] || fail "cannot generate credential for $file"
        printf '%s' "$value" > "$temporary_file" || fail "cannot write credential for $file"
        chmod 0444 "$temporary_file" || fail "cannot set permissions for $file"
        mv "$temporary_file" "$file" || fail "cannot install credential at $file"
    fi

    chmod 0444 "$file" || fail "cannot set permissions for $file"
}

umask 077
ensure_credential "$credentials_root/database/spring.datasource.password"
ensure_credential "$credentials_root/quote/F1_QUOTES_SIGNING_SECRET"
ensure_credential "$credentials_root/outcome/F1_OUTCOME_CREDENTIAL"
