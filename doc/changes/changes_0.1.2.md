# Domain-Driven Composer 0.1.2, released ????-??-??

## Summary

* `ddc-jdbc` reads a time with a time zone in the application's time zone, as PostgreSQL's driver does.

## Bug Fixes

* `ddc-jdbc` returned a `timetz` value in its own offset instead of the application's time zone.
