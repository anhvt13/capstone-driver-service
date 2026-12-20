## Project Architecture Overview
### CI/CD Pipeline for ECS Deployment
***
#### Solution - GitHub Actions as CI/CD orchestration
- Using GitHub as a source code repository and GitHub Actions as CI/CD orchestration for applications deployed on Amazon ECS
![ECS CI/CD pipeline Diagram](images/Capstone-CI-CD-ECS-Deployment-Pipelines.jpg)

#### Solution - ECS Blue/Green Deployment Strategy
![ECS Blue/Green Strategy Diagram](images/Capstone-Blue-Green-Deployment.jpg)

- Decision made: 
   - The application deployment pipeline uses Amazon ECS Blue/Green Deployment to release new application versions while minimizing service disruption and reducing the risk when deploying changes directly to the production environment  
   - Blue/Green deployment maintains two application environments:
      - Blue Environment: The currently running production version that serves live traffic
      - Green Environment: The newly deployed application version that is provisioned and validated before receiving production traffic
- Alternative considered: Rolling deployment
   - TBD
- Advantages:
   - Reduced Deployment Downtime: The existing production environment continues serving requests while the new version is deployed and validated
   - Pre-Production Validation: The Green environment can be tested independently before receiving production traffic, allowing deployment health and application behavior to be verified
   - Rollback Capability: If the new version fails health checks or exhibits unexpected behavior, traffic can be redirected to the previous Blue environment, reducing recovery time
   - Deployment Isolation: The new application revision runs separately from the currently active production revision during deployment validation, reducing the risk of introducing an unverified version directly into production
- Disadvantages:
   - Higher Temporary Infrastructure Cost: Both Blue and Green environments may run simultaneously during deployment, increasing ECS task resource consumption and potentially associated infrastructure costs
   - Deployment Complexity: Requires additional configuration for deployment strategies, load balancer target groups, health checks, traffic routing, deployment lifecycle hook, and rollback handling
- Trade-off:
   - Safer release process, the ability to validate a new application revision before production traffic is switched, and a more controlled rollback mechanism
   - Introduces additional infrastructure consumption and deployment orchestration complexity compared with Rolling deployment

#### Technical Challenges
1. Driver-service
- By leverages native ECS Service Connect, service was placed in private network with NO dedicating target groups / load balancer
- With lambda lifecycle hook on green revision validation, default routes test traffic by "x-amzn-ecs-blue-green-test" header expecting HTTP protocol which is NOT compatible with service was designed HTTPs / mTLS protocol. [Document references](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/service-connect-blue-green.html)
- Solution: 
   - Built-in blue/green deployments with Service Connect strategy
   - Lambda lifecycle hook performs health check directly on the green revision by detected task's private IP and served the same HTTPS / mTLS procedure at transport layer
