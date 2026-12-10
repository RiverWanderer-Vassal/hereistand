#!/usr/bin/env python3
# CORE FILE: comes from the core repo via tools/sync-core.sh. Change it in core, not in a module repo.
"""Copies this module's test-report game files into its private repo (docs/core-rules.md, "Reporting"; Mark,
2026-12-10: "aren't the game logs in the github issue?? They should be!!!!!").

A test report's game files (the logs zip) hold the players' names and chat, so the report service keeps them
private: the public issue lists them without a link, and only its admin token can fetch them. This job (run by
.github/workflows/report-files.yml once a day, or by hand) fetches them with that token and commits them to
this repo's private branch `test-reports`, one folder per issue:

  <issue>/                 the first report's files, and report.json (the service's answer)
  <issue>/copy-<k>/        the other players' copies of the same game's report

and puts one comment on the public issue linking the folder (only the module's developers can open it).
A folder is updated while its issue is open (a later copy joins it) and removed when the service has deleted the
report's files (60 days after the issue closes, 180 at most). The branch is one commit with no history, replaced on
each change, so nothing is kept longer than the service keeps it.

Environment: RELAY_ADMIN_TOKEN (the report service's ADMIN_TOKEN; without it, nothing to do), ISSUES_TOKEN (Issues
write on the issues repo, for the comment; optional), GITHUB_TOKEN (reads the public issues), GITHUB_REPOSITORY
(this repo, for the link), RELAY, ISSUES_REPO, GITHUB_API (for tests), DRY_RUN=1 (print only), BRANCH.
"""
import json, os, shutil, subprocess, sys, tempfile, urllib.parse, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
RELAY = os.environ.get("RELAY", "https://dice.commandsandcolors.workers.dev").rstrip("/")
ISSUES = os.environ.get("ISSUES_REPO", "RiverWanderer-Vassal/vassal-module-issues")
API = os.environ.get("GITHUB_API", "https://api.github.com").rstrip("/")
ADMIN = os.environ.get("RELAY_ADMIN_TOKEN", "").strip()
WRITE = os.environ.get("ISSUES_TOKEN", "").strip()
READ = os.environ.get("GITHUB_TOKEN", "").strip()
HERE_REPO = os.environ.get("GITHUB_REPOSITORY", "")
BRANCH = os.environ.get("BRANCH", "test-reports")
DRY = os.environ.get("DRY_RUN") == "1"


def http(url, token=None, method="GET", body=None, raw=False):
    req = urllib.request.Request(url, method=method, data=None if body is None else json.dumps(body).encode())
    if token: req.add_header("Authorization", "Bearer " + token)
    req.add_header("Accept", "application/octet-stream" if raw else "application/json")
    if body is not None: req.add_header("Content-Type", "application/json")
    with urllib.request.urlopen(req, timeout=120) as r:
        data = r.read()
    return data if raw else json.loads(data or b"null")


def git(*args, cwd=None, check=True):
    return subprocess.run(["git", *args], cwd=cwd or ROOT, check=check, capture_output=True, text=True).stdout.strip()


TMP = f"report-files-{os.getpid()}"


def main():
    work = tempfile.mkdtemp(prefix="report-files-")
    try:
        run(os.path.join(work, "tree"))
    finally:
        git("worktree", "remove", "--force", os.path.join(work, "tree"), check=False)
        git("branch", "-D", TMP, check=False)
        shutil.rmtree(work, ignore_errors=True)


