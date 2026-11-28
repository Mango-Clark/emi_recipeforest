# Project Guidance

- RecipeForest is an EMI addon. Prefer EMI APIs, state, lifecycle, widgets, and extension points over parallel implementations or unnecessary Mixins.
- Keep shared code in `common`; keep loader-specific code in its loader module. Do not reference loader classes from `common`.
- `1.21` targets Minecraft 1.21.1, Java 21, Fabric and NeoForge. `1.20` targets Minecraft 1.20.1, Java 17, Fabric and Forge. Keep each branch's dependencies and loaders separate.
- Keep user-facing text in English and Korean together, using Minecraft/EMI localization.
- Keep changes focused. Update `CHANGELOG.md` for notable user-facing changes. Do not bump versions, release, or push without explicit instruction.
- Build with the project's Gradle Wrapper and the JDK required by the branch.
