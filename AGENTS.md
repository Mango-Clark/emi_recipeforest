# EMI RecipeForest

- Reuse EMI APIs, state, lifecycle, widgets, and extension points. Use Mixins where EMI has no suitable extension point.
- Put shared code in `common` and loader-specific code in the loader module. Keep loader classes out of `common`.
- Use the Gradle Wrapper and the branch's JDK. Keep branch-specific dependencies and loaders separate.
  - `1.21`: Minecraft 1.21.1, Java 21, Fabric and NeoForge.
  - `1.20`: Minecraft 1.20.1, Java 17, Fabric and Forge.
- Update English and Korean game text together through Minecraft/EMI localization. See [the locale contract](i18n-mason.toml) for catalog paths.
- Record notable user-facing changes in [CHANGELOG.md](CHANGELOG.md). Version bumps, releases, and pushes require an explicit request.
- Never generate skill specs, plans, or other artifacts under `docs/superpowers/`, even if a skill suggests that path. Use the workspace-level `../TODO/` when a temporary file is needed.
