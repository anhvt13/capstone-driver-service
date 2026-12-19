---
name: unit-test-implementation
description: Implements unit tests for Spring Boot services from a test specification and implementation plan, using JUnit 5 and Mockito where compatible, then runs them and reports real results and JaCoCo coverage. Use when asked to write, implement or extend unit tests in a Spring Boot project, especially for service-layer business logic, or to execute an approved unit test plan.
argument-hint: "[spec-path] [plan-path]"
---

# Unit test implementation for Spring Boot

Arguments (optional): `$ARGUMENTS`, the specification path followed by the implementation plan path.

## Inputs

Find the specification and plan in this order:

1. The paths given as arguments or in the request.
2. For the driver-service unit testing task only:
   - Specification: `.claude/specs/driver-service-unit-test-spec.md`
   - Approved plan: `.claude/plans/driver-service-unit-test-plan.md`
3. Otherwise, search `specs/`, `plans/`, `.claude/specs/`, `.claude/plans/` and `docs/` for documents about the code under test. If more than one could apply, ask.

If there is no specification or plan, say so. Propose a short test scenario matrix and get approval before writing tests.

Never edit an approved specification or plan. If one is wrong, contradicts the other or no longer matches the code, report the mismatch. Ask before going on if it changes what would be tested or which files would change.

## Ground rules

- **Production code is read-only.** Never change it to make a test pass or to make code easier to test. Report the problem and propose a fix.
- **Build and configuration changes need authorization** from the plan or the user. This includes new test dependencies and coverage plugins.
- **Tests describe correct behavior.** Never weaken an assertion, stub around a defect, or disable or delete a failing test to get a green run.
- **Report only what actually ran.** Label predictions as predictions.
- **Stay in scope.** Create only the test files and reports the plan names.
- **Do not commit or push** unless the user asks.

The specification and plan decide *what* to test. This skill decides *how*. Where they are explicit, follow them.

## Procedure

### 1. Read the documents

Read both in full. Note the classes in scope and out of scope, the scenarios and their IDs, the expected failures, the files to create or change, the validation commands and the acceptance criteria.

### 2. Inspect the project

- Build tool and wrapper (`pom.xml`, `build.gradle`, `build.gradle.kts`), including parent and multi-module layout.
- Java, Spring Boot and Spring Cloud versions.
- Test libraries already resolved (JUnit 4 or 5, Mockito, AssertJ, Hamcrest, Testcontainers).
- Surefire, Failsafe or Gradle test configuration, tags and test profiles.
- Coverage tooling: is JaCoCo configured, in which phase or task, with which thresholds and exclusions?
- Existing tests: location, naming, assertion style, fixtures, grouping, mocking style.
- Project instructions such as `CLAUDE.md` and `README.md`.
- `git status`, so pre-existing changes are not mistaken for yours.

Follow existing conventions. If there are no tests, use `src/test/java` mirroring the production package, `<ClassName>Test`, and `method_condition_expectedResult` method names.

Use JUnit 5 and Mockito when the project's versions support them. If the project is on JUnit 4 or another framework, keep to it and tell the user; do not migrate unasked.

### 3. Analyze the production code

Before writing any test, read each class under test and everything it calls or returns. For every public method, write down:

- inputs, outputs and side effects
- each branch, early return and thrown exception
- dependencies called, with what arguments, how often and in what order where order matters
- annotations that change behavior at runtime (caching, transactions, validation, security, retry, async)

Annotations that need a Spring proxy do nothing in a plain unit test. List that behavior as untested here and recommend a slice or integration test for it. The same applies to queries, mappings and schema constraints.

If the code disagrees with the specification, do not pick one silently. Record it as a suspected defect.

### 4. Design the tests

Map every scenario in the plan to one test method. For each method under test, check these categories:

| Category | Examples |
|---|---|
| Success | normal input, each branch, return value and collaborator calls |
| Invalid input | null, empty, blank, malformed, unknown identifier |
| Boundary | zero, one, maximum, empty collection, first and last page, limits on either side |
| Exceptions | dependency failures, domain exceptions, translation or propagation |

Skip a category that does not apply, and say why. A test whose outcome is decided entirely by the mock is not worth writing. If you find a valuable scenario the plan lacks, propose it instead of adding it silently.

