<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import {
  createEmployee,
  deleteEmployee,
  EmployeeRequestError,
  listEmployees,
  updateEmployee,
  type Employee,
} from '../services/employeeApi'

const employees = ref<Employee[]>([])
const deletedEmployeeIds = new Set<number>()
const firstName = ref('')
const lastName = ref('')
const editingEmployeeId = ref<number | null>(null)
const deletingEmployee = ref<Employee | null>(null)
const editSession = ref(0)
const isLoading = ref(true)
const isSaving = ref(false)
const isDeleting = ref(false)
const loadError = ref('')
const saveError = ref('')
const deletionError = ref('')

function requestEmployeeDeletion(employee: Employee): void {
  if (isDeleting.value) {
    return
  }
  deletingEmployee.value = employee
  deletionError.value = ''
}

function cancelDelete(): void {
  deletingEmployee.value = null
}

async function confirmDelete(): Promise<void> {
  const employee = deletingEmployee.value
  if (employee === null || isDeleting.value) {
    return
  }

  deletionError.value = ''
  isDeleting.value = true
  try {
    await deleteEmployee(employee.id)
    deletedEmployeeIds.add(employee.id)
    employees.value = employees.value.filter((existing) => existing.id !== employee.id)
    deletingEmployee.value = null
  } catch (error) {
    deletionError.value =
      error instanceof EmployeeRequestError && error.status === 409
        ? 'This employee cannot be deleted because retained monthly working-time targets prevent deletion.'
        : 'The employee could not be deleted.'
  } finally {
    isDeleting.value = false
  }
}

function editEmployee(employee: Employee): void {
  editingEmployeeId.value = employee.id
  editSession.value += 1
  firstName.value = employee.firstName
  lastName.value = employee.lastName
  saveError.value = ''
}

function cancelEdit(): void {
  editingEmployeeId.value = null
  editSession.value += 1
  firstName.value = ''
  lastName.value = ''
  saveError.value = ''
}

function compareNames(left: string, right: string): number {
  return left < right ? -1 : left > right ? 1 : 0
}

function compareEmployees(left: Employee, right: Employee): number {
  return (
    compareNames(left.lastName, right.lastName) ||
    compareNames(left.firstName, right.firstName) ||
    left.id - right.id
  )
}

function insertEmployee(employee: Employee): void {
  const insertionIndex = employees.value.findIndex(
    (existing) => compareEmployees(employee, existing) < 0,
  )
  if (insertionIndex === -1) {
    employees.value.push(employee)
  } else {
    employees.value.splice(insertionIndex, 0, employee)
  }
}

function replaceEmployee(employee: Employee): void {
  if (deletedEmployeeIds.has(employee.id)) {
    return
  }
  const existingIndex = employees.value.findIndex((existing) => existing.id === employee.id)
  if (existingIndex !== -1) {
    employees.value.splice(existingIndex, 1)
  }
  insertEmployee(employee)
}

async function loadEmployees(): Promise<void> {
  isLoading.value = true
  loadError.value = ''

  try {
    const loadedEmployees = await listEmployees()
    const displayedEmployees = new Map(
      employees.value.map((employee) => [employee.id, employee]),
    )
    employees.value = loadedEmployees.filter((employee) => !deletedEmployeeIds.has(employee.id))
    for (const employee of displayedEmployees.values()) {
      replaceEmployee(employee)
    }
  } catch {
    loadError.value = 'The employees could not be loaded.'
  } finally {
    isLoading.value = false
  }
}

async function saveEmployee(): Promise<void> {
  const trimmedFirstName = firstName.value.trim()
  const trimmedLastName = lastName.value.trim()

  if (isSaving.value) {
    return
  }

  saveError.value = ''
  if (!trimmedFirstName || !trimmedLastName) {
    saveError.value = 'First and last name are required.'
    return
  }
  if (trimmedFirstName.length > 100 || trimmedLastName.length > 100) {
    saveError.value = 'First and last name must be at most 100 characters.'
    return
  }

  isSaving.value = true
  const savingSession = editSession.value
  const savingEmployeeId = editingEmployeeId.value

  try {
    const name = { firstName: trimmedFirstName, lastName: trimmedLastName }
    const employee =
      savingEmployeeId === null
        ? await createEmployee(name)
        : await updateEmployee(savingEmployeeId, name)
    replaceEmployee(employee)
    if (editSession.value === savingSession) {
      editingEmployeeId.value = null
      firstName.value = ''
      lastName.value = ''
    }
  } catch {
    if (editSession.value === savingSession) {
      saveError.value = 'The employee could not be saved.'
    }
  } finally {
    isSaving.value = false
  }
}

