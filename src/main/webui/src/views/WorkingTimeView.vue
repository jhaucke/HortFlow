<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { RouterLink } from 'vue-router'
import {
  getMonthView,
  removeMonthlyWorkingTimeTarget,
  saveMonthlyWorkingTimeTarget,
  type EmployeeTarget,
  type MonthView,
} from '../services/monthlyWorkingTimeTargetApi'

interface EmployeeRow {
  employee: EmployeeTarget
  draft: string
  savedHours: number | null
  error: string
  saving: boolean
  removing: boolean
}

interface MutationFeedback {
  message: string
  error: string
}

const monthView = ref<MonthView | null>(null)
const rows = ref<EmployeeRow[]>([])
const selectedMonth = ref('')
const successMessage = ref('')
const navigationError = ref('')
const loadError = ref('')
const isLoading = ref(true)
let loadSequence = 0
let displayedLoadSequence = 0
const pendingMutationFeedback = new Map<number, Map<EmployeeRow, MutationFeedback>>()
const hasUnsavedEdits = computed(() =>
  rows.value.some((row) => row.draft !== formatHours(row.savedHours)),
)

function formatHours(hours: number | null): string {
  return hours === null ? '' : String(hours)
}

function shiftMonth(month: string, offset: number): string {
  const [year, monthNumber] = month.split('-').map(Number)
  const monthIndex = year! * 12 + monthNumber! - 1 + offset
  const shiftedYear = Math.floor(monthIndex / 12)
  const shiftedMonth = (monthIndex % 12) + 1
  return `${String(shiftedYear).padStart(4, '0')}-${String(shiftedMonth).padStart(2, '0')}`
}

async function loadMonth(month?: string): Promise<void> {
  const sequence = ++loadSequence
  isLoading.value = true
  loadError.value = ''
  successMessage.value = ''
  try {
    const loadedMonth = await getMonthView(month)
    if (sequence !== loadSequence) {
      return
    }
    displayedLoadSequence = sequence
    pendingMutationFeedback.clear()
    monthView.value = loadedMonth
    rows.value = loadedMonth.employees.map((employee) => ({
      employee,
      draft: formatHours(employee.weeklyHours),
      savedHours: employee.weeklyHours,
      error: '',
      saving: false,
      removing: false,
    }))
    selectedMonth.value = loadedMonth.month
  } catch {
    if (sequence === loadSequence) {
      loadError.value = 'The working time month could not be loaded.'
      settlePendingMutationFeedback()
    }
  } finally {
    if (sequence === loadSequence) {
      isLoading.value = false
    }
  }
}

async function selectMonth(month: string): Promise<void> {
  navigationError.value = ''
  await loadMonth(month)
}

function isValidMonth(month: string): boolean {
  if (!/^\d{4}-\d{2}$/.test(month)) {
    return false
  }
  const [year, monthNumber] = month.split('-').map(Number)
  return year! > 0 && monthNumber! >= 1 && monthNumber! <= 12
}

function changeMonth(event: Event): void {
  const input = event.target as HTMLInputElement
  if (hasUnsavedEdits.value) {
    navigationError.value = 'Save or discard unsaved weekly hours before changing the month.'
    input.value = monthView.value?.month ?? ''
    return
  }
  navigationError.value = ''
  if (!isValidMonth(input.value)) {
    navigationError.value = 'Enter a valid month in YYYY-MM format.'
    input.value = monthView.value?.month ?? ''
    return
  }
  void selectMonth(input.value)
}

function navigateMonth(offset: number): void {
  if (hasUnsavedEdits.value) {
    navigationError.value = 'Save or discard unsaved weekly hours before changing the month.'
    return
  }
  const month = shiftMonth(selectedMonth.value, offset)
  if (!isValidMonth(month)) {
    navigationError.value = 'Enter a valid month in YYYY-MM format.'
    return
  }
  navigationError.value = ''
  void selectMonth(month)
}

function discardEdits(): void {
  for (const row of rows.value) {
    row.draft = formatHours(row.savedHours)
    row.error = ''
  }
  navigationError.value = ''
}