### 5. Write the tests

- Prefer isolated unit tests: `@ExtendWith(MockitoExtension.class)`, `@Mock` for dependencies, `@InjectMocks` or the constructor for the class under test.
- Do not start a Spring context (`@SpringBootTest`, `@DataJpaTest`, `@WebMvcTest`) for plain business logic. Use one only if the specification asks for behavior that needs it.
- Mock external dependencies: repositories, HTTP and messaging clients, caches, cloud SDKs. Use real instances for value objects and DTOs.
- No real database, network, credentials, clock, randomness or sleeps. Inject or fix time and IDs where the code allows it.
- Assert observable behavior: return values, exception type and message, and interactions that matter (`verify`, `never`, `ArgumentCaptor`). Avoid `verifyNoMoreInteractions` by habit.
- Keep strict stubbing. Use `lenient()` only with a stated reason.
- One behavior per test, arranged as given, when, then. Use `@ParameterizedTest` for the same behavior over many inputs, and `@Nested` to group by method if it fits the project.

**Tests that expose a defect:** follow the specification's policy. Without one, assert the correct behavior, let the test fail, tag it `@Tag("defect")` with a defect ID, and make sure the failure message is a clear assertion, not a setup error. If the correct behavior is unclear, ask.

### 6. Run the tests

Run the plan's validation commands. Otherwise:

| | Maven | Gradle |
|---|---|---|
| One class | `./mvnw test -Dtest=ClassNameTest` | `./gradlew test --tests '*ClassNameTest'` |
| All | `./mvnw test` | `./gradlew test` |

- Run the new tests first, then the whole suite to catch interference.
- Take counts and statuses from the output and the XML reports (`target/surefire-reports/`, `build/test-results/test/`). Check that the number executed matches the number written.
- Sort each failure into a test mistake (fix the test), a production defect (report it) or an environment problem (report the real error).
- Confirm each expected failure fails for the expected reason. Report an expected failure that passes, and any unexpected failure.
- If tests cannot run, say so with the output. Do not claim results.

### 7. Inspect coverage

If JaCoCo is configured, generate the report from this run: `./mvnw test` or `./mvnw verify` depending on where `report` is bound, or `./gradlew test jacocoTestReport`. When failures are expected, add `-Dmaven.test.failure.ignore=true` (Maven) or `--continue` (Gradle), and still report the failures.

If it is not configured, say coverage was not measured. Add it only if authorized.

Read the XML or CSV report (`target/site/jacoco/`, `build/reports/jacoco/`). Report line, branch and method coverage for the classes in scope, separately from the project-wide figures.

For each uncovered line or branch, decide:

- **Meaningful gap:** real behavior is untested. Name it and propose the test.
- **Belongs elsewhere:** needs a slice or integration test.
- **Not worth testing:** generated code, trivial accessors, bootstrap or configuration.

Do not write assertion-free or trivial tests to raise the number. Full coverage does not prove the behavior is correct.

### 8. Report

Write to the report file the plan names, otherwise reply in the conversation:

- commands run and build outcome
- totals executed, passed, failed and skipped
- each scenario ID, test name and actual status
- coverage, or why there is none
- defects: ID, location, evidence (failing test or code reading), proposed fix
- remaining gaps and recommended integration tests
- deviations from the specification or plan

## Validation checklist

Check each item against files and command output before reporting completion. State any that are not met.

- [ ] Specification and plan were read, and every planned scenario has a test or a stated reason for none
- [ ] Production classes and their dependencies were inspected before tests were written
- [ ] Project conventions and compatible test libraries were used
- [ ] No unnecessary Spring context, and no real external systems or credentials
- [ ] Success, invalid input, boundary and exception cases are covered where applicable
- [ ] Every test has meaningful assertions, with none disabled or weakened to pass
- [ ] `git diff` shows no production code changes, and the specification and plan are unchanged
- [ ] Build or configuration changes were authorized
- [ ] Tests were run, and reported counts match the test reports
- [ ] Failures are explained and classified
- [ ] Coverage was inspected when configured, and gaps are identified
- [ ] The plan's acceptance criteria were each checked
