# userServiceAuthorization

A Java 21 Spring Boot–based **user authentication and authorization service**. It exposes REST APIs for email/password sign‑up and login with JWTs, persists user sessions and roles in MySQL, acts as an OAuth2/OIDC Authorization Server with tokens and clients stored in the database, **registers with Eureka** for discovery by peers such as **productService** or an **API Gateway**, and **publishes sign-up events to Kafka** for a downstream **EmailService** (for example with **Mailtrap** for test inboxes).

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
- **Service discovery (Netflix Eureka)**
    - Registers with a Eureka server under the logical name `userService` (`spring.application.name`)
    - Other Eureka-registered services (for example **productService**) can discover and call this service by name instead of a hard-coded host/port
- **API Gateway**
    - When an **API Gateway** is registered with the same Eureka server, it can route traffic to `userService` (for example to verify gateway routing and load balancing against real auth endpoints)
- **Kafka (welcome email flow)**
    - Publishes JSON messages to the topic `user_signedIn` after successful sign-up (payload: `EmailDto`: `to`, `from`, `subject`, `body`)
    - A separate **EmailService** microservice (Kafka consumer) processes these messages and sends mail via **Mailtrap** for development/testing inbox delivery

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
- **Messaging**: Spring Kafka (`spring-kafka`) — `KafkaTemplate` producer
- **Other**: Lombok, Spring DevTools, Spring Cloud Netflix Eureka Client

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
│  │  │  ├─ dtos/                              # Request/response DTOs (incl. EmailDto for Kafka)
│  │  │  ├─ clients/                           # KafkaProducerClient (KafkaTemplate wrapper)
│  │  │  ├─ exception/                         # Custom exceptions
│  │  │  ├─ configs/                           # Misc config (e.g., password encoder)
│  │  │  └─ security/                          # Spring Security + Authorization Server
│  │  │     ├─ SpringSecurityConfig.java
│  │  │     ├─ model/                          # OAuth2 JPA entities (Client, Authorization, Consent)
│  │  │     ├─ repositories/                   # OAuth2 JPA repositories
│  │  │     └─ Services/                       # JPA-backed OAuth2 services
│  │  └─ resources
│  │     ├─ application.properties             # DB, Eureka, OAuth2 client, server port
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

## Service discovery (Netflix Eureka)
servicediscovery microservice repo link:
[Service Discovery (Eureka)](https://github.com/santhosh376/servicediscovery)

This service is a **Eureka client**: it registers on startup so other components in the same registry can resolve it by **`userService`** (from `spring.application.name`).

- **productService (separate repo / microservice)**  
  When **productService** is also registered with Eureka, it can call **userService** REST endpoints (for example auth or validation flows) using the logical service name and the port/instance information Eureka provides, instead of fixed URLs.

- **Configuration in this project**  
  Eureka is enabled in `application.properties` with:

    - `eureka.client.register-with-eureka=true`
    - `eureka.client.fetch-registry=true`
    - `eureka.client.service-url.defaultZone=${EUREKA_SERVER}`

  Set **`EUREKA_SERVER`** to your Eureka dashboard URL (for example `http://localhost:8761/eureka/`). **`SERVER_PORT`** is used for `server.port` so each instance can bind as expected when running alongside other services.

- **`eureka.instance.hostname`**  
  Defaults to `localhost` in properties; adjust for Docker or cloud deployments if peers must reach the instance on a different hostname.

---

## API Gateway integration
API Gateway microservice repo link:
[API Gateway](https://github.com/santhosh376/APIGateway)

If you run a **Spring Cloud Gateway** (or similar) application that is **also a Eureka client**, the gateway can:

- Discover **userService** from the registry
- Route requests (for example to `/auth/**`) through the gateway to validate path predicates, filters, and centralized entry

That pattern is useful to confirm the gateway is correctly registered, resolving downstream services, and forwarding to **userService** in the same Eureka environment as **productService**.

---

## Event-driven email (Kafka → EmailService → Mailtrap)
EmailService microservice repo link:
[Email Service](https://github.com/santhosh376/EmailService)

After a successful **`POST /auth/sign_up`**, `AuthService` builds an `EmailDto` and sends a **JSON string** to Kafka via `KafkaProducerClient`:

| Item | Value |
|------|--------|
| Topic | `user_signedIn` |
| Producer | This service (`KafkaProducerClient` → `KafkaTemplate.send`) |
| Consumer | **EmailService** (separate microservice you implement/configure) |
| SMTP / inbox | **Mailtrap** — capture and inspect messages without sending to real inboxes |

Mailtrap credentials and consumer group / deserialization settings live in **EmailService**, not in this repository. Ensure the **Kafka broker** is reachable and that **EmailService** subscribes to `user_signedIn` with a compatible JSON format for `EmailDto`.

Configure brokers if needed with standard Spring Boot properties, for example `spring.kafka.bootstrap-servers` (default is typically `localhost:9092` when unset).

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
    - Defines a default security filter chain that permits **`/auth/sign_up`**, **`/auth/login`**, **`/auth/validate`**, and **`/error`** without authentication (useful for API clients, **API Gateway**, and other services such as **productService** calling auth endpoints)
    - Configures an in-memory user (`user` / `password`) for form login

The codebase includes a comment that relaxing security for certain paths is **necessary for Eureka** to function in this setup; keep that in mind if you tighten rules for production.

If you change or extend the security rules, ensure that:

- The order of these filter chains is intentional (see the `@Order` annotations).
- `/auth/**` endpoints are exposed or protected as per your requirements.

---

## Development and testing

- **Logging**:
    - `logging.level.root=INFO` in `application.properties`. For deep security debugging you can temporarily set `logging.level.org.springframework.security=trace` (not enabled by default in the current file).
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
- **Eureka**:
    - Client dependency: `spring-cloud-starter-netflix-eureka-client`.
    - Registration is **on** in `application.properties`; you must provide **`EUREKA_SERVER`** (and typically **`SERVER_PORT`**) at runtime.
- **Kafka**:
    - Producer uses auto-configured `KafkaTemplate` from `spring-kafka`.
    - Set **`spring.kafka.bootstrap-servers`** if your broker is not the default.

---

## Known limitations / TODOs

- Secrets (DB password, JWT signing key) are currently hard-coded in the code/config; for real deployments, externalize them (environment variables, Vault, etc.).
- `SessionStatus` and role-based authorization are not fully leveraged yet; sessions are stored but not actively managed, and roles are not encoded into JWTs.
- OAuth2 clients are mostly configured via properties or programmatically; there are no admin APIs for managing clients at runtime.
- Test coverage is minimal and should be expanded for production use.

