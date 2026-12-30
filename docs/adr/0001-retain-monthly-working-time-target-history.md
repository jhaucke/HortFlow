# Retain Monthly Working-Time Target history

Monthly Working-Time Targets are agreed weekly hours for an Employee in a specific calendar month. Previous months must remain available as planning history, so past targets are read-only and retained indefinitely. An Employee with any current or historical target cannot be deleted; Employees without targets remain deletable.

## Considered Options

- **Editable history:** Allow past targets to be changed or removed. This was rejected because it would silently rewrite the agreed planning values for months that have already passed. Historical corrections are a separate future requirement, not an implicit editing capability.
- **Cascade deletion:** Delete an Employee together with all targets. This was rejected because it would destroy retained monthly history. The deletion conflict makes that loss explicit and prevents it; removing current/future targets does not unlock deletion while historical targets remain.

## Consequences

History grows for as long as targets are retained; there is no automatic archiving, expiry, or purge. Current and future targets can still be replaced or removed, but those actions do not erase past months or bypass Employee deletion protection.
