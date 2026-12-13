# Refusal Statuses Follow One Rule

`req~refusal-statuses-follow-one-rule~1`

A caller must not be able to learn that a resource exists when it may not see it: such a resource must be answered
like a missing one. A resource the caller may see but not change must be refused as forbidden, and a method that the
resource's state does not allow must be refused as a conflict. A request the web server refuses before it reaches an
endpoint, such as one with too large a body or headers, must be answered in the same form as every other error,
without echoing the rejected input.

Status: proposed

Covers:
- `feat~domain-driven-composer~1`

Needs: scn