2. BFF-service
- Located in target groups with distributed traffic by the load balancer. [Document References](https://docs.aws.amazon.com/AmazonECS/latest/developerguide/alb-resources-for-blue-green.html)
- Solution:
   - Built-in blue/green deployment with load balancer strategy
   - Route test traffic to the green target group through ALB integration

***
## Claude Code in Development Phase
### Case study: building the driver-service unit tests
***
#### Workflow
`Brainstorm → Specification → Plan → Skill and agent for implementation → Report`

Developer approves the specification, the plan and any change to production code. Claude Code does the analysis, writing and test runs.

#### 1. Brainstorming
- Use case: `driver-service` had no tests (`src/test` did not exist) and no coverage tool
- Target: `DriverService`, which holds the business rules for listing, reading, saving and deleting drivers, with `DriverRepository` as its only dependency
- Questions settled before writing code:

| Question                    | Decision                                                                                                                     |
|-----------------------------|------------------------------------------------------------------------------------------------------------------------------|
| Which classes to test?      | `DriverService` only, in one test file. Controller, exception handler and validation tests from the first draft were removed |
| May production code change? | No. Defects are reported with a proposed fix                                                                                 |
| What if the code is wrong?  | The test asserts the correct behavior and fails. It is never written to pass against a defect                                |

#### 2. Why start with a specification and a plan
- They give a fixed scope that can be reviewed before any code is written
- Acceptance criteria make "done" checkable against real test output
- They stay in the repository, so a later can re-used from the same decisions

#### 3. Specification ([spec](.claude/specs/driver-service-unit-test-spec.md))
The specification defines **what** to test:
- Analysis of the build, versions, existing tests and the behavior of each method
- List of test cases: positive, negative, boundary, edge and exception
- A defect register from code reading
- What a unit test cannot cover: caching, `@PreAuthorize`, JPQL and schema constraints

#### 4. Plan ([plan](.claude/plans/driver-service-unit-test-plan.md))
The plan defines **how** to deliver it:
- Scope, mocking strategy and files to create or change
- Task sequence with dependencies
- Validation commands, acceptance criteria and risks

#### 5. Turning the process into a skill and an agent
- [Skill `unit-test-implementation`](.claude/skills/unit-test-implementation/SKILL.md): the repeatable procedure (read the documents, inspect the project, analyze the code, design, write, run, check coverage, report)
- Its ground rules: production code is read-only, never weaken an assertion, report only what actually ran
- [Agent `unit-test-engineer`](.claude/agents/unit-test-engineer.md): a role that uses the skill with a limited set of tools
- [`CLAUDE.md`](CLAUDE.md): project context that Claude Code loads in every session
- Why: the next service or class can follow the same stanard without explaining it again

#### 7. Access control: why both deny permissions and hooks
An agent that runs commands can read secrets or push code by mistake. Instructions in `CLAUDE.md` or a skill guide its behavior but do not enforce it.

|                | Deny permissions                                            | `PreToolUse` hook                                                             |
|----------------|-------------------------------------------------------------|-------------------------------------------------------------------------------|
| Where          | [`.claude/settings.json`](.claude/settings.json)            | [`.claude/hooks/block-execute.sh`](.claude/hooks/block-execute.sh)            |
| How it decides | Declared tool and path or command patterns                  | A script that inspects the command text                                       |
| Covers         | Any tool named in a rule, such as `Read` or `Bash`          | `Bash` only, as configured                                                    |
| Good at        | Simple, fixed rules that are easy to review                 | Conditional rules, such as a push to a protected branch, with a custom reason |
| Weak at        | Variations that the pattern does not match                  | Other tools, and commands written to avoid the pattern                        |

Access control secured:
![blocked access env file](images/blocked-access-env-file.png)
![blocked push to master](images/blocked-push-to-master.png)

Neither layer is enough alone, so we use both. Together they guard against accidents, but they are not a security boundary. Known gaps, from reading the script and not tested:
- `git -C . push`, `HEAD:refs/heads/main`, or a bare `git push` while on `main`
- Shell wildcards such as `cat .en*`
- GitHub MCP tools, which the hook does not check
- The hook needs `node`, and allows every command without it

Enforce critical rules on the server side too, with GitHub branch protection and the `prod` environment approval.

##### Benefits of combining the two
- **Enforced, not requested:** both are applied by Claude Code itself, so they do NOT depend on the model remembering an instruction
- **Shared and reviewable:** both live in the repository, so the team gets the same rules and changes show up in pull requests
- **Cost:** two places to maintain, and each new rule needs its own test

#### 8. Why this approach makes sense:
- Each part has one job: the specification says what, the plan says how this time, the skill says how every time, and the agent says who, with which tools
- Review happens before code is written, when a change of direction is cheap
- It paid off: the three failed tests helps to detect gaps from service handle logic
- The setup cost is spread over the next services that reuse the skill 
- The trade-off is real: the [report](reports/driver-service-unit-test-report.md) lists places where the documents and the code no longer match

**Controlling access**  
For this project, deny permissions plus a hook is a proportionate first step. Add a sandbox if the agent will run unattended or near real credentials.
