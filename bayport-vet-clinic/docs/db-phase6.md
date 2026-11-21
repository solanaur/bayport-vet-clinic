# Phase 6 — security cleanup

Passwords, roles, and grants were not changed. The audit in `docs/db-audit.md` section 7 still describes which columns login uses.

## What the code already does

- New passwords are BCrypt and written to both `users.password` and `users.password_hash`. Login reads `password` first in `CustomUserDetails`, and `password_hash` first in `BayportService`.
- Authorization uses `users.role`. `user_roles` is copied from that string.
- `users.totp_secret` is encrypted before save. Recovery codes are stored as hashes. `mfa_code.code` is BCrypt, and a legacy plaintext match still verifies.
- Request JPQL is parameterized. No password column was dropped and no hash was rewritten.

## What this phase added

`AuthCleanupScheduler` runs at 03:15. It deletes only:

- `auth_rate_events` older than the rate-limit window plus one hour
- `mfa_code` rows whose `expires_at` is more than one hour ago
- `login_lockouts` whose lock has ended more than one hour ago

Unexpired codes, events inside the rate window, and lockout rows that still hold a failure count (`locked_until_epoch = 0`) stay. Recovery codes are not touched.

## Not applied

A production user without `ALTER` would stop Flyway on startup. A user without `DELETE` on `audit_log` would break the activity-log screen. Those grants stay as they are.

Phases 4 and 5 did not add foreign keys, unique indexes, or check constraints. `db/checks/orphans.sql` has not been run on a database, so those counts are unknown. A unique index on appointments was not added.

## Smoke check

Log in, fail a password a few times, request an email code, and sign in with a current code. An old expired code should still be rejected. The cleanup does not run during that check unless the clock is 03:15.
