# HortFlow

HortFlow is a small full-stack application for after-school care staff planning. A Roster Coordinator can add, edit, and permanently delete Employees with first and last names through the Vue user interface and see them in a persistent list ordered by last name, first name, and ID. Employees are saved through a Quarkus REST API in an H2 database and remain available after a restart.

A separate **Working time** view maintains each Employee's Monthly Working-Time Targets. A target is the **agreed hours per week** for an Employee in a specific `YYYY-MM` calendar month. It is not a monthly total, actual hours worked, an availability statement, or a Roster. The same value applies to the whole month; HortFlow does not prorate it, vary it by week, or calculate a monthly total.

## Technology stack

- **Backend:** Java 25, Quarkus 3.40, Quarkus REST, Hibernate ORM with Panache, Bean Validation
- **Frontend:** Vue 3, TypeScript, Vite, Vue Router
- **Integration:** Quinoa builds and serves the frontend together with Quarkus
- **Persistence:** file-based H2 database with Flyway migrations
- **Tests:** JUnit 5, REST Assured, Vitest, Vue Test Utils

## Prerequisites

- Java 25
- Node.js as specified in `src/main/webui/package.json` (`^22.18.0 || >=24.12.0`)
- npm; install the frontend dependencies once by running `npm install` in `src/main/webui`

The Maven Wrapper is included in the project, so a separate Maven installation is not required.

## Running the application

From the project root:

```bash
./mvnw quarkus:dev
```

Quarkus also starts the Vite development server through Quinoa. The application is then available at <http://localhost:8080>.

Useful addresses in development mode:

| Address                                                        | Purpose                            |
| -------------------------------------------------------------- | ---------------------------------- |
| <http://localhost:8080>                                        | HortFlow user interface            |
| <http://localhost:8080/working-time>                           | Working time user interface        |
| <http://localhost:8080/api/employees>                          | Employees REST API                 |
| <http://localhost:8080/api/monthly-working-time-targets>       | Monthly Working-Time Targets API   |
| <http://localhost:8080/q/dev/>                                 | Quarkus Dev UI                     |
| <http://localhost:8080/q/swagger-ui/>                          | Swagger UI / OpenAPI               |
| <http://localhost:8080/q/health/live>                          | Liveness check                     |

To stop the application, enter `q` in the Quarkus terminal or press `Ctrl+C`.

The server timezone defaults to the JVM default timezone. To use a different IANA timezone for current-month calculation and past-month editing rules, set `hortflow.time-zone`, for example through the `HORTFLOW_TIME_ZONE` environment variable or in `src/main/resources/application.properties`:

```properties
hortflow.time-zone=Europe/Berlin
```

## Employee administration

The home page contains:

- the **HortFlow** heading,
- first-name and last-name fields and an **Add employee** button,
- an **Edit** action for every Employee, with **Save changes** and **Cancel** in the shared form,
- a **Delete** action for every Employee, with an Employee-specific confirmation,
- a list of all Employees ordered by last name, first name, then ID,
- loading, empty, validation, and request-error feedback.

When the page is opened or reloaded, the frontend calls `GET /api/employees`. Adding an Employee uses `POST /api/employees`, clears the form, and immediately inserts the Employee into the correct alphabetical position. Editing populates the same form; saving uses `PUT /api/employees/{id}`, updates and reorders the Employee immediately, and returns the form to add mode. Cancel discards the edit without changing the Employee. Failed saves preserve the displayed list and form.