function validateHours(value: string): number | string {
  const trimmed = value.trim()
  if (!trimmed) {
    return 'Weekly hours are required.'
  }
  if (!/^-?(?:\d+(?:\.\d*)?|\.\d+)$/.test(trimmed)) {
    return 'Enter a valid weekly hours value.'
  }
  const decimalPlaces = trimmed.split('.')[1]?.length ?? 0
  if (decimalPlaces > 2) {
    return 'Weekly hours must have at most two decimal places.'
  }
  const hours = Number(trimmed)
  if (hours < 0) {
    return 'Weekly hours must be at least 0.'
  }
  if (hours > 50) {
    return 'Weekly hours must be at most 50.'
  }
  return hours
}

async function saveTarget(row: EmployeeRow): Promise<void> {
  if (row.saving || row.removing || isLoading.value || monthView.value === null) {
    return
  }
  const validatedHours = validateHours(row.draft)
  row.error = typeof validatedHours === 'string' ? validatedHours : ''
  successMessage.value = ''
  if (typeof validatedHours === 'string') {
    return
  }

  const submittedDraft = row.draft
  const mutationMonth = monthView.value.month
  const mutationLoadSequence = displayedLoadSequence
  row.saving = true
  try {
    const saved = await saveMonthlyWorkingTimeTarget(
      row.employee.id,
      mutationMonth,
      validatedHours,
    )
    if (displayedLoadSequence !== mutationLoadSequence) {
      return
    }
    row.savedHours = saved.weeklyHours
    row.employee.weeklyHours = saved.weeklyHours
    if (row.draft === submittedDraft) {
      row.draft = formatHours(saved.weeklyHours)
    }
    showMutationFeedback(row, mutationLoadSequence, {
      message: `Weekly hours saved for ${row.employee.firstName} ${row.employee.lastName}.`,
      error: '',
    })
  } catch {
    showMutationFeedback(row, mutationLoadSequence, {
      message: '',
      error: 'The weekly hours could not be saved.',
    })
  } finally {
    row.saving = false
  }
}

async function removeTarget(row: EmployeeRow): Promise<void> {
  if (row.saving || row.removing || isLoading.value || monthView.value === null) {
    return
  }
  const submittedDraft = row.draft
  const mutationMonth = monthView.value.month
  const mutationLoadSequence = displayedLoadSequence
  row.error = ''
  successMessage.value = ''
  row.removing = true
  try {
    await removeMonthlyWorkingTimeTarget(row.employee.id, mutationMonth)
    if (displayedLoadSequence !== mutationLoadSequence) {
      return
    }
    row.savedHours = null
    row.employee.weeklyHours = null
    if (row.draft === submittedDraft) {
      row.draft = ''
    }
    showMutationFeedback(row, mutationLoadSequence, {
      message: `Weekly hours target removed for ${row.employee.firstName} ${row.employee.lastName}.`,
      error: '',
    })
  } catch {
    showMutationFeedback(row, mutationLoadSequence, {
      message: '',
      error: 'The weekly hours target could not be removed.',
    })
  } finally {
    row.removing = false
  }
}

function settlePendingMutationFeedback(): void {
  const feedbackByRow = pendingMutationFeedback.get(displayedLoadSequence)
  pendingMutationFeedback.delete(displayedLoadSequence)
  if (feedbackByRow === undefined) {
    return
  }
  for (const [row, feedback] of feedbackByRow) {
    row.error = feedback.error
    if (feedback.message) {
      successMessage.value = feedback.message
    }
  }
}

function showMutationFeedback(
  row: EmployeeRow,
  viewSequence: number,
  feedback: MutationFeedback,
): void {
  if (viewSequence !== displayedLoadSequence) {
    return
  }
  if (isLoading.value) {
    const feedbackByRow = pendingMutationFeedback.get(viewSequence) ?? new Map()
    feedbackByRow.set(row, feedback)
    pendingMutationFeedback.set(viewSequence, feedbackByRow)
    return
  }
  successMessage.value = feedback.message
  row.error = feedback.error
}

onMounted(() => loadMonth())
</script>

