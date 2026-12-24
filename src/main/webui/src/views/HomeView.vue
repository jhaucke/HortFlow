<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { createNote, listNotes, type Note } from '../services/noteApi'

const notes = ref<Note[]>([])
const newText = ref('')
const isLoading = ref(true)
const isSaving = ref(false)
const errorMessage = ref('')

const canSave = computed(() => newText.value.trim().length > 0 && !isSaving.value)

const dateFormatter = new Intl.DateTimeFormat('en', {
  dateStyle: 'medium',
  timeStyle: 'short',
})

function formatDate(value: string): string {
  return dateFormatter.format(new Date(value))
}

async function loadNotes(): Promise<void> {
  isLoading.value = true
  errorMessage.value = ''

  try {
    notes.value = await listNotes()
  } catch {
    errorMessage.value = 'The saved notes could not be loaded.'
  } finally {
    isLoading.value = false
  }
}

async function saveNote(): Promise<void> {
  const text = newText.value.trim()

  if (!text || isSaving.value) {
    return
  }

  isSaving.value = true
  errorMessage.value = ''

  try {
    const note = await createNote(text)
    notes.value.unshift(note)
    newText.value = ''
  } catch {
    errorMessage.value = 'The note could not be saved.'
  } finally {
    isSaving.value = false
  }
}

onMounted(loadNotes)
</script>

<template>
  <main class="home">
    <section class="hero" aria-labelledby="page-title">
      <p class="eyebrow">Technical proof of concept</p>
      <h1 id="page-title">HortFlow</h1>
      <p class="intro">Create notes, store them in H2, and find them again the next time you load the page.</p>
    </section>

    <section class="note-form" aria-labelledby="new-note-title">
      <h2 id="new-note-title">Save a new note</h2>
      <form @submit.prevent="saveNote">
        <label class="sr-only" for="note-text">Note</label>
        <input
          id="note-text"
          v-model="newText"
          type="text"
          maxlength="1000"
          placeholder="What's on your mind?"
          autocomplete="off"
        />
        <button type="submit" :disabled="!canSave">
          {{ isSaving ? 'Saving …' : 'Save' }}
        </button>
      </form>
    </section>

    <p v-if="errorMessage" class="error" role="alert">{{ errorMessage }}</p>

    <section class="notes" aria-labelledby="saved-notes-title" aria-live="polite">
      <div class="notes-heading">
        <h2 id="saved-notes-title">Saved notes</h2>
        <span v-if="!isLoading" class="count">{{ notes.length }}</span>
      </div>

      <p v-if="isLoading" class="empty-state">Loading notes …</p>
      <p v-else-if="notes.length === 0 && !errorMessage" class="empty-state">
        No notes saved yet.
      </p>

      <ul v-else class="note-list">
        <li v-for="note in notes" :key="note.id" class="note-card">
          <p class="note-text">{{ note.text }}</p>
          <time class="note-date" :datetime="note.createdAt">
            {{ formatDate(note.createdAt) }}
          </time>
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

.note-form,
.notes {
  padding: 1.5rem;
  border: 1px solid var(--color-border);
  border-radius: 16px;
  background: var(--color-background-soft);
  box-shadow: 0 8px 30px var(--color-shadow);
}

.notes {
  margin-top: 1.25rem;
}

h2 {
  color: var(--color-heading);
  font-size: 1rem;
  font-weight: 700;
}

form {
  display: flex;
  gap: 0.75rem;
  margin-top: 1rem;
}

input {
  min-width: 0;
  flex: 1;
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

.notes-heading {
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

.note-list {
  display: grid;
  gap: 0.75rem;
  margin-top: 1.25rem;
  padding: 0;
  list-style: none;
}

.note-card {
  padding: 1rem;
  border: 1px solid var(--color-border);
  border-radius: 12px;
  background: var(--color-background);
}

.note-text {
  overflow-wrap: anywhere;
  white-space: pre-wrap;
}

.note-date {
  display: block;
  margin-top: 0.5rem;
  color: var(--color-text-muted);
  font-size: 0.8rem;
}

.sr-only {
  position: absolute;
  width: 1px;
  height: 1px;
  padding: 0;
  margin: -1px;
  overflow: hidden;
  clip: rect(0, 0, 0, 0);
  white-space: nowrap;
  border: 0;
}

@media (max-width: 560px) {
  form {
    flex-direction: column;
  }

  button {
    width: 100%;
  }
}
</style>

