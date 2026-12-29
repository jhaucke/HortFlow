# HortFlow web UI

The Vue 3 and TypeScript frontend provides Employee administration at `/`. A Roster Coordinator can add, edit, and permanently delete Employees with first and last names and see the persistent Employee list ordered by last name, first name, and ID.

The page includes loading, empty, validation, and request-error feedback. Successful creation clears the form and inserts the new Employee into the displayed list without a reload. Edit populates the shared form; Save changes persists and reorders the Employee, while Cancel discards the edit. Failed saves preserve the list and form. Delete opens an Employee-specific confirmation; cancelling makes no request, while confirmed deletion removes the Employee immediately. Failed deletions show an error and preserve the list.

## Development

The recommended workflow is `./mvnw quarkus:dev` from the project root. Quinoa starts this Vite frontend and serves it with the Quarkus API at <http://localhost:8080>.

Install dependencies and run frontend checks from this directory:

```sh
npm install
npm run type-check
npm run test:unit -- --run
npm run lint
```

`npm run dev` starts Vite alone on port 5173 without the Quarkus API. Do not add an `/api` proxy to the shared Quinoa Vite configuration: Quinoa uses that same server, so proxying back to port 8080 would create a request loop.

## Project structure

- `src/services/employeeApi.ts`: typed HTTP access to `/api/employees`
- `src/views/HomeView.vue`: Employee create/edit/delete form and list
- `src/views/__tests__/HomeView.spec.ts`: component tests with the browser `fetch` boundary stubbed
- `src/App.vue` and `src/router/`: shared application shell
- `src/assets/`: global styles and design tokens
