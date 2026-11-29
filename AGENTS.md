# Project Guidance

- RecipeForest is an EMI addon. Prefer EMI APIs, state, lifecycle, widgets, and extension points over parallel implementations or unnecessary Mixins.
- Keep shared code in `common`; keep loader-specific code in its loader module. Do not reference loader classes from `common`.
- `1.21` targets Minecraft 1.21.1, Java 21, Fabric and NeoForge. `1.20` targets Minecraft 1.20.1, Java 17, Fabric and Forge. Keep each branch's dependencies and loaders separate.
- Keep user-facing text in English and Korean together, using Minecraft/EMI localization.
- Keep changes focused. Update `CHANGELOG.md` for notable user-facing changes. Do not bump versions, release, or push without explicit instruction.
- Build with the project's Gradle Wrapper and the JDK required by the branch.

## Efficient Continuation

- Reuse established context, decisions, and results. Do not repeat completed work or recheck unchanged files without new evidence.
- Batch independent reads and commands, limit tool output, and summarize large logs with scripts.
- Use subagents only when they provide a clear benefit; give them only the context they need. Minimize polling, messages, and duplicate verification.
- Keep settled decisions unless new evidence warrants review. Match reasoning and progress updates to the task's complexity.
- Maintain accuracy, safety, and code quality. Run required checks, and preserve key decisions, status, and constraints when handing off or compressing context.
- Complete implementation and verification; do not stop at a plan. Prompts cannot reduce actual reasoning effort or context size; compact or hand off the essential state when needed.
