# Specification: driver-service unit tests

Status: **frozen, awaiting your review.** All source and test changes are stopped until you approve this plan (see §9 for the current working-tree state).

Branch: `feature/service-unit-test` (created from `feat-optimize` and pushed to `origin`).

## 1. Alignment Applied (your instructions)

| # | Instruction                                                                             | How this plan applies it |
|---|-----------------------------------------------------------------------------------------|---|
| 1 | Use JaCoCo for the coverage report. Changing `pom.xml` for it is allowed                | `jacoco-maven-plugin` 0.8.16 in `pom.xml` (§5). Build config only, not source code. |
| 2 | Keep only `DriverServiceTest.java`                                                      | One test file. The controller, exception-handler and validation test classes from rev 1 are removed. |
| 3 | Do not modify any source code. Report every test case and propose a fix on failed cases | `src/main/**` is read-only. Defects are listed in a defect register with proposed fixes (§4). A full per-test report is produced after the run (§6). |
| 4 | Tests must reflect actual behavior and never be auto-passed                             | Defect tests assert the **desired** behavior and are expected to **fail** against the current code. Nothing is stubbed or asserted just to turn a result green. |

## 2. Codebase Analysis (Phase 1)

| Item | Finding |
|---|---|
| Build tool | Maven (wrapper `./mvnw`) |
| Spring Boot / Cloud | 3.5.8 / 2025.0.1 |
| Java | 26 (`pom.xml`; local JDK 26.0.1) |
| Test dependencies | `spring-boot-starter-test` only (JUnit 5, Mockito, AssertJ). No new test dependency needed. |
| Existing tests | None (`src/test` does not exist) |
| Coverage tooling | None. JaCoCo to be added. |
| Class under test | `com.driver.service.DriverService` (54 lines) with `DriverRepository` as its only dependency |

`DriverService` behavior:

| Method | Logic |
|---|---|
| `getDrivers(team, pageable)` | `team == null` → `findAllAsSlice`. Otherwise → `findByTeamAsSlice`. Result is mapped into `SliceDTO(content, number, size, hasNext)`. `@Cacheable("drivers")`, key `page:size`. |
| `getDriverById(id)` | Returns `findById(id)`. `@Cacheable("driver")`. |
| `saveDriver(driver)` | Returns `saveAndFlush(driver)`. |
| `deleteDriver(id)` | Calls `deleteById(id)`. `@CacheEvict("driver")`. |

Out of scope for a unit test of this class (annotations are inert without a Spring context, and a mocked repository cannot reproduce real JPA behavior): actual caching, `@PreAuthorize`, JPQL, schema constraints. Related defects are still reported in §4.

## 3. Strategy (Phase 2)

- **Single file:** `src/test/java/com/driver/service/DriverServiceTest.java`
- **Framework:** JUnit 5, `@ExtendWith(MockitoExtension.class)`, AssertJ. `@Mock DriverRepository`, `@InjectMocks DriverService`. No Spring context, DB, Redis, AWS or network.
- **`Slice`:** build real `SliceImpl` instances (or mock `Slice` where I need to control `getNumber()` and `getSize()` independently).
- **Naming:** `method_condition_expectedResult`, grouped with `@Nested` classes per method for a readable report.
- **Data:** a private `driver(id, name, team)` helper with fixed values (for example "Liam Carter" / "Mercedes"). No randomness, clocks or sleeps.
- **Defect policy (decided):** where the code behaves incorrectly, the test asserts the **desired** behavior, carries `@Tag("defect")` and a `DEF-xx` reference to §4, and **fails** today. It is never written to pass against the current behavior. When the code is fixed, the same test turns green with no edit.
- **Stubbing rule for defect tests:** mocks are stubbed leniently on every path the code might take, so the failure is a clean assertion message and not a `NullPointerException` from an unstubbed mock.

### Test cases (20)

**`getDrivers`**

