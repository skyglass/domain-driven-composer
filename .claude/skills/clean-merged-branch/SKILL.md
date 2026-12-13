---
name: clean-merged-branch
description: Delete the one branch of a pull request, locally and on origin, after it was merged into origin/main. Use right after a merge, as the last part of merge-current-pr, or when the user asks to clean up the branch of a merged pull request. It deletes only that branch; it never cleans up other branches.
---

# Clean up the branch of a merged pull request

A merged branch has no further use and only clutters the list of branches. This skill deletes the **one** branch of the pull request
that was just merged. It never removes any other branch. A wider cleanup happens only when the user asks for it, and is not part of this
skill.

## Steps

1. **Identify the branch and its pull request:**

   ```shell
   gh pr view <PR> --json state,headRefName,headRefOid,baseRefName,mergedAt
   ```

2. **Check before deleting.** Stop and report if one of these fails:
   - The pull request's `state` is `MERGED`, and its `baseRefName` is `main`.
   - The branch is not `main`, and not the repository's default branch.
   - No open pull request uses the branch, also not as its base: `gh pr list --state open --head <branch>` and
     `gh pr list --state open --base <branch>` are empty.
   - The branch has nothing the pull request does not have. After `git fetch --prune origin`, its tip locally and on origin is the
     pull request's `headRefOid`, or is contained in `origin/main`
     (`git merge-base --is-ancestor <branch> origin/main`). A later commit means somebody kept working, so ask the user.

3. **Leave the branch and update `main`:** when the branch is checked out, first make sure that `git status --short` is empty; do not
   stash or discard anything to get there. Then:

   ```shell
   git switch main
   git pull --ff-only
   ```

4. **Delete it locally:** `git branch -d <branch>`. Use `-d`, which refuses unmerged work. `-D` is allowed only for a squash or rebase merge,
   when step 2 proved that the tip is the pull request's `headRefOid`.
5. **Delete it on origin:** `git push origin --delete <branch>`. When it is already gone, for example deleted by GitHub, that is
   not an error; run `git fetch --prune origin`.
6. **Report** the deleted branch, its last commit, which restores it (`git branch <branch> <sha>`), and that `main` is up to date. Do not
   close issues or touch anything else.

## Do not

- delete any branch but the one of the merged pull request;
- delete a branch of a pull request that was closed without a merge;
- force a deletion that a check above refused.

## Agents

* **Agents only with permission (maintainer, 2026-12-13):** never start a subagent or parallel agents on your own; ask the maintainer each time and start one only after an explicit yes. Do the work yourself otherwise.
