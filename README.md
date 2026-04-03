# userServiceAuthorization

A Java 21 Spring Boot–based **user authentication and authorization service**. It exposes REST APIs for email/password sign‑up and login with JWTs, persists user sessions and roles in MySQL, and also acts as an OAuth2/OIDC Authorization Server with tokens and clients stored in the database.

----

## Features

- **User management**
  - Email/password sign‑up and login
  - Password hashing with BCrypt
  - User roles with a many‑to‑many `User`–`Role` mapping
- **JWT-based authentication**
  - JWT issuance on successful login
  - Token validation endpoint
  - Session persistence in a `session` table with expiry and status
- **OAuth2 / OIDC Authorization Server**
  - Spring Authorization Server configured with JPA-backed storage
  - Registered OAuth2 clients stored in the database
  - Authorization and consent data stored in the database
- **Database migrations**
  - MySQL schema managed by Flyway (`db/migration/*.sql`)
- **Ready for service discovery**
  - Eureka client dependency present for registering with a Eureka server (configuration commented out)

---

## Tech stack

- **Language**: Java 21
- **Framework**: Spring Boot 3.3.x
- **Modules / Starters**:
  - `spring-boot-starter-web`
  - `spring-boot-starter-data-jdbc`
  - `spring-boot-starter-data-jpa`
  - `spring-boot-starter-security`
  - `spring-boot-starter-oauth2-authorization-server`
- **Database**: MySQL (via `mysql-connector-j`)
- **Migrations**: Flyway (`flyway-core`, `flyway-mysql`)
- **JWT**: `io.jsonwebtoken:jjwt-*`
- **Other**: Lombok, Spring DevTools, Spring Cloud Netflix Eureka Client (optional)

---

## Project structure (high level)

```text
userService
├─ pom.xml
├─ src
│  ├─ main
│  │  ├─ java/org/example/userservice
│  │  │  ├─ UserServiceApplication.java        # Spring Boot main class
│  │  │  ├─ controllers/                       # REST controllers
│  │  │  │  └─ AuthController.java             # /auth APIs
│  │  │  ├─ services/                          # Business logic
│  │  │  │  └─ AuthService.java
│  │  │  ├─ repository/                        # JPA repositories (User, Session)
│  │  │  ├─ model/                             # Entities (User, Role, Session, enums)
│  │  │  ├─ dtos/                              # Request/response DTOs
│  │  │  ├─ exception/                         # Custom exceptions
│  │  │  ├─ configs/                           # Misc config (e.g., password encoder)
│  │  │  └─ security/                          # Spring Security + Authorization Server
│  │  │     ├─ SpringSecurityConfig.java
│  │  │     ├─ model/                          # OAuth2 JPA entities (Client, Authorization, Consent)
│  │  │     ├─ repositories/                   # OAuth2 JPA repositories
│  │  │     └─ Services/                       # JPA-backed OAuth2 services
│  │  └─ resources
│  │     ├─ application.properties             # DB, security, auth server config
│  │     └─ db/migration/
│  │        ├─ V1__init.sql                    # user, role, session schema
│  │        └─ V2__auth_server.sql             # auth server schema
│  └─ test/java/org/example/userservice
│     └─ UserServiceApplicationTests.java      # Basic tests + sample RegisteredClient
└─ HELP.md                                     # Spring Boot generated reference
```

---

## Getting started

### Prerequisites

- Java 21
- Maven 3.9+
- MySQL 8.x (or compatible)

### Database setup

1. Start a local MySQL instance.
2. Create a database:

   ```sql
   CREATE DATABASE userService;
   ```

3. Configure the datasource in `src/main/resources/application.properties`:

   ```properties
   spring.datasource.url=jdbc:mysql://localhost:3306/userService
   spring.datasource.username=<your-username>
   spring.datasource.password=<your-password>
   ```

   > **Note**: The sample properties in the repo include a hard-coded password. For any non-local usage, override these with environment variables or externalized configuration.

4. On application startup, Flyway will automatically run the SQL migrations in `db/migration` to create all required tables.

### Build

From the project root:

```bash
mvn clean package
```

### Run

Using Maven:

```bash
mvn spring-boot:run
```

Or using the built jar:

```bash
java -jar target/userService-0.0.1-SNAPSHOT.jar
```

By default the app starts on `http://localhost:8080`.

---

## REST API overview

All authentication-related endpoints are exposed under `/auth` via `AuthController`.