| ID | Scenario | Kind |
|---|---|---|
| S-01 | `team = null` → `findAllAsSlice(pageable)` called once, `findByTeamAsSlice` never called | Positive |
| S-02 | `team = "Mercedes"` → `findByTeamAsSlice("Mercedes", pageable)` called once, `findAllAsSlice` never called | Positive |
| S-03 | Null-team path maps `content`, `page`, `size`, `hasNext` from the slice into `SliceDTO` | Positive |
| S-04 | Team path maps the same four fields | Positive |
| S-05 | `hasNext = true` is propagated | Boundary |
| S-06 | Empty slice → empty content, `hasNext = false` | Boundary |
| S-07 | `PageRequest.of(3, 20)` → `SliceDTO.page = 3`, `size = 20` | Boundary |
| S-08 | Content order is preserved | Positive |
| S-09 | `team = ""` is treated as no filter: `findAllAsSlice` is called, `findByTeamAsSlice` is never called. **DEF-04** | Edge, **defect (expected FAIL)** |
| S-10 | `team = "mercedes"` is passed unchanged (no normalization) | Edge |
| S-11 | Repository exception propagates unchanged | Exception |

**`getDriverById`**

| ID | Scenario | Kind |
|---|---|---|
| S-12 | Found → returns the same `Optional.of(driver)`, `findById` called once | Positive |
| S-13 | Missing → `Optional.empty()`, no exception | Negative |
| S-14 | Repository exception propagates | Exception |

**`saveDriver`**

| ID | Scenario | Kind |
|---|---|---|
| S-15 | `saveAndFlush` called exactly once with the same instance, `save` never called | Positive |
| S-16 | Returns what the repository returned (generated id present) | Positive |
| S-17 | Driver with null name and team is rejected with an exception, and the repository is never called. **DEF-05** | Edge, **defect (expected FAIL)** |
| S-18 | `DataIntegrityViolationException` propagates | Exception |

**`deleteDriver`**

| ID | Scenario | Kind |
|---|---|---|
| S-19 | `deleteById(id)` called exactly once | Positive |
| S-20 | Deleting a missing id throws `CouldNotFoundException` (maps to 404). **DEF-06** | Exception, **defect (expected FAIL)** |

Excluded because they are meaningless with a mock: null-id tests (the exception comes from the real Spring Data implementation).

## 4. Execution Commands

```bash
./mvnw test                                                    # run the suite
./mvnw test -Dtest=DriverServiceTest                           # same class
./mvnw test -Dtest='DriverServiceTest$GetDrivers'              # one nested group
./mvnw test -Dmaven.test.failure.ignore=true                   # run despite expected defect failures; JaCoCo report runs in the test phase
# report: target/site/jacoco/index.html (also jacoco.xml / jacoco.csv)
```

## 5. Defect Register (reported, not fixed) with Proposed Fixes

Found by reading the code. DEF-01 to DEF-03 can't be shown by `DriverServiceTest` because they depend on Spring caching or real JPA, so they are reported here only. DEF-04 to DEF-06 are covered by tests S-09, S-17 and S-20, which are expected to fail until the code is fixed.

