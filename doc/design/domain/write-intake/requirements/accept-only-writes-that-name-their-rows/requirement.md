# Accept Only Writes That Name Their Rows

`req~accept-only-writes-that-name-their-rows~1`

A schema's owner must be able to set that the schema accepts only writes whose rows and values the write itself names.
Such a schema must refuse every other write before it is acknowledged, also inside a transaction with other writes,
while a schema without that setting keeps accepting set-based writes that are proven the same on every database. A
transaction over several schemas must follow the setting of each table it writes.

Status: proposed

Covers:
- `feat~write-intake~1`

Needs: scn
