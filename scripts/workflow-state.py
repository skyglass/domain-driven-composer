#!/usr/bin/env python3
"""Print the facts of the workflow state as JSON, and the workflow that comes next (ADR-109).

Every workflow skill starts from this output instead of working the state out by reading. The script only reads: git,
the files under doc/, and, unless --offline, the GitHub issue of branch issue<N> (to find its backlog changeset).

Usage: scripts/workflow-state.py [--root DIR] [--branch NAME] [--offline]
"""

import argparse
import json
import re
import subprocess
import sys
from pathlib import Path

# ADR-110 and ADR-111 apply to the changesets of GitHub issues from this number on.
FIRST_AUDITED_ISSUE = 1
REQUIRED_GATES = (
    "acceptance-criteria-traced",
    "trace-targets-exist",
    "dependencies-done",
    "open-questions-resolved",
)
FLAG_GATES = ("scope-stays-in-bounds", "failure-paths-tested", "events-stay-the-source-of-truth",
              "built-as-the-gateways-own-client")
EVIDENCE_STATES = ("Verified", "Failed", "Unknown")


def run(root, *command):
    """Return the stripped output of a command, or None when it fails or is missing."""
    try:
        result = subprocess.run(command, cwd=root, capture_output=True, text=True, timeout=20, check=False)
    except (OSError, subprocess.TimeoutExpired):
        return None
    return result.stdout.strip() if result.returncode == 0 else None


def section(text, heading):
    """Return the body of a '## heading' section, or None."""
    match = re.search(r"^## " + re.escape(heading) + r"[ \t]*\n(.*?)(?=^## |\Z)", text, re.M | re.S)
    return match.group(1) if match else None


def table_rows(body):
    """Return the cells of each data row of the first Markdown table in body."""
    rows = []
    for line in body.splitlines():
        line = line.strip()
        if not line.startswith("|"):
            continue
        cells = [cell.strip() for cell in line.strip("|").split("|")]
        if all(re.fullmatch(r":?-+:?", cell) for cell in cells if cell):
            continue
        rows.append(cells)
    return rows[1:]  # without the header


def planning_audit(text):
    """PASS, FAIL, MISSING, or INCONSISTENT (the authoritative Overall line disagrees with the gates)."""
    body = section(text, "Planning Audit")
    if body is None:
        return "MISSING"
    overall = re.search(r"^Overall:\s*(PASS|FAIL)\s*$", body, re.M)
    rows = {row[0].strip("`"): row for row in table_rows(body) if len(row) >= 3}
    if overall is None or any(gate not in rows for gate in REQUIRED_GATES + FLAG_GATES):
        return "INCONSISTENT"
    failing = [gate for gate in REQUIRED_GATES if rows[gate][2] != "PASS"]
    if (overall.group(1) == "PASS") == bool(failing):
        return "INCONSISTENT"
    return overall.group(1)


def acceptance_criteria(text):
    body = section(text, "Acceptance Criteria") or ""
    return len(re.findall(r"^[*-] ", body, re.M))


def acceptance_evidence(text):
    """COMPLETE, INCOMPLETE, or MISSING, with the counts of what is not verified."""
    body = section(text, "Acceptance Evidence")
    if body is None:
        return {"status": "MISSING"}
    states = [row[-1] for row in table_rows(body)]
    unknown = sum(1 for state in states if state not in ("Verified", "Failed"))
    failed = states.count("Failed")
    missing_rows = max(0, acceptance_criteria(text) - len(states))
    complete = not unknown and not failed and not missing_rows
    return {"status": "COMPLETE" if complete else "INCOMPLETE", "unknown": unknown + missing_rows, "failed": failed}


def backlog_key(path):
    """Sort 011 < 011.1 < 011.1.2 < 012, and 013 < 013a < 013b."""
    return tuple((int(number), suffix) for number, suffix in re.findall(r"(\d+)([a-z]*)", path.name.split("-", 1)[0]))


def executable(path):
    """A delivery index and a deferred issue are never next (manage-issues, "Which issue is next?")."""
    heading = next((line for line in path.read_text(encoding="utf-8").splitlines() if line.startswith("# ")), "")
    return "Delivery Index" not in heading and "(Deferred)" not in heading


MILESTONE = re.compile(r"^\*\*Milestone:\*\*\s*(.+?)\s*$", re.M)
NEXT_IN_PLAN = re.compile(r"^\*\*Next issues?:\*\*(.*)$", re.M)


def milestone(path):
    """The milestone an issue's own Milestone line names, or None."""
    found = MILESTONE.search(path.read_text(encoding="utf-8"))
    return found.group(1).strip() if found else None


def next_backlog_issue(root):
    """The first issue of PLAN.md's "Next issues" still in the backlog, else the lowest executable OS-1 issue, else the
    lowest executable issue.

    Numbers never change (manage-issues), so the milestone of each issue and PLAN.md's "Next issue" line order the work.
    """
    backlog = [path for path in sorted(root.glob("doc/backlog/[0-9]*.md"), key=backlog_key) if executable(path)]
    if not backlog:
        return None
    plan = root / "PLAN.md"
    named = NEXT_IN_PLAN.search(plan.read_text(encoding="utf-8")) if plan.exists() else None
    by_slug = {path.name.split("-", 1)[1][:-3]: path for path in backlog}
    for slug in re.findall(r"`([a-z0-9-]+)`", named.group(1)) if named else []:
        if slug in by_slug:
            return str(by_slug[slug].relative_to(root))
    first_milestone = [path for path in backlog if milestone(path) == "OS-1"]
    return str((first_milestone or backlog)[0].relative_to(root))