| ID | Defect | Where | Proposed fix |
|---|---|---|---|
| DEF-01 | `drivers` cache key is `pageNumber:pageSize` and ignores `team`. A filtered request can be served a cached unfiltered list (and the reverse) for the same page and size. | `DriverService.getDrivers` `@Cacheable` | Include `team` in the key: `key = "(#team ?: 'ALL') + ':' + #pageable.pageNumber + ':' + #pageable.pageSize"`. |
| DEF-02 | `saveDriver` and `deleteDriver` never evict the `drivers` list cache, and `deleteDriver` evicts only `driver::id`. Lists stay stale up to the 10-minute TTL. | `saveDriver`, `deleteDriver` | Add `@CacheEvict(value = "drivers", allEntries = true)` to `saveDriver`. On `deleteDriver`, use `@Caching(evict = {@CacheEvict("driver" key id), @CacheEvict("drivers" allEntries)})`. Optionally `@CachePut` the saved driver into `driver`. |
| DEF-03 | `saveAndFlush` with a non-null id performs `merge`: `POST /driver` carrying an existing id overwrites that row. | `saveDriver` / controller | Reject or clear `id` on create (`driver.setId(null)`, or a request DTO without `id`). |
| DEF-04 | Empty or blank `team` (`?team=`) is treated as a filter and returns nothing, rather than "no filter". | `getDrivers` | Replace `Objects.isNull(team)` with `team == null \|\| team.isBlank()`. |
| DEF-05 | `DriverService` does no validation. Only the controller's `@Valid` protects it, so any other caller can persist invalid drivers. | `saveDriver` | Add `@Validated` on the service plus `@Valid` on the parameter, or an explicit check that throws. Optionally add `@Size(max = 255)` to the entity, since the columns are `VARCHAR(255)`. |
| DEF-06 | Deleting a missing id surfaces a raw `EmptyResultDataAccessException`, and no handler maps it, so the API returns 500 instead of 404. | `deleteDriver`, `GlobalExceptionHandler` | In the service, check `existsById` and throw `CouldNotFoundException`. Or add an `@ExceptionHandler(EmptyResultDataAccessException.class)` returning 404. |
| DEF-07 | `deleteDriver` logs "Cache hit. Start removing from cache", which is misleading. | `deleteDriver` | Reword the log message. |
| DEF-08 | `db-schema.sql` does not create `idx_driver_team`, which the entity declares. | `db-schema.sql` | `CREATE INDEX IF NOT EXISTS idx_driver_team ON driver(team);` |

## 6. JaCoCo Setup (approved; the only non-test file change)

`pom.xml` `<build><plugins>`:

```xml
<plugin>
  <groupId>org.jacoco</groupId>
  <artifactId>jacoco-maven-plugin</artifactId>
  <version>0.8.16</version>
  <executions>
    <execution><id>prepare-agent</id><goals><goal>prepare-agent</goal></goals></execution>
    <execution><id>report</id><phase>test</phase><goals><goal>report</goal></goals></execution>
  </executions>
</plugin>
```

- No coverage threshold or build-failing rule.
- The version is pinned because Maven warns about a missing version without it. 0.8.16 reads Java 26 class files (verified in a run).
- Only `DriverService` is unit-tested, so project-wide coverage looks low. The report states `DriverService` coverage separately.
- Because the defect tests fail by design, `./mvnw test` ends in `BUILD FAILURE`. Use `-Dmaven.test.failure.ignore=true` to still produce the JaCoCo report.

## 7. Acceptance Criteria

1. `src/test/java/com/driver/service/DriverServiceTest.java`
2. The `pom.xml` JaCoCo addition (§5)
3. `specs/driver-service-unit-test-report.md` with:
 [.gitattributes](../../.gitattributes)  - every test case ID and name, with real pass, fail or skip status taken from the Surefire output
   - totals executed, passed, failed, skipped
   - JaCoCo coverage for `DriverService` (line, branch, method) and project-wide
   - the defect register, updated with what the run actually showed
   - remaining gaps and recommended integration tests

I will not claim any result that wasn't produced by an actual run.

## 8. Risks

1. First `./mvnw test` probably downloads Boot 3.5.8 dependencies from Maven Central, because they aren't in the local `~/.m2`. This is a build-time download only.
2. Mockito/ByteBuddy on Java 26 may warn or fail. I'll report it if so.
3. JaCoCo on Java 26 (see §5).

## 9. Decisions Recorded

| Question | Your decision |
|---|---|
| Should defect tests pass by pinning current behavior? | No. They assert desired behavior and fail. Nothing is auto-passed. |
| Is a `pom.xml` change for JaCoCo allowed? | Yes. |
| Test classes | `DriverServiceTest.java` only. |
| Source changes | None to `src/main`. Defects are reported with proposed fixes. |

