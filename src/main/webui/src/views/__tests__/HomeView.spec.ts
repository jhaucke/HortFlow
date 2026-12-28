import { flushPromises, mount } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import HomeView from '../HomeView.vue'

const existingEmployees = [
  { id: 1, firstName: 'Ada', lastName: 'Lovelace' },
  { id: 2, firstName: 'Grace', lastName: 'Hopper' },
]

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('HomeView', () => {
  beforeEach(() => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(existingEmployees)))
  })

  afterEach(() => {
    vi.unstubAllGlobals()
  })

  it('loads and displays employees when mounted', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()

    expect(fetch).toHaveBeenCalledWith('/api/employees')
    expect(wrapper.findAll('.employee-card').map((employee) => employee.text())).toEqual([
      'Ada Lovelace',
      'Grace Hopper',
    ])
  })

  it('preserves the order returned by the employees API', async () => {
    vi.mocked(fetch).mockResolvedValue(
      jsonResponse([existingEmployees[1], existingEmployees[0]]),
    )

    const wrapper = mount(HomeView)
    await flushPromises()

    expect(wrapper.findAll('.employee-card').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
      'Ada Lovelace',
    ])
  })

  it('creates an employee, clears the form, and inserts it alphabetically', async () => {
    const createdEmployee = { id: 3, firstName: 'Alan', lastName: 'Hopper' }
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockResolvedValueOnce(jsonResponse(createdEmployee, 201))

    const wrapper = mount(HomeView)
    await flushPromises()

    await wrapper.get('#first-name').setValue('  Alan  ')
    await wrapper.get('#last-name').setValue('  Hopper  ')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetch).toHaveBeenLastCalledWith('/api/employees', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ firstName: 'Alan', lastName: 'Hopper' }),
    })
    expect(wrapper.findAll('.employee-card').map((employee) => employee.text())).toEqual([
      'Alan Hopper',
      'Ada Lovelace',
      'Grace Hopper',
    ])
    expect((wrapper.get('#first-name').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#last-name').element as HTMLInputElement).value).toBe('')
  })

  it('keeps a created employee visible and ordered when the initial load finishes afterward', async () => {
    let resolveInitialLoad: ((response: Response) => void) | undefined
    const createdEmployee = { id: 3, firstName: 'Alan', lastName: 'Hopper' }
    vi.mocked(fetch)
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveInitialLoad = resolve
        }),
      )
      .mockResolvedValueOnce(jsonResponse(createdEmployee, 201))

    const wrapper = mount(HomeView)
    await wrapper.get('#first-name').setValue('Alan')
    await wrapper.get('#last-name').setValue('Hopper')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.findAll('.employee-card').map((employee) => employee.text())).toEqual([
      'Alan Hopper',
    ])

    resolveInitialLoad?.(jsonResponse(existingEmployees))
    await flushPromises()

    expect(wrapper.findAll('.employee-card').map((employee) => employee.text())).toEqual([
      'Alan Hopper',
      'Ada Lovelace',
      'Grace Hopper',
    ])
  })

  it('does not duplicate an employee returned by both initial load and creation', async () => {
    const createdEmployee = { id: 3, firstName: 'Alan', lastName: 'Hopper' }
    let resolveInitialLoad: ((response: Response) => void) | undefined
    let resolveCreation: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveInitialLoad = resolve
        }),
      )
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveCreation = resolve
        }),
      )

    const wrapper = mount(HomeView)
    await wrapper.get('#first-name').setValue('Alan')
    await wrapper.get('#last-name').setValue('Hopper')
    await wrapper.get('form').trigger('submit')

    resolveInitialLoad?.(
      jsonResponse([createdEmployee, existingEmployees[1], existingEmployees[0]]),
    )
    await flushPromises()
    resolveCreation?.(jsonResponse(createdEmployee, 201))
    await flushPromises()

    expect(wrapper.findAll('.employee-card').map((employee) => employee.text())).toEqual([
      'Alan Hopper',
      'Grace Hopper',
      'Ada Lovelace',
    ])
  })

  it('shows loading feedback while employees are being loaded', async () => {
    let resolveRequest: ((response: Response) => void) | undefined
    vi.mocked(fetch).mockReturnValue(
      new Promise((resolve) => {
        resolveRequest = resolve
      }),
    )

    const wrapper = mount(HomeView)

    expect(wrapper.text()).toContain('Loading employees …')

    resolveRequest?.(jsonResponse([]))
    await flushPromises()
    expect(wrapper.text()).not.toContain('Loading employees …')
  })

  it('shows an empty state when there are no employees', async () => {
    vi.mocked(fetch).mockResolvedValue(jsonResponse([]))

    const wrapper = mount(HomeView)
    await flushPromises()

    expect(wrapper.text()).toContain('No employees added yet.')
    expect(wrapper.find('.employee-list').exists()).toBe(false)
  })

  it('shows validation feedback and does not send blank names', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()
    vi.mocked(fetch).mockClear()

    await wrapper.get('#first-name').setValue('   ')
    await wrapper.get('#last-name').setValue('Lovelace')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe('First and last name are required.')
    expect(fetch).not.toHaveBeenCalled()
  })

  it('shows validation feedback and does not send overlong names', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()
    vi.mocked(fetch).mockClear()

    await wrapper.get('#first-name').setValue('x'.repeat(101))
    await wrapper.get('#last-name').setValue('Lovelace')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe(
      'First and last name must be at most 100 characters.',
    )
    expect(fetch).not.toHaveBeenCalled()
  })

  it('shows an error when employees cannot be loaded', async () => {
    vi.mocked(fetch).mockResolvedValue(jsonResponse({ message: 'error' }, 500))

    const wrapper = mount(HomeView)
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe('The employees could not be loaded.')
    expect(wrapper.text()).not.toContain('No employees added yet.')
  })

  it('shows an error and preserves the list and form when creation fails', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockResolvedValueOnce(jsonResponse({ message: 'error' }, 500))

    const wrapper = mount(HomeView)
    await flushPromises()

    await wrapper.get('#first-name').setValue('Alan')
    await wrapper.get('#last-name').setValue('Turing')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe('The employee could not be saved.')
    expect(wrapper.findAll('.employee-card')).toHaveLength(2)
    expect((wrapper.get('#first-name').element as HTMLInputElement).value).toBe('Alan')
    expect((wrapper.get('#last-name').element as HTMLInputElement).value).toBe('Turing')
  })
})
