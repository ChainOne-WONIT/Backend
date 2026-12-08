# Employee review applications API

Both endpoints require an employee bearer token with the `REVIEWER` role.

## GET /api/v1/employees/review/applications

Optional query parameters: `status`, `from`, `to`, `companyName`, `page` (default
0), and `size` (default 20, maximum 100). Dates use `yyyy-MM-dd` and include
both boundary days. Omitting `status` searches all statuses, including
`REVIEWING`. Results are sorted by application creation time, then ID, newest
first.

`result` is a page object with `content`, `totalElements`, `page`, `size`, and
`totalPages`. Each `content` row has `limitApplicationId`,
`supplierCompanyName`, `buyerCompanyName`, `createdAt`, `defaultProbability`,
`gradeStatus`, `status`, `approvedAmount`, `endDate`, and `excludeReason`.
`defaultProbability` is a ratio (for example, `0.094` means 9.4%) taken from the
supplier's latest grade with `trigger_type = APPLICATION`. `gradeStatus` comes
from the supplier's AI risk score (`company.alert_code`, 0-100): `STABLE` below
40, `WATCH` from 40, `EXCLUDED` from 70. It is `null` before the first score.

`approvedAmount` and `endDate` are populated only for approved applications
with a linked credit limit. `excludeReason` is populated only for rejected
applications with a stored reason. The server does not return status totals;
clients counting all results must fetch every page.

## POST /api/v1/employees/review/applications/{id}/view

Body: `reasonCode` (required) and `detailReason` (optional, at most 200
characters). Allowed codes are `LIMIT_REVIEW`, `GUARANTEE_RESULT`, `FOLLOW_UP`,
and `CUSTOMER_INQUIRY`. Each successful view writes a `VIEW_EVALUATION` log with
the reason code, optional detail, application ID, and employee ID.

`result` contains the application and company names, creation time, status,
receiving `account`, consent count and latest agreement time, five eligibility
`checks`, the latest application `grade`, the linked basis `order`, `chainTier`,
`chainPath`, `systemResult`, `reviewResult`, and the latest successful approve
or reject `decision`. Where the source data is absent, the corresponding value
is `null` (or an empty array). In particular, the closure check is `null`
because there is no source column; grade `factors` is empty because individual
factor contributions are not stored. `grade.score` is the AI risk score and
`grade.gradeStatus` follows it; the thresholds `stableBelow` and `excludeFrom`
are 40 and 70 points. `defaultProbability` and `explanation` come from the
latest application grade and are `null` without one.

The basis order is the order linked by `limit_application.basis_order_id`.
Applications without this link return a null order and empty chain path.
