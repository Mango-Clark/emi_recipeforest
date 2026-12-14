import { mkdtemp, mkdir, rm, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { create } from "@actions/glob";
import { expect, test } from "@jest/globals";

test("finds Gradle cache inputs under a globstar", async () => {
  const directory = await mkdtemp(join(tmpdir(), "setup-java-cache-glob-"));
  try {
    const nested = join(directory, "module");
    await mkdir(nested);
    const expected = join(nested, "build.gradle.kts");
    await writeFile(expected, "");
    await writeFile(join(nested, "README.md"), "");

    const globber = await create(join(directory, "**", "*.gradle*"));
    expect(await globber.glob()).toEqual([expected]);
  } finally {
    await rm(directory, { recursive: true, force: true });
  }
});
