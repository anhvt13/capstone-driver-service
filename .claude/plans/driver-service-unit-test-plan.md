# Implementation Plan: driver-service unit tests

## 1. Scope and classes

- Created new branch name: `feat/ut-impl-on-driver-service` to start work on this feature
- Tested: `com.driver.service.DriverService`.
- Not unit-tested (spec §1 and §2): `DriverController`, `GlobalExceptionHandler`, `SecurityConfig` (need Spring or MockMvc). `Driver`, `SliceDTO`, `ErrorResponse`, `CouldNotFoundException`, `DriverApplication` have no logic.

## 2. Test scenario matrix
Taken directly from the spec (§2), 20 tests in `src/test/java/com/driver/service/DriverServiceTest.java`, with `@Nested` groups `GetDrivers`, `GetDriverById`, `SaveDriver`, `DeleteDriver`.

| Group | IDs | Kinds |
|---|---|---|
| getDrivers | S-01..S-11 | positive (S-01..04, 08), boundary (05..07), edge (09, 10), exception (11) |
| getDriverById | S-12..S-14 | positive, negative, exception |
| saveDriver | S-15..S-18 | positive (15, 16), edge (17), exception (18) |
| deleteDriver | S-19, S-20 | positive, exception |

Expected defect failures: **S-09 (DEF-04), S-17 (DEF-05), S-20 (DEF-06)**. The other 17 are expected to pass. These are predictions from the earlier draft and are not claims until the new run.

## 3. Mocking strategy (spec §2)

- `@ExtendWith(MockitoExtension.class)`, `@Mock DriverRepository`, `@InjectMocks DriverService`. No Spring context, DB, Redis, AWS or network.
- Real `SliceImpl`. A mocked `Slice` only where `getNumber()` and `getSize()` must differ from the `Pageable`.
- Defect tests: `@Tag("defect")`, a `DEF-xx` reference, and lenient stubs on every path, so the failure is a clear assertion and not a `NullPointerException`. They assert desired behavior and are never pinned to pass.
- A private `driver(id, name, team)` helper with fixed values. No randomness, clocks or sleeps.

## 4. Dependencies and configuration

- No new test dependency (`spring-boot-starter-test` provides JUnit 5, Mockito, AssertJ).
- `pom.xml`: JaCoCo 0.8.16 (`prepare-agent`, then `report` in the `test` phase, no threshold). Already drafted.

## 5. Implementation sequence

| Step | Task                                                                                                     | Depends on |
|---|----------------------------------------------------------------------------------------------------------|---|
| T1 | Commit the `pom.xml` JaCoCo block                                                                        | none |
| T2 | Create the `DriverServiceTest` skeleton (mocks, helper, nested groups)                                   | T1 |
| T3 | `getDrivers` tests S-01..S-11                                                                            | T2 |
| T4 | S-12..S-20                                                                                               | T2 (parallel to T3) |
| T5 | Run the suite and the JaCoCo report                                                                      | T3, T4 |
| T6 | Write `reports/driver-service-unit-test-report.md` from the real output, with a proposed fix per failure | T5 |
| T7 | Commit and push to `feature/service-unit-test`                                                           | T6 |

I commit only after you approve.

## 6. Files

- Create: `src/test/java/com/driver/service/DriverServiceTest.java`, `specs/driver-service-unit-test-report.md`, `plans/driver-service-unit-test-plan.md`
- Modify: `pom.xml` (JaCoCo)
- Unchanged: `src/main/**` and `specs/driver-service-unit-test-spec.md`

## 7. Validation commands

```bash
./mvnw test -Dtest=DriverServiceTest -Dmaven.test.failure.ignore=true
./mvnw test -Dtest='DriverServiceTest$GetDrivers'
git diff --stat -- src/main specs/driver-service-unit-test-spec.md   # must be empty
# report: target/site/jacoco/index.html, jacoco.xml, jacoco.csv
```

## 8. Acceptance criteria

1. 20 tests execute, 0 skipped. Counts come from Surefire output.
2. Only S-09, S-17 and S-20 may fail, and each failure message names its DEF id.
3. JaCoCo report exists. `DriverService` target is 100% line and branch. Project-wide coverage is reported separately and will be low.
4. No DB, Redis, AWS or network use. No real credentials.
5. No diff in `src/main` or in the spec.
6. The report lists every test with its real status, the totals, coverage, the defect register with proposed fixes, and the remaining gaps.

## 9. Risks and assumptions

- Mockito/ByteBuddy and JaCoCo on JDK 26.0.1 worked in the earlier draft. A different JDK may not.
- The first build may download dependencies from Maven Central.
- A red `./mvnw test` is intentional and will fail any CI that runs it until the defects are fixed.
- Assumption: the spec in its current form (including C1) is the approved baseline.