def run(tree):
    if not ADMIN:
        print("no RELAY_ADMIN_TOKEN secret: nothing to do (docs/core-rules.md, Reporting)"); return
    name = json.load(open(os.path.join(ROOT, "module.json")))["name"]
    labels = urllib.parse.quote(f"test-report,mod: {name}")
    issues, page = [], 1
    while True:
        batch = http(f"{API}/repos/{ISSUES}/issues?labels={labels}&state=all&per_page=100&page={page}", READ or None)
        issues += [i for i in batch if "pull_request" not in i]
        if len(batch) < 100: break
        page += 1

    have = git("ls-remote", "--heads", "origin", BRANCH)
    if have:
        git("fetch", "-q", "origin", f"{BRANCH}:refs/remotes/origin/{BRANCH}")
        git("worktree", "add", "-q", "--detach", tree, f"origin/{BRANCH}")
    else:
        git("worktree", "add", "-q", "--detach", tree)
        git("checkout", "-q", "--orphan", TMP, cwd=tree)
        git("rm", "-rq", "--cached", ".", cwd=tree, check=False)
        for f in os.listdir(tree):
            if f != ".git": shutil.rmtree(os.path.join(tree, f)) if os.path.isdir(os.path.join(tree, f)) else os.remove(os.path.join(tree, f))
        with open(os.path.join(tree, "README.md"), "w") as f:
            f.write(f"# Test-report game files: {name}\n\nPrivate copies of the game files of this module's test reports on "
                    f"{ISSUES}, one folder per issue (tools/report-files.py). Never merge this branch.\n")

    new, changed, gone = [], [], []
    for i in sorted(issues, key=lambda i: i["number"]):
        n = i["number"]; folder = os.path.join(tree, str(n))
        try:
            info = http(f"{RELAY}/reports/by-issue/{n}/files", ADMIN)
        except Exception as e:
            print(f"#{n}: {e}"); continue
        if info.get("deleted"):
            if os.path.isdir(folder): shutil.rmtree(folder); gone.append(n)
            continue
        if os.path.isdir(folder) and i["state"] == "closed": continue   # kept until the service deletes the files
        sources = [(info["reportId"], info.get("files", []), folder)] + \
                  [(c["reportId"], c.get("files", []), os.path.join(folder, f"copy-{k}")) for k, c in enumerate(info.get("copies", []), 1)]
        fresh = not os.path.isdir(folder); got = 0
        for rid, files, dest in sources:
            for fn in files:
                p = os.path.join(dest, fn)
                if os.path.exists(p): continue
                os.makedirs(dest, exist_ok=True)
                data = http(f"{RELAY}/reports/{rid}/files/{urllib.parse.quote(fn)}", ADMIN, raw=True)
                with open(p, "wb") as f: f.write(data)
                got += 1
        if got or fresh:
            os.makedirs(folder, exist_ok=True)
            with open(os.path.join(folder, "report.json"), "w") as f:
                json.dump({"issue": n, "title": i["title"], "url": i["html_url"], **info}, f, indent=2)
            (new if fresh else changed).append(n)
        print(f"#{n}: {got} file(s){' (new)' if fresh else ''}")

    if not (new or changed or gone):
        print("nothing new"); return
    git("add", "-A", ".", cwd=tree)
    msg = "test-report files: " + ", ".join([f"#{n} new" for n in new] + [f"#{n} updated" for n in changed] + [f"#{n} removed" for n in gone])
    if DRY:
        print("DRY RUN:", msg); print(git("status", "--short", cwd=tree)); return
    # one commit with no history, replacing the branch: a file the service has deleted is gone here too
    env = dict(os.environ, GIT_AUTHOR_NAME="report-files", GIT_AUTHOR_EMAIL="report-files@users.noreply.github.com",
               GIT_COMMITTER_NAME="report-files", GIT_COMMITTER_EMAIL="report-files@users.noreply.github.com")
    sha = subprocess.run(["git", "commit-tree", git("write-tree", cwd=tree), "-m", msg], cwd=tree, env=env, check=True,
                         capture_output=True, text=True).stdout.strip()
    git("push", "-q", "--force", "origin", f"{sha}:refs/heads/{BRANCH}", cwd=tree)
    print("pushed:", msg)
    for n in new:
        link = f"https://github.com/{HERE_REPO}/tree/{BRANCH}/{n}" if HERE_REPO else f"branch {BRANCH}, folder {n}"
        if not WRITE:
            print(f"#{n}: no ISSUES_TOKEN, so no comment on the issue; the files are at {link}"); continue
        http(f"{API}/repos/{ISSUES}/issues/{n}/comments", WRITE, "POST",
             {"body": f"Game files for the module's developers (private): {link}"})


if __name__ == "__main__":
    main()
