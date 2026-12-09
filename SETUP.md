> **歷史文件**：本檔是組員 C 早期 phase 2 補丁的說明，內容已過時。安裝與執行方式請看 `README.md` §17。

# StudySpace — member C backend phase 2 (implementation patch)

This is a technical implementation patch, not the official CRC Cards or Class Diagram. It supersedes the earlier SQLite Starter. Merge only `src/studyspace/{db,dao,controller,security}` and `tests/studyspace/db` into your existing repository. The only earlier starter file replaced is `db/Database.java`; the earlier DatabaseSmokeTest is unchanged. Do not replace Main.java, Swing UI, DemoBackend or `ui/port` files. Confirm statuses, method ownership and domain model with the team before formal delivery. No GitHub change has been made.

## Build (macOS/Linux, Java 17+)

From the repository root. Use the same fixed dependency versions as the first starter:

```bash
mkdir -p lib
curl -fL https://repo.maven.apache.org/maven2/org/xerial/sqlite-jdbc/3.50.3.0/sqlite-jdbc-3.50.3.0.jar -o lib/sqlite-jdbc-3.50.3.0.jar
curl -fL https://repo.maven.apache.org/maven2/org/slf4j/slf4j-api/1.7.36/slf4j-api-1.7.36.jar -o lib/slf4j-api-1.7.36.jar
curl -fL https://repo.maven.apache.org/maven2/org/slf4j/slf4j-nop/1.7.36/slf4j-nop-1.7.36.jar -o lib/slf4j-nop-1.7.36.jar
mkdir -p out
javac --release 17 -encoding UTF-8 -cp 'lib/*' -d out $(find src tests -name '*.java')
java -cp 'out:lib/*' studyspace.db.DatabaseSmokeTest
java -cp 'out:lib/*' studyspace.db.BackendSmokeTest
```

For Windows use `;` in the runtime classpath and use PowerShell `Get-ChildItem -Recurse` to collect Java files. The smoke tests use disposable databases. The phase-2 Java sources and test code were compiled with Java 17 target against the service signatures pasted in chat (not the complete GitHub checkout). PBKDF2 creation and verification passed in Java. The actual emitted SQL DDL and selected database integrity constraints were tested using Python SQLite. JDBC runtime integration tests could not be executed here because the Xerial JAR was unavailable and downloading it failed. Run both smoke tests on your machine; their PASS lines are expected outputs, not observed JDBC test results.

## Initialize and seed a separate test database

```bash
java -cp 'out:lib/*' studyspace.db.Database data/studyspace-test.db
java -cp 'out:lib/*' studyspace.db.TestAccounts --test-only data/studyspace-test.db
```

Only opt in to this seed on a disposable test database. Test logins are s001 / test123, s002 / test123, disabled s003 / test123, admin / admin123, matching the existing UI docs. Existing accounts are preserved. No demo full-room fixture is installed in the application database by default. The BackendSmokeTest constructs its own full-room fixture. Do not commit `.db` files, compiled output or real credentials. Check the repository .gitignore. Reference-data seed runs once; if upgrading an old starter database with manually renamed seats, back it up and review the initial seed manually before applying. No general schema migration framework is provided.

## Implementation scope

- 9 business tables: accounts, study_rooms, seats, time_slots, reservations, waitlist_entries, temporary_seat_holds, notifications, admin_action_records. A tenth internal table, app_metadata, marks the one-time reference seed.
- Independent numeric seat IDs with per-room unique display labels (`A-01` etc. provisional, aligned with demo); room counts currently report enabled seats.
- Foreign keys; partial unique indexes guard simultaneous active reservation for same seat/student/date/slot and one pending hold per entry; triggers guard overlap of reservation and hold on the same seat. Historical rows are retained. All update operations use one connection, with Xerial IMMEDIATE transaction mode, rollback on exceptions.
- AuthenticationController implements AuthService with salted PBKDF2-HMAC-SHA256 (600,000 iterations; new random salt), and rejects disabled accounts. `TestAccounts` is explicitly test-only. DAO types named Row are JDBC persistence records, not final domain entities.
- ReservationController implements the five ReservationService methods. It checks active student, 7-day window, future slot, valid free seat, active reservation count and overlapping reservation, then inserts reservation and cancels overlapping own waitlist atomically (C43). The existing UI must provide its prior reminder via hasActiveWaitlistAt. Student cancellation calls the release hook.
- WaitlistController implements the nine WaitlistService methods; registration checks room full, date/slot, account, active waitlist limit and overlaps. It reads notifications and history; cancellation calls release when needed. Queue position is computed from waiting entries ordered by registered_at then entry_id.
- The account DAO covers the shared Student/Admin account table; CatalogDao groups the three reference tables. Other DAOs correspond to the major transactional data types. Their methods only cover the included flows, not full CRUD. No complete AdminAction DAO or administrator workflows yet.
- No separate final domain entity Java classes are included yet: derive them from your reviewed CRC/Class Diagram; persistence row records are intentionally not a replacement for that work. ReservationController currently has no Check In method because the current ReservationService has no such method.

## Member D / E integration (required before replacing DemoBackend)

The `Lifecycle` interface is the proposed Java integration point. A real implementation must be supplied by D (or team agreed) for C26 expiry handling, release + eligible waitlist allocation, and accepting a hold. Pass the same Connection into all related DAO/SQL calls; do not independently commit/rollback/open a second writer. `processExpired` must process pending hold expiry, no-show, completed check-ins, ended waits and release/advancement before any query or operation that relies on active state. Invoke this hook also at startup after db.initialize (via Transactions.write), before showing login. `now()` itself is a pure clock read. The release hook must handle C12/C30 25-minute threshold, C42 invalidation, C56 after-start restriction, and notifications. In accept, confirm ownership, current pending hold, slot/seat availability, expiration, eligibility, and deadline rules. For valid conversion mark hold ACCEPTED before inserting the reservation because the SQL trigger prevents coexistence of an active reservation and a pending hold. Do it all in one transaction, including entry status and notification; use source_hold_id. If a failure is a deliberate C42 invalidation, return ActionResult.fail after making the required state changes so the transaction commits them; unexpected SQL errors must throw to roll back. Exact equality at slot start is still an unresolved team rule in README; do not decide silently. Implement check-in in coordination with the existing ReservationController and the new UI service contract.

Only the test contains a fake Lifecycle. It is not an acceptable production implementation. The patch does not wire Main or implement the demo menu, expiry, actual release/assignment, hold confirmation, admin functions, or check-in. UI still uses DemoBackend until the real integration is complete. This is a single-machine prototype, trusting the existing UI's logged-in student ID, not a security-hardened service with independent authenticated sessions. Do not expose it as a remote service. Review error handling and UI threading with E before integrating.

After D provides the real lifecycle, construct the three controller implementations with the same Database and Clock; pass them to LoginFrame in its actual constructor order (inspect your source). Do not guess the order. Use the test database first. All final UML and states require team approval.
