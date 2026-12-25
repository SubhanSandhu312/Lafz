"""Publishes the newest version of Lafz with one command.

1. Write the new version at the top of versions.json: a higher code, a name, the date and what changed.
2. python scripts/release.py            builds, checks, pushes to GitHub, publishes the release and updates the website
   python scripts/release.py --check    only builds and checks, and publishes nothing

Phones and the website read the newest release on GitHub, so everyone sees it a few minutes later.
"""
import hashlib, json, os, pathlib, re, shutil, subprocess, sys, zipfile

REPO = "SubhanSandhu312/Lafz"
# Android only installs an update that was signed with the same key as the app on the phone.
SIGNER = "b81f355b14bfaf96e17999ef85165560be6d7eb7e5f0033f56511e24b9c9cf2d"

root = pathlib.Path(__file__).resolve().parent.parent
os.chdir(root)
only_check = "--check" in sys.argv
stop = lambda why: sys.exit("Stopped: " + why)

def run(*cmd, cwd=root, quiet=False, may_fail=False):
    exe = shutil.which(cmd[0]) or cmd[0]
    done = subprocess.run([exe, *cmd[1:]], cwd=cwd, text=True, encoding="utf-8", errors="replace", stdout=subprocess.PIPE if quiet else None, stderr=subprocess.STDOUT if quiet else None)
    if done.returncode and not may_fail: stop(f"{' '.join(cmd[:4])} failed.\n{(done.stdout or '')[-2000:]}")
    return (done.stdout or "").strip() if not done.returncode else ""

def secrets():
    """Every private value on this PC, from the two files that never leave it."""
    found = {}
    for name in ("local.properties", "backend/.env"):
        path = root / name
        for line in path.read_text(encoding="utf-8").splitlines() if path.exists() else []:
            key, _, value = line.partition("=")
            if re.search(r"KEY|URI|SECRET|PASSWORD|TOKEN", key):
                for v in value.strip().strip('"').split(","):
                    if len(v.strip()) > 11: found[v.strip()] = f"{key.strip()} from {name}"
                login = re.search(r"://([^:/]+):([^@]+)@", value)
                if login: found[login.group(2)] = f"the password in {key.strip()}"
    return found

versions = json.loads((root / "versions.json").read_text(encoding="utf-8"))
new, *old = versions
if any(new["code"] <= v["code"] for v in old): stop("the code at the top of versions.json must be the highest.")
tag = "v" + new["name"]
if not only_check and run("gh", "release", "view", tag, "-R", REPO, quiet=True, may_fail=True): stop(f"{tag} is already published. Add a new version at the top of versions.json.")

print("1. Looking for keys and passwords in the files that will be public")
private = secrets()
for name in run("git", "-c", "core.quotepath=off", "ls-files", "-co", "--exclude-standard", quiet=True).splitlines():
    path = root / name
    if not path.is_file(): continue
    data = path.read_bytes()
    for value, what in private.items():
        if value.encode() in data: stop(f"{name} contains {what}. Nothing was published.")

print("2. Building", new["name"])
run(str(root / ("gradlew.bat" if os.name == "nt" else "gradlew")), ":app:assembleRelease", "--console=plain", "-q")
apk = root / "Lafz.apk"
shutil.copyfile(root / "app/build/outputs/apk/release/app-release.apk", apk)

print("3. Checking the app file")
with zipfile.ZipFile(apk) as z:
    for part in z.namelist():
        data = z.read(part)
        for value, what in private.items():
            if value.encode() in data: stop(f"the app contains {what}. Nothing was published.")
sdk = pathlib.Path(re.search(r"sdk\.dir=(.*)", (root / "local.properties").read_text()).group(1).replace("\\:", ":").replace("\\\\", "/"))
tools = sorted((sdk / "build-tools").iterdir(), key=lambda p: [int(n) for n in re.findall(r"\d+", p.name)])[-1]
signed = run(str(tools / ("apksigner.bat" if os.name == "nt" else "apksigner")), "verify", "--print-certs", str(apk), quiet=True)
if SIGNER not in signed: stop("this PC signs with another key, so phones would refuse the update. Bring back the old ~/.android/debug.keystore.")
badge = run(str(tools / ("aapt2.exe" if os.name == "nt" else "aapt2")), "dump", "badging", str(apk), quiet=True)
if f"versionCode='{new['code']}' versionName='{new['name']}'" not in badge: stop("the app does not carry the version from versions.json.")

out = root / "dist"; out.mkdir(exist_ok=True)
data = apk.read_bytes()
(out / "version.json").write_text(json.dumps({
    **new, "apk": f"https://github.com/{REPO}/releases/download/{tag}/Lafz.apk", "sha256": hashlib.sha256(data).hexdigest(), "size": len(data),
    "history": [{k: v[k] for k in ("name", "date", "notes")} for v in old],
}, ensure_ascii=False, indent=1), encoding="utf-8")
print(f"   {len(data) / 1048576:.1f} MB, version {new['name']}, no private values inside")
if only_check: sys.exit("Everything is ready. Nothing was published.")

print("4. Sending the code to GitHub")
if run("git", "status", "--porcelain", quiet=True):
    run("git", "add", "-A"); run("git", "commit", "-q", "-m", f"Lafz {new['name']}")
run("git", "push", "-q", "origin", "HEAD:main")

print("5. Publishing the release")
(out / "notes.md").write_text("\n".join("- " + n for n in new["notes"]) + "\n", encoding="utf-8")
run("gh", "release", "create", tag, str(apk), str(out / "version.json"), "-R", REPO, "--target", "main", "--latest", "--title", f"Lafz {new['name']}", "--notes-file", str(out / "notes.md"))

print("6. Updating the website")
run("npm", "run", "site", cwd=root / "backend", quiet=True)
run("npx", "vercel", "--prod", "--yes", cwd=root / "backend", quiet=True)
print(f"Done. {new['name']} is live at https://lafz-keyboard.vercel.app, and phones will offer it within a few hours.")
