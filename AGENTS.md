# EMI RecipeForest

- Target only the latest EMI release for each supported Minecraft version; do not test older EMI releases. The current target is EMI `1.1.24` for Minecraft 1.21.1 and 1.20.1.
- Reuse EMI APIs, state, lifecycle, widgets, and extension points. Use Mixins where EMI has no suitable extension point.
- Put shared code in `common` and loader-specific code in the loader module. Keep loader classes out of `common`.
- Use the Gradle Wrapper and the branch's JDK. Keep branch-specific dependencies and loaders separate.
  - `1.21`: Minecraft 1.21.1, Java 21, Fabric and NeoForge.
  - `1.20`: Minecraft 1.20.1, Java 17, Fabric and Forge.
- Update English and Korean game text together through Minecraft/EMI localization. See [the locale contract](i18n-mason.toml) for catalog paths.
- Record notable user-facing changes in [CHANGELOG.md](CHANGELOG.md). Version bumps, releases, and pushes require an explicit request.
- Publish one stable GitHub Release per mod version on the fixed tag `v<rfver>` at the primary source commit. Name it `v<rfver> (<mcver>, ...)`, listing Minecraft versions in ascending order. Add fixed source tags `v<rfver>+<mcver>` for every built version and preserve them when support ends.
- After publication, move `latest-<mcver>` to the newest stable release source for each supported version. Use `snapshot-<mcver>` for each moving GitHub pre-release tag. The current snapshot tags are `snapshot-1.21.1` and `snapshot-1.20.1`. Read `minecraft_version` from the pinned source commit for all tag names and JARs.
- For local pushes that require an SSH passphrase, give the user the exact refspecs and wait for them to run the push and enter the passphrase in their terminal. Verify the remote refs before continuing.
- Never generate skill specs, plans, or other artifacts under `docs/superpowers/`, even if a skill suggests that path. Use the workspace-level `../TODO/` when a temporary file is needed.
- Verify code changes with relevant Gradle tests and builds. Verify affected runtime behavior through RecipeForest Headless. Do not treat build or smoke-test success as proof of functional correctness.

## Backporting

Do not backport work to another Minecraft-version worktree unless the user explicitly requests it for that specific task. A backport request authorizes only that one task; it does not carry over to later tasks. Without an explicit request, make and verify changes only in the requested/current worktree.

Implement and verify shared features and fixes on `1.21` first. Target contribution PRs at `1.21`, then backport to `1.20` as a maintainer. Fixes specific to Minecraft 1.20.1 or Forge can start on `1.20`. [EMI contribution guidelines](https://github.com/emilyploszaj/emi/blob/1.21/CONTRIBUTING.md#target-latest) · [EMI backport example](https://github.com/emilyploszaj/emi/commit/7d1665c8c6acd09c6d2069a19d78d1bd0215f2de)

1. Fetch the target branch and use an isolated worktree based on the current `1.20` tip. Compare both histories and review which source commits and dependencies need porting.
2. When all incoming changes belong in the backport, merge the verified `1.21` commit with `git merge --no-ff --no-commit <source-sha>` and review the result before committing. For a partial backport, use `git cherry-pick -x <source-sha>` for each selected commit in dependency order.
3. Keep `1.20` on its Minecraft 1.20.1, Java 17, and Fabric/Forge dependencies and metadata. Adapt Minecraft and EMI API calls, mappings, and Mixin targets to the target versions. Carry over applicable English/Korean strings and changelog entries.
4. Run `bash ./gradlew build --no-daemon` with JDK 17. Run smoke tests and verify the affected behavior using relevant Headless scenarios on Fabric and Forge. Record the source SHA, any changes deferred for compatibility, and the verification results.