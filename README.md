# rosterbill

Turns approved shifts into client invoices.

Staffing providers bill clients by the hour, and the hours are awkward: night shifts cross midnight,
night and overtime premiums overlap, and the same approval must never be billed twice. rosterbill is
two Spring Boot services that handle that path: one records and approves shifts, the other prices them
and builds monthly invoices.

Work in progress: see the open issues for the plan.
