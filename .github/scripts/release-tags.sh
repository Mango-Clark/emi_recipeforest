#!/usr/bin/env bash
set -euo pipefail

tag="v$RELEASE_VERSION"
targets="$(jq -r '.include[] | [.minecraft, .ref] | @tsv' <<< "$RELEASE_TARGETS")"

case "$1" in
  fixed)
    git config user.name "github-actions[bot]"
    git config user.email "41898282+github-actions[bot]@users.noreply.github.com"
    refs=()

    ensure_tag() {
      local name="$1" commit="$2"
      local ref="refs/tags/$name" existing
      existing="$(git ls-remote --refs origin "$ref")"
      if [[ -n "$existing" ]]; then
        git fetch --no-tags origin "$ref"
        if [[ "$(git rev-parse 'FETCH_HEAD^{commit}')" != "$commit" ]]; then
          echo "$name already points to a different commit; expected $commit" >&2
          exit 1
        fi
      else
        git tag -a "$name" -m "$name" "$commit"
        refs+=("$ref")
      fi
    }

    ensure_tag "$tag" "$PRIMARY_SHA"
    while IFS=$'\t' read -r game sha; do
      ensure_tag "$tag+$game" "$sha"
    done <<< "$targets"
    if (( ${#refs[@]} )); then
      git push --atomic origin "${refs[@]}"
    fi
    ;;
  latest)
    published="$(gh api --paginate "repos/$GITHUB_REPOSITORY/releases" \
      --jq '.[] | select(.draft == false and .prerelease == false) | .tag_name')"
    refs=()
    leases=()
    while IFS=$'\t' read -r game sha; do
      ref="refs/tags/latest-$game"
      current="$(git ls-remote --refs origin "$ref")"
      old_sha="${current%%$'\t'*}"
      if [[ "$old_sha" == "$sha" ]]; then
        continue
      fi

      game_tags="$(git ls-remote --refs origin "refs/tags/v*+$game" "refs/tags/v*/$game")"
      while IFS=$'\t' read -r _ game_ref; do
        name="${game_ref#refs/tags/}"
        base="${name%[+/]*}"
        if [[ "$base" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ && "$base" != "$tag" ]] \
          && grep -Fxq -e "$base" -e "release/$base" <<< "$published" \
          && [[ "$(printf '%s\n' "$tag" "$base" | sort -V | tail -n1)" == "$base" ]]; then
          echo "Keeping $ref because $base already published Minecraft $game."
          continue 2
        fi
      done <<< "$game_tags"

      leases+=("--force-with-lease=$ref:$old_sha")
      refs+=("$sha:$ref")
    done <<< "$targets"
    if (( ${#refs[@]} )); then
      git push --atomic "${leases[@]}" origin "${refs[@]}"
    fi
    ;;
  *)
    echo "Usage: $0 fixed|latest" >&2
    exit 2
    ;;
esac
