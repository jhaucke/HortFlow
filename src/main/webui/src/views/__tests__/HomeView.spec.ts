import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import HomeView from '../HomeView.vue'
import type { Note } from '../../services/noteApi'

const existingNotes: Note[] = [
  {
    id: 2,
    text: 'Newer saved note',
    createdAt: '2026-12-23T10:00:00Z',
  },
  {
    id: 1,
    text: 'Older saved note',
    createdAt: '2026-12-22T10:00:00Z',
  },
]

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('HomeView', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(existingNotes)))
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('renders the HortFlow heading, input and save button', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()

    expect(wrapper.get('h1').text()).toBe('HortFlow')
    expect(wrapper.find('input#note-text').exists()).toBe(true)
    expect(wrapper.get('button[type="submit"]').text()).toBe('Save')
  })

  it('loads and displays notes when mounted', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()

    expect(fetch).toHaveBeenCalledWith('/api/notes')
    expect(wrapper.text()).toContain('Newer saved note')
    expect(wrapper.text()).toContain('Older saved note')
    expect(wrapper.findAll('.note-card')).toHaveLength(2)
  })

  it('creates a note and displays it at the top of the list', async () => {
    const createdNote: Note = {
      id: 3,
      text: 'Freshly saved',
      createdAt: '2026-12-23T11:00:00Z',
    }
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingNotes))
      .mockResolvedValueOnce(jsonResponse(createdNote, 201))

    const wrapper = mount(HomeView)
    await flushPromises()

    await wrapper.get('input#note-text').setValue('Freshly saved')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetch).toHaveBeenLastCalledWith('/api/notes', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ text: 'Freshly saved' }),
    })
    expect(wrapper.get('.note-card').text()).toContain('Freshly saved')
    expect((wrapper.get('input#note-text').element as HTMLInputElement).value).toBe('')
  })

  it('does not send a request for blank text', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()
    vi.mocked(fetch).mockClear()

    await wrapper.get('input#note-text').setValue('   ')

    expect(wrapper.get('button[type="submit"]').attributes('disabled')).toBeDefined()
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetch).not.toHaveBeenCalled()
  })

  it('shows an error when notes cannot be loaded', async () => {
    vi.mocked(fetch).mockResolvedValue(jsonResponse({ message: 'error' }, 500))

    const wrapper = mount(HomeView)
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe(
      'The saved notes could not be loaded.',
    )
  })
})