def completed_changeset(root, number):
    matches = sorted(root.glob(f"doc/changesets/*/{number:03d}-*.md"))
    return matches[0] if matches else None


def backlog_changeset(root, number, offline):
    """Find the backlog changeset of GitHub issue number: its body names the path, or its title is the heading."""
    if offline:
        return None
    issue = run(root, "gh", "issue", "view", str(number), "--json", "title,body")
    if issue is None:
        return None
    issue = json.loads(issue)
    named = re.findall(r"doc/backlog/[0-9][0-9a-z.]*-[a-z0-9-]+\.md", issue.get("body") or "")
    if named and (root / named[-1]).is_file():
        return root / named[-1]
    for path in root.glob("doc/backlog/*.md"):
        if re.search(r"^# " + re.escape(issue.get("title", "")) + r"\s*$", path.read_text(encoding="utf-8"), re.M):
            return path
    return None


def current_issue(root, number, offline):
    path = completed_changeset(root, number)
    location = "changesets" if path else None
    if path is None:
        path = backlog_changeset(root, number, offline)
        location = "backlog" if path else None
    issue = {"number": number, "changeset": str(path.relative_to(root)) if path else None, "location": location}
    if path is None:
        return issue
    text = path.read_text(encoding="utf-8")
    audited = number >= FIRST_AUDITED_ISSUE
    issue["openTasks"] = len(re.findall(r"^\s*[*-] \[ \]", section(text, "Tasks") or "", re.M))
    issue["planningAudit"] = planning_audit(text) if audited else "NOT_REQUIRED"
    issue["acceptanceEvidence"] = acceptance_evidence(text) if audited else {"status": "NOT_REQUIRED"}
    return issue


def previous_merge(root):
    subject = run(root, "git", "log", "-1", "--merges", "--format=%s", "origin/master") or run(
        root, "git", "log", "-1", "--merges", "--format=%s", "main")
    match = re.search(r"/issue(\d+)\b", subject or "")
    if match is None:
        return {"issue": None, "completed": None}
    number = int(match.group(1))
    return {"issue": number, "completed": completed_changeset(root, number) is not None}


def recommend(branch, issue, merged, upcoming, offline):
    def advice(skill, reason):
        return {"skill": skill, "reason": reason}

    if merged["completed"] is False:
        return advice("manage-issues", f"complete GH-{merged['issue']}: it was merged, but its changeset is not in doc/changesets/")
    if branch in ("main", "master"):
        if upcoming is None:
            return advice(None, "the backlog is empty")
        return advice("create-pr-for-backlog-issue", f"{upcoming} is next")
    if issue is None:
        return advice(None, f"branch {branch} is not a workflow branch issue<N>")
    if issue["changeset"] is None:
        how = "run without --offline" if offline else "its GitHub issue names no backlog changeset and no heading matches its title"
        return advice("manage-issues", f"no changeset found for GH-{issue['number']}: {how}")
    audit = issue["planningAudit"]
    evidence = issue["acceptanceEvidence"]["status"]
    if issue["location"] == "backlog":
        if audit not in ("PASS", "NOT_REQUIRED"):
            return advice("implement-issue", f"planning audit is {audit}: run the gate of step 2 before any code")
        if issue["openTasks"]:
            return advice("implement-issue", f"{issue['openTasks']} task(s) open")
        if evidence not in ("COMPLETE", "NOT_REQUIRED"):
            return advice("implement-issue", f"acceptance evidence is {evidence}: record it (step 7)")
        return advice("manage-issues", f"complete GH-{issue['number']}")
    if evidence not in ("COMPLETE", "NOT_REQUIRED"):
        return advice("implement-issue", f"acceptance evidence is {evidence}: ./mvnw verify fails until it is complete")
    return advice("merge-current-pr", "the changeset is complete; run when the user asks to merge")


def main(argv):
    parser = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    parser.add_argument("--root", default=".", help="repository root (default: current directory)")
    parser.add_argument("--branch", help="branch to assume instead of the checked-out one")
    parser.add_argument("--offline", action="store_true", help="do not ask GitHub for the issue of the branch")
    options = parser.parse_args(argv)
    root = Path(options.root).resolve()
    branch = options.branch or run(root, "git", "rev-parse", "--abbrev-ref", "HEAD") or "unknown"
    status = run(root, "git", "status", "--porcelain")
    pom = root / "parent/pom.xml"
    version = re.search(r"<revision>([^<]+)</revision>", pom.read_text(encoding="utf-8")) if pom.is_file() else None
    number = re.fullmatch(r"issue(\d+)", branch)
    issue = current_issue(root, int(number.group(1)), options.offline) if number else None
    merged = previous_merge(root)
    upcoming = next_backlog_issue(root)
    pending = sum(1 for path in root.glob("doc/**/*.feature") if "@pending" in path.read_text(encoding="utf-8"))
    facts = {
        "revision": {
            "branch": branch,
            "commit": run(root, "git", "rev-parse", "--short", "HEAD"),
            "uncommittedChanges": len(status.splitlines()) if status else 0,
        },
        "version": version.group(1) if version else None,
        "issue": issue,
        "previousMerge": merged,
        "nextBacklogIssue": upcoming,
        "pendingFeatureFiles": pending,
    }
    facts["recommendation"] = recommend(branch, issue, merged, upcoming, options.offline)
    json.dump(facts, sys.stdout, indent=2)
    print()
    return 0


if __name__ == "__main__":
    sys.exit(main(sys.argv[1:]))