Deletion requires explicit confirmation identifying the Employee. Cancelling sends no mutation. A confirmed deletion uses `DELETE /api/employees/{id}` and immediately removes the Employee from the displayed list; failures show an error and preserve the list. An Employee with any current or historical Monthly Working-Time Target cannot be deleted: the API returns **409 Conflict**, and the UI explains that the retained targets prevent deletion. Use [Working time](#working-time) to maintain current and future targets.

Both names are required, trimmed, and limited to 100 characters. Employees with identical names are allowed. Authentication and roster planning are not included in this slice.

## Working time

Open **Working time** through the navigation on either the Employee administration page or the Working time page. The view initially requests the current server-local month, then provides **Previous**, **Next**, and a native month input for selecting any valid past or future `YYYY-MM` month.

Every Employee appears in last-name, first-name, and ID order. **Not configured** means that no target exists for that Employee and month; a configured value of **0** is different and is displayed as `0`. For current and future months, enter weekly hours and use **Save** to create or replace only that Employee's target, or **Remove target** to delete it. Changes are not saved automatically. Past months are read-only and have no save or remove controls.

Unsaved edits prevent month navigation until they are saved or discarded with **Discard edits**. The view also provides loading, empty, validation, request-error, and success feedback. See [Monthly Working-Time Target API](#monthly-working-time-target-api) for the underlying requests and validation rules.

## REST API

### List Employees

```bash
curl http://localhost:8080/api/employees
```

The response is a JSON array sorted ascending by `lastName`, `firstName`, and `id`.

```json
[
  {
    "id": 1,
    "firstName": "Ada",
    "lastName": "Lovelace"
  }
]
```

### Add an Employee

```bash
curl -X POST http://localhost:8080/api/employees \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Ada","lastName":"Lovelace"}'
```

On success, the server responds with **201 Created**, a `Location` header containing `/api/employees/{id}`, and the created Employee. Both names are trimmed. Blank or missing names and names longer than 100 characters are rejected with **400 Bad Request**.

### Edit an Employee

```bash
curl -X PUT http://localhost:8080/api/employees/1 \
  -H 'Content-Type: application/json' \
  -d '{"firstName":"Grace","lastName":"Hopper"}'
```

On success, the server responds with **200 OK** and the updated Employee. Names are trimmed and validated using the creation rules. Invalid names return **400 Bad Request**, and an unknown Employee ID returns **404 Not Found**.

### Delete an Employee

```bash
curl -X DELETE http://localhost:8080/api/employees/1
```

On success, the server permanently removes the Employee and responds with **204 No Content**. An unknown Employee ID returns **404 Not Found**. If the Employee has any current or historical targets, deletion returns **409 Conflict** and leaves the Employee and all targets intact; remove every current/future target first. Historical targets cannot be removed through this API, so an Employee with retained history remains protected from deletion.

### Monthly Working-Time Target API

A Monthly Working-Time Target stores one Employee's agreed weekly hours for one calendar month. There is at most one target per Employee/month. Months are independent: setting, replacing, or removing a target never copies, carries over, or changes another month. Renaming an Employee leaves targets attached to that Employee's identity, and a new Employee starts with no targets.

**Not configured** (`weeklyHours: null`) means no target exists for that Employee/month. A configured zero (`weeklyHours: 0`) is a real target and is not the same as missing. Current and future months are editable. Past months are read-only: their targets remain available but cannot be replaced or removed. Targets are retained indefinitely, with no automatic archiving, expiry, or purge. Historical corrections are not part of the current feature; see [ADR 0001](docs/adr/0001-retain-monthly-working-time-target-history.md) for the retention and deletion trade-off.

Weekly hours must be a JSON number from **0 through 50 inclusive**, with **at most two decimal places**. Negative values, values above 50, excessive precision (including trailing zeros beyond two decimal places), and missing or non-numeric values are rejected. Months use strict **`YYYY-MM`** format with a year greater than `0000` and a month from `01` through `12`; malformed, impossible, and missing required months are rejected. There is no future-month horizon.

The current month is determined from the server-local date and the configured `hortflow.time-zone`, defaulting to the JVM default timezone when the setting is absent or blank. It does not use the browser timezone. Error responses use HTTP status codes; this API does not define a common error-response body.

#### Get the current or selected month

```bash
# Current server-local month (month omitted)
curl http://localhost:8080/api/monthly-working-time-targets

# Explicitly selected month
curl 'http://localhost:8080/api/monthly-working-time-targets?month=2027-01'
```

Both forms return **200 OK** with the selected `month`, a month-level `editable` flag (`false` for past months and `true` for current/future months), and every Employee ordered by last name, first name, then ID. Employees without a target are included.

```json
{
  "month": "2027-01",
  "editable": true,
  "employees": [
    {
      "id": 1,
      "firstName": "Ada",
      "lastName": "Lovelace",
      "weeklyHours": 37.5
    },
    {
      "id": 2,
      "firstName": "Grace",
      "lastName": "Hopper",
      "weeklyHours": null
    }
  ]
}
```

An invalid explicit `month` returns **400 Bad Request**.

#### Create or replace a target

```bash
curl -X PUT http://localhost:8080/api/employees/1/monthly-working-time-targets/2027-01 \
  -H 'Content-Type: application/json' \
  -d '{"weeklyHours":37.5}'
```

For a current or future month, `PUT` creates a missing target or replaces the existing target for that same Employee/month without creating revision history. Creation returns **201 Created**; replacement returns **200 OK**. Both return the saved target:

```json
{
  "employeeId": 1,
  "month": "2027-01",
  "weeklyHours": 37.5
}
```

Invalid weekly hours or months, a missing month, and attempts to modify a past month return **400 Bad Request**. An unknown Employee ID returns **404 Not Found**.

#### Remove a target

```bash
curl -X DELETE http://localhost:8080/api/employees/1/monthly-working-time-targets/2027-01
```

For a current or future month, `DELETE` removes that Employee/month target and returns **204 No Content**. Removing an already-missing target also returns **204 No Content**. It does not affect any other month. An unknown Employee ID returns **404 Not Found**; an invalid or missing month and attempts to remove a past target return **400 Bad Request**.

## Database and Flyway

The configuration is located in `src/main/resources/application.properties`:

- Development and production profiles: `jdbc:h2:file:./data/hortflow`
- Backend test profile: in-memory H2 (`jdbc:h2:mem:hortflow-test`)
- Packaged integration tests: explicitly overridden in-memory H2 (`jdbc:h2:mem:hortflow-it`)
- Flyway runs migrations at startup.
- Hibernate does not modify the schema itself; schema changes are managed through Flyway.

`V1__create_employee_table.sql` is the initial migration and creates the Employee table. `V2__create_monthly_working_time_target_table.sql` adds Monthly Working-Time Target persistence with a unique Employee/month constraint. Add new versioned migrations under `src/main/resources/db/migration/` for further schema changes; do not modify migrations that have already been applied or manually delete local H2 files.

The local database is stored under `data/` and excluded from commits through `.gitignore`. While Quarkus is running, the H2 file is exclusively locked. Stop the application before accessing it directly with an external H2 tool.

The current local credentials (`sa`/`sa`) are intended only for local development. Replace them with an externally managed, securely configured data source before production use.

## Tests and checks

Backend tests:

```bash
./mvnw test
```

Frontend checks:

```bash
cd src/main/webui
npm run type-check
npm run test:unit -- --run
npm run lint
```

The backend HTTP tests cover Employee creation, editing, and deletion, trimming, persistence, deterministic ordering, duplicate names, validation, and unknown IDs. Monthly Working-Time Target tests cover current/selected/past/future months, configured server timezones, creation and replacement, idempotent removal, validation boundaries and strict months, missing versus zero, ordering, independent months, historical retention, and Employee deletion protection. The frontend component tests cover Employee administration and the Working time workflow, including month navigation, explicit save/remove, read-only history, unsaved-edit protection, stale responses, validation, request failures, and loading/empty/error/success states. Packaged integration tests reuse the HTTP coverage with an explicitly isolated in-memory database.

Run the packaged integration tests explicitly with:

```bash
./mvnw verify -DskipITs=false
```

## Packaging and running

```bash
./mvnw package
java -jar target/quarkus-app/quarkus-run.jar
```

Quinoa includes the production build of the Vue frontend in the Quarkus application. To create a native build with Mandrel or GraalVM:

```bash
./mvnw package -Dnative
./target/hortflow-1.0.0-SNAPSHOT-runner
```

## Continuous Integration

The workflow in `.github/workflows/ci.yml` runs for pushes to `main` and pull requests targeting `main`. GitHub Actions does not use the development container; it provisions Java 25 and a compatible Node.js 24 release explicitly.

The workflow executes `./mvnw --batch-mode -DskipITs=true package`. The package step runs the backend unit tests; with `CI=true`, Quinoa also installs the frontend dependencies with `npm ci` and builds the production frontend. After packaging, the workflow runs the frontend type check, frontend unit tests, and read-only linters. Integration tests and Docker images are not part of this workflow.

After all checks pass, the complete `target/quarkus-app/` directory is stored as a GitHub Actions artifact for seven days. Download the artifact, extract its TAR.GZ archive, and start the application with Java 25:

```bash
java -jar quarkus-app/quarkus-run.jar
```

The JAR must remain together with the `app/`, `lib/`, and `quarkus/` directories; it is not a standalone fat JAR.

### Windows executable

Only a push to `main` triggers the additional `native-windows` job after the regular checks succeed. This job uses Mandrel 25 on `windows-2022`, builds a native x64 executable for broad CPU compatibility, and tests its health endpoint, Employees API, and frontend before uploading `hortflow-windows-x64.exe` as an artifact for seven days. Pull requests do not run this native build.

Download the artifact, extract it if necessary, and start `hortflow-windows-x64.exe` by double-clicking it or from a terminal. The executable is a console application that starts the HortFlow web server; open <http://localhost:8080> in a browser and press `Ctrl+C` in its console to stop it. Employees are stored in the file-based H2 database under `data/` relative to the executable's working directory.

The executable is not code-signed. Windows SmartScreen may therefore display a warning before it can be run.

## Project structure

```text
src/main/java/com/github/jhaucke/
├── Employee.java                               # JPA/Panache entity
├── EmployeeResource.java                       # REST endpoints /api/employees
├── MonthlyWorkingTimeTarget.java               # Target JPA/Panache entity
├── MonthlyWorkingTimeTargetResource.java       # Month-view GET endpoint
├── EmployeeMonthlyWorkingTimeTargetResource.java # Target PUT/DELETE endpoints
├── ClockProducer.java                          # Server-local current-month clock
└── MyLivenessCheck.java                        # Health liveness check

src/main/resources/
├── application.properties # Quarkus, Quinoa, H2, and Flyway configuration
└── db/migration/          # Versioned database schemas

src/main/webui/src/
├── App.vue                                 # SPA shell
├── router/                                 # Vue Router
├── services/employeeApi.ts                 # HTTP access to the Employees API
├── services/monthlyWorkingTimeTargetApi.ts # HTTP access to the Targets API
├── views/HomeView.vue                      # Employee create/edit/delete form and list
├── views/WorkingTimeView.vue               # Month-centric target maintenance
└── assets/                                 # Global styles and design tokens

src/test/java/com/github/jhaucke/
├── EmployeeResourceTest.java                 # Employee REST and persistence tests
├── EmployeeResourceIT.java                   # Packaged Employee integration tests
├── MonthlyWorkingTimeTargetResourceTest.java # Target REST and persistence tests
├── MonthlyWorkingTimeTargetResourceIT.java   # Packaged Target integration tests
├── MonthlyWorkingTimeTargetHistoryIT.java    # Packaged historical-retention tests
└── MonthlyWorkingTimeTargetTimeZoneTest.java # Configured-timezone HTTP test
```

## Developing the frontend without Quarkus

The recommended development workflow is `./mvnw quarkus:dev`, so that the frontend and API are available from the same origin on port 8080.

Running Vite alone with `npm run dev` in `src/main/webui` serves port 5173 but does not provide the Quarkus API. This requires a separate development proxy configuration. In the shared Quinoa configuration, do not configure a Vite `/api` proxy back to port 8080: Quinoa uses the same Vite server, which would create a request loop.

## Further documentation

- [Glossary](GLOSSARY.md)
- [ADR 0001: Retain Monthly Working-Time Target history](docs/adr/0001-retain-monthly-working-time-target-history.md)
- [Quarkus](https://quarkus.io/guides/)
- [Hibernate ORM with Panache](https://quarkus.io/guides/hibernate-orm-panache)
- [Flyway with Quarkus](https://quarkus.io/guides/flyway)
- [Quarkus REST](https://quarkus.io/guides/rest)
- [Quinoa](https://quarkiverse.github.io/quarkiverse-docs/quarkus-quinoa/dev/index.html)
- [Vue 3](https://vuejs.org/guide/introduction.html)
- [Vite](https://vite.dev/guide/)
