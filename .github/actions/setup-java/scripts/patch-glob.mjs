import { readFile, writeFile } from "node:fs/promises";

const sourcePath = new URL(
  "../node_modules/@actions/glob/lib/internal-pattern.js",
  import.meta.url,
);
const oldCall = String.raw`return this.minimatch.matchOne(itemPath.split(IS_WINDOWS ? /\\+/ : /\/+/), this.minimatch.set[0], true);`;
const publicCall = "return this.minimatch.match(itemPath, true);";
const source = await readFile(sourcePath, "utf8");

// Remove when @actions/glob supports minimatch 11 (actions/toolkit#2564).
if (!source.includes(publicCall)) {
  const occurrences = source.split(oldCall).length - 1;
  if (occurrences !== 1) {
    throw new Error(
      `Expected one matchOne call in ${sourcePath.pathname}, found ${occurrences}`,
    );
  }
  await writeFile(sourcePath, source.replace(oldCall, publicCall));
}
