import { config, flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { createMemoryHistory, createRouter } from 'vue-router'
import App from '../../App.vue'
import HomeView from '../HomeView.vue'
import WorkingTimeView from '../WorkingTimeView.vue'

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
    config.global.stubs = { RouterLink: RouterLinkStub }
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse(existingEmployees)))
  })

  afterEach(() => {
    config.global.stubs = {}
    vi.unstubAllGlobals()
  })

  it('loads and displays employees when mounted', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()

    expect(fetch).toHaveBeenCalledWith('/api/employees')
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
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

    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
      'Ada Lovelace',
    ])
  })

  it('populates the existing form when editing an employee', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()

    const editButtons = wrapper.findAll('.edit-employee')
    expect(editButtons).toHaveLength(2)
    await editButtons[0]!.trigger('click')

    expect(wrapper.get('.employee-form h2').text()).toBe('Edit employee')
    expect((wrapper.get('#first-name').element as HTMLInputElement).value).toBe('Ada')
    expect((wrapper.get('#last-name').element as HTMLInputElement).value).toBe('Lovelace')
    expect(wrapper.get('button[type="submit"]').text()).toBe('Save changes')
    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('cancels editing without changing the employee or sending a request', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.edit-employee')[0]!.trigger('click')
    await wrapper.get('#first-name').setValue('Changed')
    await wrapper.get('#last-name').setValue('Name')

    await wrapper.get('.cancel-edit').trigger('click')

    expect(wrapper.get('.employee-form h2').text()).toBe('Add an employee')
    expect((wrapper.get('#first-name').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#last-name').element as HTMLInputElement).value).toBe('')
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Ada Lovelace',
      'Grace Hopper',
    ])
    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('cancels deletion confirmation without changing the employee or sending a request', async () => {
    const wrapper = mount(HomeView)
    await flushPromises()

    await wrapper.findAll('.delete-employee')[0]!.trigger('click')

    expect(wrapper.get('[role="alertdialog"]').text()).toContain(
      'Permanently delete Ada Lovelace (Employee ID: 1)?',
    )
    expect(fetch).toHaveBeenCalledTimes(1)

    await wrapper.get('.cancel-delete').trigger('click')

    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(false)
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Ada Lovelace',
      'Grace Hopper',
    ])
    expect(fetch).toHaveBeenCalledTimes(1)
  })

  it('deletes only the selected ID when names are identical', async () => {
    const duplicateNames = [
      { id: 1, firstName: 'Ada', lastName: 'Lovelace' },
      { id: 2, firstName: 'Ada', lastName: 'Lovelace' },
    ]
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(duplicateNames))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.delete-employee')[1]!.trigger('click')

    expect(wrapper.get('[role="alertdialog"]').text()).toContain(
      'Permanently delete Ada Lovelace (Employee ID: 2)?',
    )

    await wrapper.get('.confirm-delete').trigger('click')
    await flushPromises()

    expect(fetch).toHaveBeenLastCalledWith('/api/employees/2', { method: 'DELETE' })
    expect(
      wrapper.findAll('.employee-card').map((employee) => employee.attributes('data-employee-id')),
    ).toEqual(['1'])
  })

  it('deletes the confirmed employee and removes them from the displayed list', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.delete-employee')[0]!.trigger('click')
    await wrapper.get('.confirm-delete').trigger('click')
    await flushPromises()

    expect(fetch).toHaveBeenLastCalledWith('/api/employees/1', { method: 'DELETE' })
    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(false)
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
    ])
  })

  it.each([404, 500])(
    'shows an error and preserves the list when deletion fails with %i',
    async (status) => {
      vi.mocked(fetch)
        .mockResolvedValueOnce(jsonResponse(existingEmployees))
        .mockResolvedValueOnce(jsonResponse({ message: 'error' }, status))

      const wrapper = mount(HomeView)
      await flushPromises()
      await wrapper.findAll('.delete-employee')[0]!.trigger('click')
      await wrapper.get('.confirm-delete').trigger('click')
      await flushPromises()

      expect(wrapper.get('[role="alert"]').text()).toBe('The employee could not be deleted.')
      expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
        'Ada Lovelace',
        'Grace Hopper',
      ])
    },
  )

  it('does not restore a deleted employee when the initial load finishes afterward', async () => {
    const createdEmployee = { id: 3, firstName: 'Alan', lastName: 'Turing' }
    let resolveInitialLoad: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveInitialLoad = resolve
        }),
      )
      .mockResolvedValueOnce(jsonResponse(createdEmployee, 201))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))

    const wrapper = mount(HomeView)
    await wrapper.get('#first-name').setValue('Alan')
    await wrapper.get('#last-name').setValue('Turing')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await wrapper.get('.delete-employee').trigger('click')
    await wrapper.get('.confirm-delete').trigger('click')
    await flushPromises()

    resolveInitialLoad?.(jsonResponse([createdEmployee, ...existingEmployees]))
    await flushPromises()

    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Ada Lovelace',
      'Grace Hopper',
    ])
  })

  it('sends only one deletion request when confirmation is repeated', async () => {
    let resolveDeletion: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveDeletion = resolve
        }),
      )

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.delete-employee')[0]!.trigger('click')
    await wrapper.get('.confirm-delete').trigger('click')
    await wrapper.get('.confirm-delete').trigger('click')

    expect(fetch).toHaveBeenCalledTimes(2)

    resolveDeletion?.(new Response(null, { status: 204 }))
    await flushPromises()
  })

  it('keeps the pending deletion target when another Delete action is selected', async () => {
    let resolveDeletion: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveDeletion = resolve
        }),
      )

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.delete-employee')[0]!.trigger('click')
    await wrapper.get('.confirm-delete').trigger('click')
    await wrapper.findAll('.delete-employee')[1]!.trigger('click')

    expect(wrapper.get('[role="alertdialog"]').text()).toContain('Employee ID: 1')
    expect(wrapper.get('[role="alertdialog"]').text()).not.toContain('Employee ID: 2')

    resolveDeletion?.(new Response(null, { status: 204 }))
    await flushPromises()

    expect(wrapper.find('[role="alertdialog"]').exists()).toBe(false)
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
    ])
  })

  it('does not restore a deleted employee when an earlier edit finishes afterward', async () => {
    let resolveUpdate: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveUpdate = resolve
        }),
      )
      .mockResolvedValueOnce(new Response(null, { status: 204 }))

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.edit-employee')[0]!.trigger('click')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await wrapper.findAll('.delete-employee')[0]!.trigger('click')
    await wrapper.get('.confirm-delete').trigger('click')
    await flushPromises()

    resolveUpdate?.(jsonResponse({ id: 1, firstName: 'Alan', lastName: 'Turing' }))
    await flushPromises()

    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
    ])
  })

  it('preserves a deletion failure when an earlier save finishes afterward', async () => {
    let resolveUpdate: ((response: Response) => void) | undefined
    let rejectDeletion: ((error: Error) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveUpdate = resolve
        }),
      )
      .mockReturnValueOnce(
        new Promise((_, reject) => {
          rejectDeletion = reject
        }),
      )

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.edit-employee')[1]!.trigger('click')
    await wrapper.get('form').trigger('submit')
    await wrapper.findAll('.delete-employee')[0]!.trigger('click')
    await wrapper.get('.confirm-delete').trigger('click')
    expect(fetch).toHaveBeenCalledTimes(3)

    rejectDeletion?.(new Error('Request failed'))
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toBe('The employee could not be deleted.')

    resolveUpdate?.(jsonResponse(existingEmployees[1]))
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe('The employee could not be deleted.')
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
      'Ada Lovelace',
    ])
  })

  it.each(['save', 'load'])(
    'preserves a deletion failure when an earlier %s fails afterward',
    async (earlierOperation) => {
      let rejectEarlierRequest: ((error: Error) => void) | undefined
      let rejectDeletion: ((error: Error) => void) | undefined
      const earlierRequest = new Promise<Response>((_, reject) => {
        rejectEarlierRequest = reject
      })
      const deletionRequest = new Promise<Response>((_, reject) => {
        rejectDeletion = reject
      })
      const createdEmployee = { id: 3, firstName: 'Alan', lastName: 'Turing' }
      const remainingEmployee = { id: 4, firstName: 'Grace', lastName: 'Hopper' }

      if (earlierOperation === 'save') {
        vi.mocked(fetch)
          .mockResolvedValueOnce(jsonResponse(existingEmployees))
          .mockReturnValueOnce(earlierRequest)
          .mockReturnValueOnce(deletionRequest)
      } else {
        vi.mocked(fetch)
          .mockReturnValueOnce(earlierRequest)
          .mockResolvedValueOnce(jsonResponse(createdEmployee, 201))
          .mockResolvedValueOnce(jsonResponse(remainingEmployee, 201))
          .mockReturnValueOnce(deletionRequest)
      }

      const wrapper = mount(HomeView)
      if (earlierOperation === 'save') {
        await flushPromises()
        await wrapper.findAll('.edit-employee')[1]!.trigger('click')
        await wrapper.get('form').trigger('submit')
        await wrapper.findAll('.delete-employee')[0]!.trigger('click')
      } else {
        await wrapper.get('#first-name').setValue('Alan')
        await wrapper.get('#last-name').setValue('Turing')
        await wrapper.get('form').trigger('submit')
        await flushPromises()
        await wrapper.get('#first-name').setValue('Grace')
        await wrapper.get('#last-name').setValue('Hopper')
        await wrapper.get('form').trigger('submit')
        await flushPromises()
        await wrapper.findAll('.delete-employee')[0]!.trigger('click')
      }
      await wrapper.get('.confirm-delete').trigger('click')
      expect(fetch).toHaveBeenCalledTimes(earlierOperation === 'save' ? 3 : 4)

      rejectDeletion?.(new Error('Delete failed'))
      await flushPromises()
      expect(wrapper.get('[role="alert"]').text()).toBe('The employee could not be deleted.')

      rejectEarlierRequest?.(new Error('Earlier request failed'))
      await flushPromises()

      expect(wrapper.findAll('[role="alert"]').map((alert) => alert.text())).toContain(
        'The employee could not be deleted.',
      )
      expect(wrapper.findAll('.employee-card')).toHaveLength(2)
    },
  )

  it('shows a deletion failure even when another employee is edited while pending', async () => {
    let resolveDeletion: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveDeletion = resolve
        }),
      )

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.delete-employee')[0]!.trigger('click')
    await wrapper.get('.confirm-delete').trigger('click')
    await wrapper.findAll('.edit-employee')[1]!.trigger('click')

    resolveDeletion?.(jsonResponse({ message: 'error' }, 500))
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe('The employee could not be deleted.')
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Ada Lovelace',
      'Grace Hopper',
    ])
  })

  it('shows a save failure after deletion confirmation is opened and cancelled', async () => {
    let resolveSave: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveSave = resolve
        }),
      )

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.get('#first-name').setValue('Alan')
    await wrapper.get('#last-name').setValue('Turing')
    await wrapper.get('form').trigger('submit')
    await wrapper.findAll('.delete-employee')[0]!.trigger('click')
    await wrapper.get('.cancel-delete').trigger('click')

    resolveSave?.(jsonResponse({ message: 'error' }, 500))
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe('The employee could not be saved.')
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Ada Lovelace',
      'Grace Hopper',
    ])
  })

  it('saves trimmed edits, clears the form, and reorders the employee', async () => {
    const updatedEmployee = { id: 1, firstName: 'Alan', lastName: 'Turing' }
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockResolvedValueOnce(jsonResponse(updatedEmployee))

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.edit-employee')[0]!.trigger('click')
    await wrapper.get('#first-name').setValue('  Alan  ')
    await wrapper.get('#last-name').setValue('  Turing  ')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(fetch).toHaveBeenLastCalledWith('/api/employees/1', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ firstName: 'Alan', lastName: 'Turing' }),
    })
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
      'Alan Turing',
    ])
    expect(wrapper.get('.employee-form h2').text()).toBe('Add an employee')
    expect((wrapper.get('#first-name').element as HTMLInputElement).value).toBe('')
    expect((wrapper.get('#last-name').element as HTMLInputElement).value).toBe('')
  })

  it('keeps a newer edit selection when an earlier save finishes', async () => {
    let resolveUpdate: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveUpdate = resolve
        }),
      )

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.edit-employee')[0]!.trigger('click')
    await wrapper.get('#first-name').setValue('Alan')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    await wrapper.findAll('.edit-employee')[1]!.trigger('click')
    expect((wrapper.get('#first-name').element as HTMLInputElement).value).toBe('Grace')

    resolveUpdate?.(jsonResponse({ id: 1, firstName: 'Alan', lastName: 'Lovelace' }))
    await flushPromises()

    expect(wrapper.get('.employee-form h2').text()).toBe('Edit employee')
    expect((wrapper.get('#first-name').element as HTMLInputElement).value).toBe('Grace')
    expect((wrapper.get('#last-name').element as HTMLInputElement).value).toBe('Hopper')
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
      'Alan Lovelace',
    ])
  })

  it('does not show an earlier save failure in a newer edit session', async () => {
    let rejectUpdate: ((error: Error) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockReturnValueOnce(
        new Promise((_, reject) => {
          rejectUpdate = reject
        }),
      )

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.edit-employee')[0]!.trigger('click')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await wrapper.findAll('.edit-employee')[1]!.trigger('click')

    rejectUpdate?.(new Error('Request failed'))
    await flushPromises()

    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    expect(wrapper.get('.employee-form h2').text()).toBe('Edit employee')
    expect((wrapper.get('#first-name').element as HTMLInputElement).value).toBe('Grace')
  })

  it('reorders edited employees by first name when last names match', async () => {
    const employees = [
      { id: 2, firstName: 'Yan', lastName: 'Hopper' },
      { id: 1, firstName: 'Zoe', lastName: 'Hopper' },
      { id: 3, firstName: 'Ada', lastName: 'Lovelace' },
    ]
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(employees))
      .mockResolvedValueOnce(jsonResponse({ id: 2, firstName: 'Aaron', lastName: 'Hopper' }))

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.edit-employee')[0]!.trigger('click')
    await wrapper.get('#first-name').setValue('Aaron')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(
      wrapper.findAll('.employee-card').map((employee) => employee.attributes('data-employee-id')),
    ).toEqual(['2', '1', '3'])
  })

  it('reorders edited employees by ID when names are identical', async () => {
    const employees = [
      { id: 2, firstName: 'Ada', lastName: 'Lovelace' },
      { id: 1, firstName: 'Grace', lastName: 'Hopper' },
      { id: 3, firstName: 'Ada', lastName: 'Lovelace' },
    ]
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse([employees[1], employees[0], employees[2]]))
      .mockResolvedValueOnce(jsonResponse({ id: 1, firstName: 'Ada', lastName: 'Lovelace' }))

    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.edit-employee')[0]!.trigger('click')
    await wrapper.get('#first-name').setValue('Ada')
    await wrapper.get('#last-name').setValue('Lovelace')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(
      wrapper.findAll('.employee-card').map((employee) => employee.attributes('data-employee-id')),
    ).toEqual(['1', '2', '3'])
  })

  it.each([
    {
      firstName: '   ',
      lastName: 'Lovelace',
      message: 'First and last name are required.',
    },
    {
      firstName: 'x'.repeat(101),
      lastName: 'Lovelace',
      message: 'First and last name must be at most 100 characters.',
    },
  ])('shows edit validation feedback without changing the list', async ({
    firstName,
    lastName,
    message,
  }) => {
    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.edit-employee')[0]!.trigger('click')
    await wrapper.get('#first-name').setValue(firstName)
    await wrapper.get('#last-name').setValue(lastName)
    vi.mocked(fetch).mockClear()

    await wrapper.get('form').trigger('submit')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe(message)
    expect(fetch).not.toHaveBeenCalled()
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Ada Lovelace',
      'Grace Hopper',
    ])
    expect(wrapper.get('.employee-form h2').text()).toBe('Edit employee')
  })

  it.each([400, 404, 500])(
    'shows an error and preserves the list and form when an update fails with %i',
    async (status) => {
      vi.mocked(fetch)
        .mockResolvedValueOnce(jsonResponse(existingEmployees))
        .mockResolvedValueOnce(jsonResponse({ message: 'error' }, status))

      const wrapper = mount(HomeView)
      await flushPromises()
      await wrapper.findAll('.edit-employee')[0]!.trigger('click')
      await wrapper.get('#first-name').setValue('Alan')
      await wrapper.get('#last-name').setValue('Turing')
      await wrapper.get('form').trigger('submit')
      await flushPromises()

      expect(wrapper.get('[role="alert"]').text()).toBe('The employee could not be saved.')
      expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
        'Ada Lovelace',
        'Grace Hopper',
      ])
      expect((wrapper.get('#first-name').element as HTMLInputElement).value).toBe('Alan')
      expect((wrapper.get('#last-name').element as HTMLInputElement).value).toBe('Turing')
      expect(wrapper.get('.employee-form h2').text()).toBe('Edit employee')
    },
  )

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
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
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

    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Alan Hopper',
    ])

    resolveInitialLoad?.(jsonResponse(existingEmployees))
    await flushPromises()

    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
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

    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Alan Hopper',
      'Grace Hopper',
      'Ada Lovelace',
    ])
  })

  it('does not overwrite a saved edit when the initial load finishes afterward', async () => {
    const createdEmployee = { id: 3, firstName: 'Alan', lastName: 'Hopper' }
    const updatedEmployee = { id: 3, firstName: 'Alan', lastName: 'Turing' }
    let resolveInitialLoad: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveInitialLoad = resolve
        }),
      )
      .mockResolvedValueOnce(jsonResponse(createdEmployee, 201))
      .mockResolvedValueOnce(jsonResponse(updatedEmployee))

    const wrapper = mount(HomeView)
    await wrapper.get('#first-name').setValue('Alan')
    await wrapper.get('#last-name').setValue('Hopper')
    await wrapper.get('form').trigger('submit')
    await flushPromises()
    await wrapper.get('.edit-employee').trigger('click')
    await wrapper.get('#last-name').setValue('Turing')
    await wrapper.get('form').trigger('submit')
    await flushPromises()

    resolveInitialLoad?.(
      jsonResponse([createdEmployee, existingEmployees[1], existingEmployees[0]]),
    )
    await flushPromises()

    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
      'Ada Lovelace',
      'Alan Turing',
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

  it('explains when retained monthly targets prevent employee deletion', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(existingEmployees))
      .mockResolvedValueOnce(new Response(null, { status: 409 }))
    const wrapper = mount(HomeView)
    await flushPromises()
    await wrapper.findAll('.delete-employee')[0]!.trigger('click')

    await wrapper.get('.confirm-delete').trigger('click')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe(
      'This employee cannot be deleted because retained monthly working-time targets prevent deletion.',
    )
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Ada Lovelace',
      'Grace Hopper',
    ])
  })

  it('navigates between Employee administration and Working time', async () => {
    config.global.stubs = {}
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [
        { path: '/', component: HomeView },
        { path: '/working-time', component: WorkingTimeView },
      ],
    })
    await router.push('/')
    await router.isReady()
    vi.mocked(fetch).mockImplementation((input) =>
      Promise.resolve(
        jsonResponse(
          input === '/api/employees'
            ? existingEmployees
            : { month: '2026-12', editable: true, employees: [] },
        ),
      ),
    )
    const wrapper = mount(App, { global: { plugins: [router] } })
    await flushPromises()

    expect(wrapper.get('.working-time-link').attributes('href')).toBe('/working-time')
    await wrapper.get('.working-time-link').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/working-time')
    expect(wrapper.get('h1').text()).toBe('Working time')
    expect(fetch).toHaveBeenLastCalledWith('/api/monthly-working-time-targets')

    await wrapper.get('.employee-administration-link').trigger('click')
    await flushPromises()
    expect(router.currentRoute.value.path).toBe('/')
    expect(wrapper.get('.eyebrow').text()).toBe('Employee administration')
  })
})