<template>
  <main>
    <h1>Working time</h1>
    <nav aria-label="Main navigation">
      <RouterLink to="/" class="employee-administration-link">Employee administration</RouterLink>
      <RouterLink to="/working-time" class="working-time-link">Working time</RouterLink>
    </nav>
    <div class="month-navigation">
      <button
        type="button"
        class="previous-month"
        :disabled="!selectedMonth"
        @click="navigateMonth(-1)"
      >
        Previous
      </button>
      <label for="target-month">Month</label>
      <input
        id="target-month"
        type="month"
        :value="selectedMonth"
        @change="changeMonth"
      />
      <button
        type="button"
        class="next-month"
        :disabled="!selectedMonth"
        @click="navigateMonth(1)"
      >
        Next
      </button>
    </div>
    <div v-if="navigationError" class="navigation-error">
      <p class="error" role="alert">{{ navigationError }}</p>
      <button type="button" class="discard-edits" @click="discardEdits">Discard edits</button>
    </div>
    <p v-if="isLoading" role="status">Loading working time …</p>
    <p v-if="loadError" class="error" role="alert">{{ loadError }}</p>
    <p v-if="successMessage" role="status">{{ successMessage }}</p>
    <p v-if="!isLoading && monthView?.employees.length === 0" class="empty-state">
      No employees added yet.
    </p>
    <ul v-if="monthView && monthView.employees.length > 0" class="employee-list">
      <li v-for="row in rows" :key="row.employee.id" class="employee-card">
        <span class="employee-name">{{ row.employee.firstName }} {{ row.employee.lastName }}</span>
        <template v-if="monthView.editable">
          <input
            v-model="row.draft"
            class="hours-input"
            type="text"
            inputmode="decimal"
            :disabled="isLoading"
            :aria-label="`Weekly hours for ${row.employee.firstName} ${row.employee.lastName}`"
          />
          <button
            type="button"
            class="save-target"
            :disabled="row.saving || row.removing || isLoading"
            @click="saveTarget(row)"
          >
            {{ row.saving ? 'Saving …' : 'Save' }}
          </button>
          <button
            v-if="row.savedHours !== null"
            type="button"
            class="remove-target"
            :disabled="row.removing || row.saving || isLoading"
            @click="removeTarget(row)"
          >
            {{ row.removing ? 'Removing …' : 'Remove target' }}
          </button>
        </template>
        <span class="target-value">
          {{ row.savedHours === null ? 'Not configured' : row.savedHours }}
        </span>
        <p v-if="row.error" class="error" role="alert">{{ row.error }}</p>
      </li>
    </ul>
  </main>
</template>

<style scoped>
main {
  width: 100%;
  max-width: 860px;
  margin: 0 auto;
}

h1 {
  color: var(--color-heading);
  font-size: clamp(2.5rem, 8vw, 4rem);
  line-height: 1.05;
  letter-spacing: -0.04em;
}

nav {
  display: flex;
  flex-wrap: wrap;
  gap: 0.75rem;
  margin: 1.25rem 0 2rem;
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

.month-navigation {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 0.75rem;
  padding: 1.25rem;
  border: 1px solid var(--color-border);
  border-radius: 16px;
  background: var(--color-background-soft);
}

.month-navigation label {
  color: var(--color-heading);
  font-weight: 700;
}

input,
button {
  padding: 0.7rem 0.9rem;
  border: 1px solid var(--color-border);
  border-radius: 10px;
  font: inherit;
}

input {
  min-width: 0;
  color: var(--color-text);
  background: var(--color-background);
}

input:focus {
  border-color: var(--color-accent);
  outline: 3px solid var(--color-accent-soft);
}

button {
  color: var(--color-button-text);
  background: var(--color-accent);
  font-weight: 700;
  cursor: pointer;
}

button:hover:not(:disabled) {
  background: var(--color-accent-hover);
}

button:disabled {
  cursor: not-allowed;
  opacity: 0.5;
}

.hours-input {
  width: 8rem;
}

.navigation-error {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 1rem;
  margin-top: 1rem;
}

.discard-edits,
.remove-target {
  color: var(--color-accent);
  background: var(--color-accent-soft);
}

.error {
  margin-top: 1rem;
  color: var(--color-error);
}

[role='status'],
.empty-state {
  margin-top: 1rem;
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
  display: grid;
  grid-template-columns: minmax(12rem, 1fr) auto auto auto;
  align-items: center;
  gap: 0.75rem;
  padding: 1rem;
  border: 1px solid var(--color-border);
  border-radius: 12px;
  background: var(--color-background-soft);
}

.employee-name {
  color: var(--color-heading);
  font-weight: 700;
}

.target-value {
  min-width: 7rem;
  color: var(--color-text-muted);
  text-align: right;
}

.employee-card .error {
  grid-column: 1 / -1;
  margin-top: 0;
}

@media (max-width: 700px) {
  .employee-card {
    grid-template-columns: 1fr auto;
  }

  .employee-name,
  .employee-card .error {
    grid-column: 1 / -1;
  }

  .target-value {
    text-align: left;
  }
}
</style>
