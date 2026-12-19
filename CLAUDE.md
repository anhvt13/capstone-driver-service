# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Overview

`driver-service` is a Spring Boot 3.5 (Java 26, Spring Cloud 2025.0) microservice in a larger "Capstone" system. It serves CRUD over a single `Driver` entity (PostgreSQL), caches reads in Redis/Valkey, authenticates callers with Cognito-issued JWTs, and only accepts **mutual-TLS** connections on port 8082. A BFF service sits in front of it; this service is not exposed through a load balancer.

## Commands

```bash
./mvnw clean package -DskipTests          # build jar (same as Dockerfile)
./mvnw test                               # run tests (no src/test exists yet)
./mvnw test -Dtest=ClassName#method       # run a single test
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
docker build -t driver-service .          # multi-stage build, eclipse-temurin:26
```

There is no `application.properties` — a profile **must** be selected (`local`, `docker`, `k8s`, `ecs`) or the app won't have datasource/SSL config.

### Required environment

- `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` — PostgreSQL
- `DRIVER_SERVER_KEYSTORE_PASSWORD`, `DRIVER_TRUSTSTORE_PASSWORD` — PKCS12 stores
- Keystore/truststore files `driver-service-keystore.p12` / `driver-service-truststore.p12`. Path differs per profile: `certs/driver/` relative (local), `../../certs/driver/` (docker), `/certs/driver/` (k8s, ecs).
- In containers, `entrypoint.sh` uses mounted cert files if present, otherwise decodes them from `DRIVER_KEYSTORE_BASE64` / `DRIVER_TRUSTSTORE_BASE64` (ECS injects these from Secrets Manager).

Because `server.ssl.client-auth=need`, any manual request (curl, health checks) needs a client certificate trusted by the truststore plus a Bearer JWT (except `/home` and `/actuator/health`).

## Profiles

| Profile | Redis | Eureka | Notes |
|---|---|---|---|
| `local` | `redis-cache` host | disabled | TRACE security logging, show-sql |
| `docker` | `redis-cache` host | **enabled** (`eureka-server:8761`, secure port) | TRACE security logging |
| `k8s` | `redis-cache`, SSL off | disabled | |
| `ecs` | AWS ElastiCache Valkey serverless, SSL on | disabled | ECS Service Connect replaces Eureka |

## Architecture

Standard layered layout under `com.driver`: `controller` → `service` → `repository` (Spring Data JPA) → `model`.

- **Security** (`configuration/SecurityConfig`): stateless OAuth2 resource server validating JWTs against the Cognito issuer in the properties. Write endpoints (`POST /driver`, `DELETE /driver/{id}`) additionally require the scope authority `SCOPE_default-m2m-resource-server-tpzpjc/read` via `@PreAuthorize`.
- **Caching** (`DriverService`, `@EnableCaching` on the app class): `drivers` cache for paged lists keyed on `page:size`, `driver` cache keyed on id, 10-minute TTL. Paging uses `Slice` (no count query) wrapped in a serializable `SliceDTO` so it can be stored in Redis. Note: the `drivers` cache key does not include `team`, and `saveDriver` does not evict anything — keep this in mind when touching cache behavior.
- **Spring Data REST** is on the classpath and `DriverRepository` is annotated `@RepositoryRestResource(path = "drivers")`, so repository endpoints are auto-exposed alongside the hand-written controller.
- **Errors**: `GlobalExceptionHandler` maps `CouldNotFoundException` to 404 with an `ErrorResponse` body.
- **Schema**: `db-schema.sql` / `seed-data.sql` in resources are not wired to `spring.sql.init`; apply them to the database manually.

## Deployment

`.github/workflows/ecs-driver-service-deployment.yml` runs on push to `main` (or manual dispatch) behind a `prod` environment approval: builds a **linux/arm64** image via QEMU/Buildx, pushes to ECR tagged with the commit SHA, renders the existing `driver-service-fargate-td` task definition with the new image, and deploys to `capstone-ecs-cluster` (ap-southeast-1).

ECS uses **blue/green deployment with Service Connect**. Because the service is HTTPS/mTLS-only, the default ECS test-traffic routing (plain HTTP with the `x-amzn-ecs-blue-green-test` header) does not work; instead a Lambda lifecycle hook health-checks the green revision directly via the task's private IP using mTLS. Changes to the TLS setup, port, or `/actuator/health` affect that hook.
