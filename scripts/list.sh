#!/usr/bin/env bash
set -euo pipefail

LIMIT="${LIMIT:-20}"
INCLUDE_PRERELEASES="${INCLUDE_PRERELEASES:-0}"
ALLOW_SHORT_VERSIONS="${ALLOW_SHORT_VERSIONS:-0}"
MAX_PATCH_DIGITS="${MAX_PATCH_DIGITS:-2}"

REPOSITORIES=(
  "Joomla CMS|https://github.com/joomla/joomla-cms.git"
  "WordPress|https://github.com/WordPress/WordPress.gith"
  "Drupal|https://github.com/drupal/drupal.git"
)

normalize_url() {
  local url="$1"
  if [[ "$url" == *.gith ]]; then
    printf '%s\n' "${url%.gith}.git"
  else
    printf '%s\n' "$url"
  fi
}

version_regex() {
  local numeric='[0-9]+\.[0-9]+\.[0-9]+'
  if [[ "$ALLOW_SHORT_VERSIONS" == "1" ]]; then
    numeric='[0-9]+(\.[0-9]+){1,3}'
  fi

  if [[ "$INCLUDE_PRERELEASES" == "1" ]]; then
    printf '%s\n' "^[vV]?${numeric}([-+][0-9A-Za-z.-]+)?$"
    return
  fi

  printf '%s\n' "^[vV]?${numeric}$"
}

latest_versions() {
  local url="$1"
  local regex
  regex="$(version_regex)"

  git ls-remote --tags --refs "$url" |
    awk '{ sub("^refs/tags/", "", $2); print $2 }' |
    awk -v regex="$regex" -v max_patch_digits="$MAX_PATCH_DIGITS" '$0 ~ regex {
      key = $0
      sub(/^[vV]/, "", key)
      stable = key
      sub(/[-+].*$/, "", stable)
      split(stable, parts, ".")
      if (max_patch_digits > 0 && length(parts[3]) > max_patch_digits) {
        next
      }
      print key "\t" $0
    }' |
    sort -t $'\t' -k1,1Vr |
    awk -F '\t' -v limit="$LIMIT" '!seen[$2]++ {
      print $2
      count++
      if (count >= limit) exit
    }'
}

main() {
  for item in "${REPOSITORIES[@]}"; do
    local name="${item%%|*}"
    local raw_url="${item#*|}"
    local url
    url="$(normalize_url "$raw_url")"

    printf '\n%s\n' "$name"
    printf 'URL: %s\n' "$url"
    printf 'Últimas %s versões%s%s:\n' \
      "$LIMIT" \
      "$([[ "$INCLUDE_PRERELEASES" == "1" ]] && printf ' incluindo pre-releases' || true)" \
      "$([[ "$ALLOW_SHORT_VERSIONS" == "1" ]] && printf ' incluindo tags curtas' || true)"

    latest_versions "$url" | nl -w2 -s'. '
  done
}

main "$@"