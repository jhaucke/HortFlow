<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { createEmployee, listEmployees, type Employee } from '../services/employeeApi'

const employees = ref<Employee[]>([])
const firstName = ref('')
const lastName = ref('')
const isLoading = ref(true)
const isSaving = ref(false)
const errorMessage = ref('')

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
  if (employees.value.some((existing) => existing.id === employee.id)) {
    return
  }

  const insertionIndex = employees.value.findIndex(
    (existing) => compareEmployees(employee, existing) < 0,
  )
  if (insertionIndex === -1) {
    employees.value.push(employee)
  } else {
    employees.value.splice(insertionIndex, 0, employee)
  }
}

async function loadEmployees(): Promise<void> {
  isLoading.value = true
  errorMessage.value = ''

  try {
    const loadedEmployees = await listEmployees()
    const displayedEmployees = employees.value
    employees.value = [...loadedEmployees]
    for (const employee of displayedEmployees) {
      insertEmployee(employee)
    }
  } catch {
    errorMessage.value = 'The employees could not be loaded.'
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

  errorMessage.value = ''
  if (!trimmedFirstName || !trimmedLastName) {
    errorMessage.value = 'First and last name are required.'
    return
  }
  if (trimmedFirstName.length > 100 || trimmedLastName.length > 100) {
    errorMessage.value = 'First and last name must be at most 100 characters.'
    return
  }

  isSaving.value = true

  try {
    const employee = await createEmployee({
      firstName: trimmedFirstName,
      lastName: trimmedLastName,
    })
    insertEmployee(employee)
    firstName.value = ''
    lastName.value = ''
  } catch {
    errorMessage.value = 'The employee could not be saved.'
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
    </section>

    <section class="employee-form" aria-labelledby="new-employee-title">
      <h2 id="new-employee-title">Add an employee</h2>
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
          {{ isSaving ? 'Adding …' : 'Add employee' }}
        </button>
      </form>
    </section>

    <p v-if="errorMessage" class="error" role="alert">{{ errorMessage }}</p>

    <section class="employees" aria-labelledby="employees-title" aria-live="polite">
      <div class="employees-heading">
        <h2 id="employees-title">Employees</h2>
        <span v-if="!isLoading" class="count">{{ employees.length }}</span>
      </div>

      <p v-if="isLoading && employees.length === 0" class="empty-state">
        Loading employees …
      </p>
      <p v-else-if="employees.length === 0 && !errorMessage" class="empty-state">
        No employees added yet.
      </p>

      <ul v-if="employees.length > 0" class="employee-list">
        <li v-for="employee in employees" :key="employee.id" class="employee-card">
          {{ employee.firstName }} {{ employee.lastName }}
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
  grid-template-columns: repeat(2, minmax(0, 1fr)) auto;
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
  padding: 1rem;
  border: 1px solid var(--color-border);
  border-radius: 12px;
  background: var(--color-background);
}

@media (max-width: 650px) {
  form {
    grid-template-columns: 1fr;
  }

  button {
    width: 100%;
  }
}
</style>