### Sign up

- **URL**: `POST /auth/sign_up`
- **Request body**:

  ```json
  {
    "email": "user@example.com",
    "password": "plain-text-password"
  }
  ```

- **Response**: `SignUpResponseDto`
  - `status`: `"SUCCESS"` or `"FAILURE"`
  - `message`: additional details (see implementation)

### Login

- **URL**: `POST /auth/login`
- **Request body**: same as sign-up.
- **Behavior**:
  - Verifies the user exists and the password matches (BCrypt).
  - Creates a `Session` entity with a JWT and expiry.
  - Returns `LoginResponseDto` with status and message.
  - Adds the JWT to the response headers as:

    ```text
    AUTH_TOKEN: <jwt>
    ```

### Validate token

- **URL**: `GET /auth/validate?token=<jwt>`
- **Behavior**:
  - Validates the JWT (signature and expiry).
  - Returns a boolean body (`true` if valid, `false` otherwise).

> **Note**: The exact DTO fields and messages are defined in the `dtos` package; refer to the code if you need their full structure.

---

## OAuth2 / OIDC Authorization Server

This project includes a full Spring Authorization Server setup backed by JPA entities:

- **Entities**:
  - `Client` – OAuth2 client configuration (client id/secret, grant types, redirect URIs, etc.)
  - `Authorization` – access/refresh/id tokens and related metadata
  - `AuthorizationConsent` – user consent records
- **Repositories / services**:
  - `JpaRegisteredClientRepository` (implements `RegisteredClientRepository`)
  - `JpaOAuth2AuthorizationService` (implements `OAuth2AuthorizationService`)
  - `JpaOAuth2AuthorizationConsentService` (implements `OAuth2AuthorizationConsentService`)

`SpringSecurityConfig` wires these into the Spring Security filter chains and configures:

- Authorization server endpoints (authorization, token, JWKs, OIDC discovery)
- Resource server JWT support
- A default security chain requiring authentication for other requests (with form login)

By default, a sample client `oidc-client` is configured via `application.properties` using the authorization code grant. You can also see an example of persisting a `RegisteredClient` programmatically in `UserServiceApplicationTests.storeARegisteredClientInDB`.

---

## Security configuration notes

There are two security-related configuration classes:

- `SecurityConfig` – a simple config that currently disables CSRF and permits all requests.
- `SpringSecurityConfig` – the main configuration that:
  - Defines the authorization server filter chain
  - Defines a default security filter chain requiring authentication for other endpoints
  - Configures an in-memory user (`user` / `password`) for form login

If you change or extend the security rules, ensure that:

- The order of these filter chains is intentional (see the `@Order` annotations).
- `/auth/**` endpoints are exposed or protected as per your requirements.

---

## Development and testing

- **Logging**:
  - `logging.level.org.springframework.security=trace` is enabled in `application.properties`, which produces very verbose logs. This is useful for debugging security flows but should be reduced in production.
- **Tests**:
  - `UserServiceApplicationTests` includes:
    - `contextLoads` – verifies the Spring context starts.
    - `storeARegisteredClientInDB` – demonstrates persisting a `RegisteredClient` with `JpaRegisteredClientRepository`.
  - There are currently no dedicated tests for the `/auth` endpoints or JWT/session behavior.

To add more tests, you can:

- Use `@SpringBootTest` for integration tests against the running context.
- Write controller tests using `@WebMvcTest` and/or `MockMvc`.

---

## Configuration & environment

- **Port**: configurable via `server.port` (default `8080`).
- **Datasource**: configured via `spring.datasource.*` properties.
- **Flyway**: enabled by presence of `flyway-core` and migration scripts; runs automatically on startup.
- **Eureka (optional)**:
  - `spring-cloud-starter-netflix-eureka-client` is included.
  - Corresponding properties in `application.properties` are commented out; to enable, set a valid `EUREKA_SERVER` environment variable and uncomment/adjust those properties.

---

## Known limitations / TODOs

- Secrets (DB password, JWT signing key) are currently hard-coded in the code/config; for real deployments, externalize them (environment variables, Vault, etc.).
- `SessionStatus` and role-based authorization are not fully leveraged yet; sessions are stored but not actively managed, and roles are not encoded into JWTs.
- OAuth2 clients are mostly configured via properties or programmatically; there are no admin APIs for managing clients at runtime.
- Test coverage is minimal and should be expanded for production use.

