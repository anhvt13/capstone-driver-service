# Driver-service Unit Test Report

Date: 2026-12-18. Branch: `feature/service-unit-test`. The first 20 tests and the three fixes were committed (`c2d6ce7`), pushed and opened as PR #27. The 3 cases added afterwards and this report update follow in a second commit on the same PR.

Specification: `.claude/specs/driver-service-unit-test-spec.md`. Plan: `.claude/plans/driver-service-unit-test-plan.md`.

## 1. Summary

| Executed | Passed | Failed | Errors | Skipped |
|---|---|---|---|---|
| 23 | 23 | 0 | 0 | 0 |

Latest run, after the fixes for DEF-04, DEF-05 and DEF-06 were approved and applied. It includes 3 cases added to raise branch coverage (B-01 to B-03). The run before the fixes had 17 passing and 3 failing (S-09, S-17, S-20).

Environment: JDK 26.0.1, Maven 3.9.15, Spring Boot 3.5.8, spring-data-jpa 3.5.6, JaCoCo 0.8.16.

## 2. Commands run

| Command | Result |
|---|---|
| `./mvnw clean test` | 23 run, 0 failed, BUILD SUCCESS, JaCoCo report generated |

## 3. Results by test case

Status is from `target/surefire-reports/TEST-com.driver.service.DriverServiceTest.xml` of the latest run. The XML's suite-level `tests` attribute reads 0 because the tests are in `@Nested` classes; it lists all 23 test cases, and the console total is 23.

| ID | Test method | Status |
|---|---|---|
| S-01 | `getDrivers_nullTeam_queriesAllDrivers` | PASS |
| S-02 | `getDrivers_teamGiven_queriesByTeam` | PASS |
| S-03 | `getDrivers_nullTeam_mapsSliceFieldsIntoDto` | PASS |
| S-04 | `getDrivers_teamGiven_mapsSliceFieldsIntoDto` | PASS |
| S-05 | `getDrivers_moreResultsAvailable_propagatesHasNext` | PASS |
| S-06 | `getDrivers_emptySlice_returnsEmptyContentWithoutNext` | PASS |
| S-07 | `getDrivers_laterPage_reportsRequestedPageAndSize` | PASS |
| S-08 | `getDrivers_multipleDrivers_preservesRepositoryOrder` | PASS |
| S-09 | `getDrivers_emptyTeam_isTreatedAsNoFilter` | PASS (was FAIL, DEF-04) |
| S-10 | `getDrivers_lowercaseTeam_passesTeamUnchanged` | PASS |
| S-11 | `getDrivers_repositoryThrows_propagatesSameException` | PASS |
| S-12 | `getDriverById_existingId_returnsDriver` | PASS |
| S-13 | `getDriverById_missingId_returnsEmpty` | PASS |
| S-14 | `getDriverById_repositoryThrows_propagatesSameException` | PASS |
| S-15 | `saveDriver_validDriver_savesAndFlushesSameInstance` | PASS |
| S-16 | `saveDriver_validDriver_returnsPersistedDriver` | PASS |
| S-17 | `saveDriver_nullNameAndTeam_isRejected` | PASS (was FAIL, DEF-05) |
| S-18 | `saveDriver_integrityViolation_propagatesSameException` | PASS |
| S-19 | `deleteDriver_existingId_deletesById` | PASS |
| S-20 | `deleteDriver_missingId_throwsCouldNotFound` | PASS (was FAIL, DEF-06) |

Added after the approved specification, as one parameterized test, `saveDriver_blankNameOrMissingTeam_isRejected`. Each case expects `IllegalArgumentException` and no call to `saveAndFlush`. The IDs B-01 to B-03 are used only in this report.

| ID | Name | Team | Status |
|---|---|---|---|
| B-01 | blank (spaces) | `Mercedes` | PASS |
| B-02 | `Liam Carter` | null | PASS |
| B-03 | `Liam Carter` | blank (spaces) | PASS |

## 4. Fixes applied

All three are in `DriverService`.

| Test | Defect | Before | Fix |
|---|---|---|---|
| S-09 | DEF-04 | Empty `team` was used as a filter | `team == null \|\| team.isBlank()` lists all drivers |
| S-17 | DEF-05 | A driver with null name and team was accepted | `saveDriver` throws `IllegalArgumentException` if name or team is null or blank |
| S-20 | DEF-06 | Deleting a missing id succeeded silently | `deleteDriver` checks `existsById` and throws `CouldNotFoundException` |

`GlobalExceptionHandler` does not map `IllegalArgumentException`. `POST /driver` should not reach it, because `@Valid` with `@NotBlank` rejects such a request first (code reading, not run).

