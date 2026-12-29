# HortFlow

HortFlow supports after-school care staff planning, including the people eligible to be scheduled and the rosters built from them.

## Language

**Employee**:
A person who can be assigned work in after-school care. An **Employee** may also be a **Roster Coordinator**.
_Avoid_: Staff member, user account

**Roster Coordinator**:
An **Employee** responsible for maintaining the **Employee** records used for staff planning and for creating rosters. This is a responsibility, not a separate kind of person or a currently implemented access-control role.
_Avoid_: Roster Creator, administrator

**Monthly Working-Time Target**:
The agreed number of hours per week for an **Employee** in a specific calendar month, identified by year and month. It is a planning input, not a record of hours actually worked, an availability statement, or a **Roster**.
_Avoid_: Monthly hours, monthly working hours, monthly roster, schedule

**Roster**:
The planned assignment of **Employees** to work. Roster creation and shift assignment are not part of the current Employee-administration use case.
_Avoid_: Schedule, shift plan