onMounted(loadEmployees)
</script>

<template>
  <main class="home">
    <section class="hero" aria-labelledby="page-title">
      <p class="eyebrow">Employee administration</p>
      <h1 id="page-title">HortFlow</h1>
      <p class="intro">Maintain the people available for after-school care roster planning.</p>
      <nav aria-label="Main navigation">
        <RouterLink to="/" class="employee-administration-link">Employee administration</RouterLink>
        <RouterLink to="/working-time" class="working-time-link">Working time</RouterLink>
      </nav>
    </section>

    <section class="employee-form" aria-labelledby="employee-form-title">
      <h2 id="employee-form-title">
        {{ editingEmployeeId === null ? 'Add an employee' : 'Edit employee' }}
      </h2>
      <form novalidate @submit.prevent="saveEmployee">
        <div class="name-field">
          <label for="first-name">First name</label>
          <input
            id="first-name"
            v-model="firstName"
            type="text"
            autocomplete="given-name"
            required
          />
        </div>
        <div class="name-field">
          <label for="last-name">Last name</label>
          <input
            id="last-name"
            v-model="lastName"
            type="text"
            autocomplete="family-name"
            required
          />
        </div>
        <button type="submit" :disabled="isSaving">
          {{
            isSaving
              ? editingEmployeeId === null
                ? 'Adding …'
                : 'Saving …'
              : editingEmployeeId === null
                ? 'Add employee'
                : 'Save changes'
          }}
        </button>
        <button
          v-if="editingEmployeeId !== null"
          type="button"
          class="cancel-edit"
          :disabled="isSaving"
          @click="cancelEdit"
        >
          Cancel
        </button>
      </form>
    </section>

    <p v-if="loadError" class="error" role="alert">{{ loadError }}</p>
    <p v-if="saveError" class="error" role="alert">{{ saveError }}</p>
    <p v-if="deletionError" class="error" role="alert">{{ deletionError }}</p>

    <section class="employees" aria-labelledby="employees-title" aria-live="polite">
      <div class="employees-heading">
        <h2 id="employees-title">Employees</h2>
        <span v-if="!isLoading" class="count">{{ employees.length }}</span>
      </div>

      <p v-if="isLoading && employees.length === 0" class="empty-state">
        Loading employees …
      </p>
      <p
        v-else-if="employees.length === 0 && !loadError && !saveError && !deletionError"
        class="empty-state"
      >
        No employees added yet.
      </p>

      <ul v-if="employees.length > 0" class="employee-list">
        <li
          v-for="employee in employees"
          :key="employee.id"
          class="employee-card"
          :data-employee-id="employee.id"
        >
          <span class="employee-name">{{ employee.firstName }} {{ employee.lastName }}</span>
          <div class="employee-actions">
            <button type="button" class="edit-employee" @click="editEmployee(employee)">
              Edit
            </button>
            <button
              type="button"
              class="delete-employee"
              @click="requestEmployeeDeletion(employee)"
            >
              Delete
            </button>
          </div>
          <div
            v-if="deletingEmployee?.id === employee.id"
            class="delete-confirmation"
            role="alertdialog"
            :aria-label="`Confirm deletion of employee ${employee.id}`"
          >
            <p>
              Permanently delete {{ employee.firstName }} {{ employee.lastName }} (Employee
              ID: {{ employee.id }})?
            </p>
            <button
              type="button"
              class="confirm-delete"
              :disabled="isDeleting"
              @click="confirmDelete"
            >
              {{ isDeleting ? 'Deleting …' : 'Delete employee' }}
            </button>
            <button type="button" class="cancel-delete" :disabled="isDeleting" @click="cancelDelete">
              Cancel
            </button>
          </div>
        </li>
      </ul>
    </section>
  </main>
