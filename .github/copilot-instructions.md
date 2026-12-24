# HortFlow — Copilot Instructions

## Language and scope

- Write code, comments, tests, UI text, and documentation in **English**.
- Keep changes small and focused on the requested task.
- Preserve existing patterns; do not introduce new frameworks or abstractions without a clear need.

## Project layout

- **Backend:** Quarkus 3.40 / Java 25 in `src/main/java` and `src/test/java`.
- **Frontend:** Vue 3 / TypeScript / Vite in `src/main/webui`.
- **Integration:** Quinoa builds and serves the frontend with Quarkus.
- **Persistence:** Hibernate ORM with Panache, file-based H2, and Flyway.
- See `README.md` for setup, API examples, and project details.

## Backend conventions

- Keep REST resources under `com.github.jhaucke`; use constructor-free JAX-RS resources and Panache active-record entities where consistent with the current code.
- Expose JSON APIs below `/api`; validate request bodies with Bean Validation.
- Use transactions for writes and return appropriate HTTP status codes.
- Manage schema changes exclusively through versioned Flyway migrations in `src/main/resources/db/migration/`; never edit applied migrations.
- Keep the file-based H2 configuration for development and the in-memory H2 override for tests.

## Frontend conventions

- Use Vue 3 `<script setup lang="ts">`, typed API functions, and native `fetch` for HTTP calls.
- Keep components focused and styles scoped unless global design tokens are intended.
- Use relative `/api/...` URLs when running through Quarkus on port 8080.
- **Do not add an `/api` proxy to `vite.config.ts` for the shared Quinoa dev server.** Quinoa already uses that Vite server on port 5173; proxying back to port 8080 creates a request loop.
- Add or update Vitest tests for changed component behavior.

## Verification

Run the relevant checks after changes:

```bash
./mvnw test
```

```bash
cd src/main/webui
npm run type-check
npm run test:unit -- --run
npm run lint
```

For an end-to-end check, start `./mvnw quarkus:dev` and verify the UI and API at `http://localhost:8080`.