`DELETE /driver/{id}` for a missing id should now return 404 instead of 204 (code reading, not run).

**Correction to the spec:** it says a missing id raised `EmptyResultDataAccessException`. In spring-data-jpa 3.5.6, `deleteById` is `findById(id).ifPresent(this::delete)` (checked with `javap`), so nothing was thrown.

## 5. Coverage

From `target/site/jacoco/jacoco.csv` of the latest run.

| Scope | Line | Branch | Method | Instruction |
|---|---|---|---|---|
| `DriverService` | 19/19 (100%) | 14/14 (100%) | 6/6 (100%) | 101/101 (100%) |
| Project | 21/56 (37.5%) | 14/14 (100%) | 7/24 (29.2%) | 105/254 (41.3%) |

B-01 to B-03 raised `DriverService` branch coverage from 11/14 (78.6%) to 14/14 (100%). Project branch coverage is also 100% only because all measured branches are in `DriverService`.

`DriverController`, `SecurityConfig`, `GlobalExceptionHandler` and `DriverApplication` are outside the unit test scope.

## 6. Defect register

| ID | Defect | Evidence | Proposed fix |
|---|---|---|---|
| DEF-01 | `drivers` cache key ignores `team`, so filtered and unfiltered lists can be served for each other | Code reading | Add `team` to the key, mapping null and blank to one value that cannot be a real team name |
| DEF-02 | `saveDriver` and `deleteDriver` do not evict the `drivers` list cache | Code reading | `@CacheEvict(value = "drivers", allEntries = true)` on save; `@Caching` with both evictions on delete |
| DEF-03 | A create request carrying an existing id overwrites that row | Code reading | Clear or reject `id` on create |
| DEF-04 | Empty or blank `team` is treated as a filter | S-09 failed (empty string only); now passes | Fixed, see section 4 |
| DEF-05 | The service does no validation | S-17 failed; now passes | Fixed, see section 4 |
| DEF-06 | Deleting a missing id succeeds silently (restated, see section 4) | S-20 failed; bytecode check | Fixed, see section 4 |
| DEF-07 | `deleteDriver` logs a misleading "Cache hit" message | Code reading | Reword |
| DEF-08 | `db-schema.sql` does not create `idx_driver_team` | Code reading | `CREATE INDEX IF NOT EXISTS idx_driver_team ON driver(team);` |

## 7. Remaining gaps and recommended integration tests

| Gap | Recommended test |
|---|---|
| Caching keys, TTL and eviction (DEF-01, DEF-02) | Spring context test with an in-memory cache manager |
| JPQL, merge behavior and column constraints (DEF-03) | `@DataJpaTest` against PostgreSQL |
| Request mapping, `@Valid`, status codes, 404 handling | `@WebMvcTest` for the controller and exception handler |
| `@PreAuthorize` and JWT security | `@WebMvcTest` with `spring-security-test` (a new dependency) |
| Spring Data REST endpoints that bypass the service | Integration test of which repository methods are exposed and who can call them |
| Blank (whitespace) `team` | Parameterize S-09 over `""` and `"   "`; proposed, not added |

## 8. Deviations and document conflicts

- The spec and plan say not to change production code. The three fixes were approved afterwards; the documents were not edited.
- DEF-06 evidence in the spec does not match the resolved library (section 4).
- Plan T6 names `reports/` for this report; plan section 6 still lists `specs/`.
- The plan names branch `feat/ut-impl-on-driver-service`; work stayed on `feature/service-unit-test`.
- B-01 to B-03 are not in the specification.
- The test class Javadoc and the `@Tag("defect")` comments still describe S-09, S-17 and S-20 as failing; all three now pass.
- Stale references: JaCoCo is spec section 6 (cited as 5), the defect register is section 5 (cited as 4), test cases are section 3 (cited as 2). Plan section 9 mentions a "C1" that the spec does not define.

## 9. Acceptance criteria (plan section 8)

| Criterion | Status |
|---|---|
| 20 tests execute, 0 skipped | Met (23 with B-01 to B-03) |
| Only S-09, S-17, S-20 may fail | Met (none fail after the fixes) |
| JaCoCo report exists; `DriverService` at 100% line and branch | Met: line 100%, branch 100% |
| No DB, Redis, AWS or network use by the tests; no real credentials | Met |
| No diff in `src/main` or the spec | **Superseded** for `src/main` by the approved fixes; the spec is unchanged |
| Report lists statuses, totals, coverage, defects and gaps | Met |

The test run prints JVM warnings from Lombok (`sun.misc.Unsafe`) and Mockito's ByteBuddy agent. They do not affect results today, but a later JDK may block dynamic agent loading.