</template>

<style scoped>
.home {
  width: 100%;
  max-width: 760px;
  margin: 0 auto;
}

.hero {
  margin-bottom: 2rem;
}

.eyebrow {
  margin-bottom: 0.35rem;
  color: var(--color-accent);
  font-size: 0.75rem;
  font-weight: 700;
  letter-spacing: 0.12em;
  text-transform: uppercase;
}

h1 {
  color: var(--color-heading);
  font-size: clamp(2.5rem, 8vw, 4rem);
  line-height: 1.05;
  letter-spacing: -0.04em;
}

.intro {
  max-width: 580px;
  margin-top: 0.85rem;
  color: var(--color-text-muted);
  font-size: 1.05rem;
}

nav {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  margin-top: 1.25rem;
}

nav a {
  padding: 0.65rem 1rem;
  border-radius: 10px;
  color: var(--color-accent);
  background: var(--color-accent-soft);
  font-weight: 700;
  text-decoration: none;
}

nav a.router-link-active {
  color: var(--color-button-text);
  background: var(--color-accent);
}

.employee-form,
.employees {
  padding: 1.5rem;
  border: 1px solid var(--color-border);
  border-radius: 16px;
  background: var(--color-background-soft);
  box-shadow: 0 8px 30px var(--color-shadow);
}

.employees {
  margin-top: 1.25rem;
}

h2 {
  color: var(--color-heading);
  font-size: 1rem;
  font-weight: 700;
}

form {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr)) auto auto;
  align-items: end;
  gap: 0.75rem;
  margin-top: 1rem;
}

.name-field {
  display: grid;
  gap: 0.35rem;
}

label {
  color: var(--color-heading);
  font-size: 0.85rem;
  font-weight: 700;
}

input {
  width: 100%;
  min-width: 0;
  padding: 0.8rem 1rem;
  border: 1px solid var(--color-border);
  border-radius: 10px;
  outline: none;
  color: var(--color-text);
  background: var(--color-background);
  font: inherit;
  transition: border-color 0.2s, box-shadow 0.2s;
}

input:focus {
  border-color: var(--color-accent);
  box-shadow: 0 0 0 3px var(--color-accent-soft);
}

button {
  padding: 0.8rem 1.2rem;
  border: 0;
  border-radius: 10px;
  color: var(--color-button-text);
  background: var(--color-accent);
  font: inherit;
  font-weight: 700;
  cursor: pointer;
  transition: background-color 0.2s, opacity 0.2s;
}

button:hover:not(:disabled) {
  background: var(--color-accent-hover);
}

button:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.error {
  margin-top: 1rem;
  color: var(--color-error);
}

.employees-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
}

.count {
  min-width: 1.75rem;
  padding: 0.15rem 0.5rem;
  border-radius: 999px;
  color: var(--color-accent);
  background: var(--color-accent-soft);
  font-size: 0.8rem;
  font-weight: 700;
  text-align: center;
}

.empty-state {
  margin-top: 1.25rem;
  color: var(--color-text-muted);
}

.employee-list {
  display: grid;
  gap: 0.75rem;
  margin-top: 1.25rem;
  padding: 0;
  list-style: none;
}

.employee-card {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: space-between;
  gap: 1rem;
  padding: 1rem;
  border: 1px solid var(--color-border);
  border-radius: 12px;
  background: var(--color-background);
}

.employee-actions,
.delete-confirmation {
  display: flex;
  align-items: center;
  gap: 0.75rem;
}

.delete-confirmation {
  flex-basis: 100%;
  flex-wrap: wrap;
  padding-top: 1rem;
  border-top: 1px solid var(--color-border);
}

.delete-confirmation p {
  flex: 1 1 260px;
}

.cancel-edit,
.cancel-delete {
  color: var(--color-accent);
  background: var(--color-accent-soft);
}

.delete-employee,
.confirm-delete {
  color: var(--color-button-text);
  background: var(--color-error);
}

@media (max-width: 650px) {
  form {
    grid-template-columns: 1fr;
  }

  button {
    width: 100%;
  }

  .employee-actions,
  .delete-confirmation {
    align-items: stretch;
    flex-direction: column;
    width: 100%;
  }
}
</style>

