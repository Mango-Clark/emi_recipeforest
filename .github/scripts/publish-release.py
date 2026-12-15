"""Register the GitHub-verified release assets on both mod platforms."""

import hashlib
import json
import os
import re
import subprocess
import sys
import uuid
from pathlib import Path
from urllib.error import HTTPError, URLError
from urllib.request import HTTPRedirectHandler, Request, build_opener

MODRINTH = "https://api.modrinth.com/v2"
CURSEFORGE = "https://minecraft.curseforge.com/api"
EMI_MODRINTH = "fRiHVvU7"
FABRIC_API_MODRINTH = "P7dR8mSH"
CHECKPOINT = "\n<!-- RecipeForest publishing state\n"


class PublishError(Exception):
    pass


class FailedRequest(PublishError):
    def __init__(self, url, status):
        super().__init__(f"{url} returned HTTP {status}")
        self.status = status


class NoRedirect(HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        return None  # Do not forward upload credentials to a redirect target.


def sha256(data):
    return hashlib.sha256(data).hexdigest()


def request(url, headers, metadata=None, jar=None, field=None):
    data = None
    headers = {"User-Agent": "Mango-Clark/emi_recipeforest (GitHub Release)", **headers}
    if jar is not None:
        boundary = uuid.uuid4().hex
        headers["Content-Type"] = f"multipart/form-data; boundary={boundary}"
        data = (
            f'--{boundary}\r\nContent-Disposition: form-data; name="{field}"\r\n'
            'Content-Type: application/json\r\n\r\n'
            f'{json.dumps(metadata)}\r\n'
            f'--{boundary}\r\nContent-Disposition: form-data; name="file"; filename="{jar.name}"\r\n'
            'Content-Type: application/java-archive\r\n\r\n'
        ).encode() + jar.read_bytes() + f"\r\n--{boundary}--\r\n".encode()
    try:
        with build_opener(NoRedirect()).open(Request(url, data, headers), timeout=90) as response:
            return json.load(response)
    except HTTPError as error:
        raise FailedRequest(url, error.code) from None
    except (OSError, URLError, ValueError):
        raise PublishError(f"{url} did not return a valid JSON response") from None


def github(path, *, data=None, method=None, pages=False):
    args = ["gh", "api", f"repos/{os.environ['GITHUB_REPOSITORY']}/{path}"]
    if method:
        args += ["--method", method, "--input", "-"]
    if pages:
        args += ["--paginate", "--slurp"]
    return json.loads(subprocess.check_output(args, input=None if data is None else json.dumps(data), text=True))


def config(name, pattern):
    value = os.environ.get(name, "")
    if not re.fullmatch(pattern, value):
        raise PublishError(f"Missing or invalid {name} in the selected GitHub environment")
    return value


def receipt_id(platform, value):
    pattern = r"[A-Za-z0-9]+" if platform == "modrinth" else r"[1-9][0-9]*"
    if not isinstance(value, (str, int)) or isinstance(value, bool) or not re.fullmatch(pattern, str(value)):
        raise PublishError(f"{platform} did not return a valid ID")
    return str(value)


def dependency_versions(targets):
    versions = {}
    for target in targets:
        game = target["minecraft"]
        properties = subprocess.check_output(["git", "show", f"{target['ref']}:gradle.properties"], text=True)
        (versions[game],) = re.findall(r"^emi_version=(\S+)$", properties, re.MULTILINE)
    return versions


def modrinth_dependencies(emi_versions, assets):
    releases = request(f"{MODRINTH}/project/{EMI_MODRINTH}/version", {})
    result = {}
    for game, loader in assets:
        version = f"{emi_versions[game]}+{loader}"
        ids = [release["id"] for release in releases if release["version_number"] == version
               and game in release["game_versions"] and loader in release["loaders"]]
        if len(ids) != 1:
            raise PublishError(f"Expected one official Modrinth EMI version for {version}")
        dependencies = [{"project_id": EMI_MODRINTH, "version_id": ids[0], "dependency_type": "required"}]
        if loader == "fabric":
            dependencies.append({"project_id": FABRIC_API_MODRINTH, "dependency_type": "required"})
        result[game, loader] = dependencies
    return result


def curseforge_versions(headers, assets):
    versions = request(f"{CURSEFORGE}/game/versions", headers)
    result = {}
    for name in {name for pair in assets for name in pair}:
        ids = [row["id"] for row in versions if row["name"].casefold() == name]
        if len(ids) != 1:
            raise PublishError(f"Expected one CurseForge game version ID for {name}")
        result[name] = ids[0]
    return result


def save_state(release_path, notes, state):
    body = f"{notes}{CHECKPOINT}{json.dumps(state, sort_keys=True, indent=2)}\n-->"
    github(release_path, data={"body": body}, method="PATCH")


def stage_release(tag, notes, jars, manifest, projects, staging):
    matches = [release for page in github("releases?per_page=100", pages=True) for release in page
               if release["tag_name"] == tag]
    if len(matches) > 1:
        raise PublishError(f"Multiple GitHub Releases found for {tag}")
    if matches:
        release = matches[0]
    else:
        release = github("releases", method="POST", data={
            "tag_name": tag, "target_commitish": os.environ["PRIMARY_SHA"],
            "name": tag, "body": notes, "draft": True, "prerelease": False,
        })

    release_path = f"releases/{release['id']}"
    old_notes, marker, saved = (release["body"] or "").partition(CHECKPOINT)
    expected = {"sha256": manifest, "projects": projects, "staging": staging}
    if marker:
        state = json.loads(saved.removesuffix("\n-->"))
        if old_notes != notes or any(state[key] != value for key, value in expected.items()):
            raise PublishError(f"{tag} already has different release notes, assets or publishing targets")
    elif release["draft"]:
        subprocess.run(["gh", "release", "upload", tag, *jars, "--clobber"], check=True)
        state = {**expected, "receipts": {platform: {} for platform in projects}}
    else:
        raise PublishError(f"Published GitHub Release {tag} has no publishing state")

    assets = github(release_path)["assets"]
    actual = sorted((asset["name"], asset["size"], asset["digest"]) for asset in assets)
    if actual != sorted((jar.name, jar.stat().st_size, f"sha256:{manifest[jar.name]}") for jar in jars):
        raise PublishError(f"GitHub Release {tag} assets do not match the build output")
    if not marker:
        save_state(release_path, notes, state)
    return release_path, state, release["draft"]


def register(platform, jar, release_path, notes, state, draft, upload):
    receipts = state["receipts"][platform]
    if jar.name in receipts:
        previous = receipts[jar.name]
        if previous is None:
            raise PublishError(f"{platform}: check {jar.name} in the author dashboard before retrying an unknown upload")
        print(f"{platform}: {jar.name} already registered as {receipt_id(platform, previous)}", flush=True)
        return
    if not draft:
        raise PublishError(f"Published GitHub Release is missing the {platform} receipt for {jar.name}")

    # A durable marker also covers interruption after the server accepted the POST.
    receipts[jar.name] = None
    save_state(release_path, notes, state)
    try:
        receipts[jar.name] = receipt_id(platform, upload())
    except FailedRequest as error:
        if error.status in (401, 403):
            del receipts[jar.name]
            save_state(release_path, notes, state)
        raise
    save_state(release_path, notes, state)
    print(f"{platform}: {jar.name} registered as {receipts[jar.name]}", flush=True)


def main():
    version = config("RELEASE_VERSION", r"[0-9]+\.[0-9]+\.[0-9]+")
    staging = config("PUBLISH_MODE", r"staging|public") == "staging"
    projects = {"modrinth": config("MODRINTH_PROJECT_ID", r"[A-Za-z0-9]+"),
                "curseforge": config("CURSEFORGE_PROJECT_ID", r"[1-9][0-9]*")}
    modrinth_auth = {"Authorization": config("MODRINTH_TOKEN", r"\S+")}
    curseforge_auth = {"X-Api-Token": config("CURSEFORGE_TOKEN", r"\S+")}
    notes = Path("release-notes.md").read_text(encoding="utf-8")
    targets = json.loads(os.environ["RELEASE_TARGETS"])["include"]
    assets = [(target["minecraft"], loader) for target in targets for loader in target["loaders"].split()]
    jars = [Path("dist", f"emi_recipeforest-{version}+{game}+{loader}.jar") for game, loader in assets]
    manifest = {jar.name: sha256(jar.read_bytes()) for jar in jars}
    tag = f"staging-v{version}" if staging else f"v{version}"
    release_path, state, draft = stage_release(tag, notes, jars, manifest, projects, staging)

    if not all(jar.name in state["receipts"]["modrinth"] for jar in jars):
        dependencies = modrinth_dependencies(dependency_versions(targets), assets)
    for (game, loader), jar in zip(assets, jars):
        def upload():
            metadata = {
                "project_id": projects["modrinth"], "name": f"{version} ({game}, {loader})",
                "version_number": f"{version}+{game}+{loader}", "version_type": "release",
                "game_versions": [game], "loaders": [loader], "changelog": notes,
                "dependencies": dependencies[game, loader], "featured": False,
                "status": "draft" if staging else "listed", "file_parts": ["file"], "primary_file": "file",
            }
            response = request(f"{MODRINTH}/version", modrinth_auth, metadata, jar, "data")
            fields = ("project_id", "version_number", "status", "version_type", "game_versions", "loaders", "changelog")
            if any(response[key] != metadata[key] for key in fields):
                raise PublishError(f"Modrinth returned unexpected version metadata for {jar.name}")
            dependency_keys = ("project_id", "version_id", "dependency_type")
            expected = {tuple(dep.get(key) for key in dependency_keys) for dep in metadata["dependencies"]}
            actual = {tuple(dep.get(key) for key in dependency_keys) for dep in response["dependencies"]}
            if actual != expected:
                raise PublishError(f"Modrinth returned unexpected dependencies for {jar.name}")
            files = [(file["filename"], file["primary"], file["hashes"]["sha512"]) for file in response["files"]]
            if files != [(jar.name, True, hashlib.sha512(jar.read_bytes()).hexdigest())]:
                raise PublishError(f"Modrinth returned unexpected file metadata for {jar.name}")
            return response["id"]

        register("modrinth", jar, release_path, notes, state, draft, upload)

    if not all(jar.name in state["receipts"]["curseforge"] for jar in jars):
        game_versions = curseforge_versions(curseforge_auth, assets)
    for (game, loader), jar in zip(assets, jars):
        def upload():
            dependencies = [{"slug": "emi", "projectID": "580555", "type": "requiredDependency"}]
            if loader == "fabric":
                dependencies.append({"slug": "fabric-api", "projectID": "306612", "type": "requiredDependency"})
            metadata = {
                "displayName": f"{version} ({game}, {loader})", "releaseType": "release",
                "gameVersions": [game_versions[game], game_versions[loader]],
                "changelog": notes, "changelogType": "markdown", "relations": {"projects": dependencies},
                "isMarkedForManualRelease": staging,
            }
            response = request(f"{CURSEFORGE}/projects/{projects['curseforge']}/upload-file",
                               curseforge_auth, metadata, jar, "metadata")
            return response["id"]

        register("curseforge", jar, release_path, notes, state, draft, upload)


if __name__ == "__main__":
    try:
        main()
    except (PublishError, subprocess.CalledProcessError, OSError, ValueError, KeyError) as error:
        sys.exit(str(error))
