<!-- Kept current by the maintain-security-considerations skill; issue write-the-threat-model completes it. -->
# New Dependencies and Services

Assessment pending: `write-the-threat-model` writes this area's threats and mitigations.

Every dependency is scanned by Grype before a merge, failing on high severity (`.grype.yaml`).

## Applicable Questions

* What does a new dependency or service reach, and who maintains it?
* Is it scanned, and how is a vulnerability in it fixed?
