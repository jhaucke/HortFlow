import { config, flushPromises, mount, RouterLinkStub } from '@vue/test-utils'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import WorkingTimeView from '../WorkingTimeView.vue'

const currentMonthView = {
  month: '2026-12',
  editable: true,
  employees: [
    { id: 1, firstName: 'Ada', lastName: 'Lovelace', weeklyHours: null },
    { id: 2, firstName: 'Grace', lastName: 'Hopper', weeklyHours: 0 },
    { id: 3, firstName: 'Alan', lastName: 'Turing', weeklyHours: 37.5 },
  ],
}

function jsonResponse(body: unknown, status = 200): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': 'application/json' },
  })
}

describe('WorkingTimeView', () => {
  beforeEach(() => {
    config.global.stubs = { RouterLink: RouterLinkStub }
    vi.stubGlobal(
      'fetch',
      vi.fn().mockImplementation(() => Promise.resolve(jsonResponse(currentMonthView))),
    )
  })

  afterEach(() => {
    config.global.stubs = {}
    vi.unstubAllGlobals()
  })

  it('discovers the server-local current month and preserves API employee order', async () => {
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    expect(fetch).toHaveBeenCalledWith('/api/monthly-working-time-targets')
    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2026-12')
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Ada Lovelace',
      'Grace Hopper',
      'Alan Turing',
    ])
    expect(wrapper.findAll('.target-value').map((target) => target.text())).toEqual([
      'Not configured',
      '0',
      '37.5',
    ])
  })

  it('loads explicit months through Previous, Next, and the native month input', async () => {
    const previousMonthView = {
      ...currentMonthView,
      month: '2026-11',
      editable: false,
      employees: [{ ...currentMonthView.employees[0]!, weeklyHours: 20 }],
    }
    const futureMonthView = {
      ...currentMonthView,
      month: '2027-01',
      employees: [{ ...currentMonthView.employees[1]!, weeklyHours: 40 }],
    }
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockResolvedValueOnce(jsonResponse(previousMonthView))
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockResolvedValueOnce(jsonResponse(futureMonthView))

    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.get('.previous-month').trigger('click')
    await flushPromises()
    expect(fetch).toHaveBeenLastCalledWith('/api/monthly-working-time-targets?month=2026-11')
    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2026-11')
    expect(wrapper.get('.target-value').text()).toBe('20')

    await wrapper.get('.next-month').trigger('click')
    await flushPromises()
    expect(fetch).toHaveBeenLastCalledWith('/api/monthly-working-time-targets?month=2026-12')
    expect(wrapper.findAll('.target-value').map((target) => target.text())).toEqual([
      'Not configured',
      '0',
      '37.5',
    ])

    await wrapper.get('#target-month').setValue('2027-01')
    await flushPromises()
    expect(fetch).toHaveBeenLastCalledWith('/api/monthly-working-time-targets?month=2027-01')
    expect(wrapper.get('.target-value').text()).toBe('40')
  })

  it.each([
    { value: '', message: 'Weekly hours are required.' },
    { value: '-0.01', message: 'Weekly hours must be at least 0.' },
    { value: '50.01', message: 'Weekly hours must be at most 50.' },
    { value: '1.234', message: 'Weekly hours must have at most two decimal places.' },
    { value: 'abc', message: 'Enter a valid weekly hours value.' },
  ])('validates $value before saving without sending a request', async ({ value, message }) => {
    const wrapper = mount(WorkingTimeView)
    await flushPromises()
    vi.mocked(fetch).mockClear()

    await wrapper.findAll('.hours-input')[0]!.setValue(value)
    await wrapper.findAll('.save-target')[0]!.trigger('click')

    expect(wrapper.get('[role="alert"]').text()).toBe(message)
    expect(fetch).not.toHaveBeenCalled()
  })

  it('saves only the selected row explicitly and preserves other unsaved edits', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockResolvedValueOnce(
        jsonResponse({ employeeId: 1, month: '2026-12', weeklyHours: 20 }, 201),
      )
    const wrapper = mount(WorkingTimeView)
    await flushPromises()
    vi.mocked(fetch).mockClear()
    const inputs = wrapper.findAll('.hours-input')

    await inputs[0]!.setValue('20')
    await inputs[0]!.trigger('blur')
    await inputs[1]!.setValue('12.25')
    expect(fetch).not.toHaveBeenCalled()

    await wrapper.findAll('.save-target')[0]!.trigger('click')
    await flushPromises()

    expect(fetch).toHaveBeenCalledTimes(1)
    expect(fetch).toHaveBeenCalledWith('/api/employees/1/monthly-working-time-targets/2026-12', {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ weeklyHours: 20 }),
    })
    expect(wrapper.findAll('.hours-input').map((input) => (input.element as HTMLInputElement).value)).toEqual([
      '20',
      '12.25',
      '37.5',
    ])
    expect(wrapper.findAll('.target-value').map((target) => target.text())).toEqual([
      '20',
      '0',
      '37.5',
    ])
    expect(wrapper.get('[role="status"]').text()).toBe('Weekly hours saved for Ada Lovelace.')
  })

  it('removes only the selected configured target', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockResolvedValueOnce(new Response(null, { status: 204 }))
    const wrapper = mount(WorkingTimeView)
    await flushPromises()
    vi.mocked(fetch).mockClear()

    expect(wrapper.findAll('.remove-target')).toHaveLength(2)
    await wrapper.findAll('.remove-target')[1]!.trigger('click')
    await flushPromises()

    expect(fetch).toHaveBeenCalledWith('/api/employees/3/monthly-working-time-targets/2026-12', {
      method: 'DELETE',
    })
    expect(wrapper.findAll('.target-value').map((target) => target.text())).toEqual([
      'Not configured',
      '0',
      'Not configured',
    ])
    expect((wrapper.findAll('.hours-input')[2]!.element as HTMLInputElement).value).toBe('')
    expect(wrapper.findAll('.remove-target')).toHaveLength(1)
    expect(wrapper.get('[role="status"]').text()).toBe(
      'Weekly hours target removed for Alan Turing.',
    )
  })

  it('shows past months as read-only without save or remove controls', async () => {
    vi.mocked(fetch).mockResolvedValue(
      jsonResponse({ ...currentMonthView, month: '2026-11', editable: false }),
    )
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    expect(wrapper.find('.hours-input').exists()).toBe(false)
    expect(wrapper.find('.save-target').exists()).toBe(false)
    expect(wrapper.find('.remove-target').exists()).toBe(false)
    expect(wrapper.findAll('.target-value').map((target) => target.text())).toEqual([
      'Not configured',
      '0',
      '37.5',
    ])
  })

  it('preserves the saved value and draft when save fails', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockResolvedValueOnce(jsonResponse({ message: 'error' }, 500))
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.findAll('.hours-input')[2]!.setValue('42')
    await wrapper.findAll('.save-target')[2]!.trigger('click')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe('The weekly hours could not be saved.')
    expect(wrapper.findAll('.target-value').map((target) => target.text())).toEqual([
      'Not configured',
      '0',
      '37.5',
    ])
    expect((wrapper.findAll('.hours-input')[2]!.element as HTMLInputElement).value).toBe('42')
  })

  it('preserves the saved value when remove fails', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockResolvedValueOnce(jsonResponse({ message: 'error' }, 500))
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.findAll('.remove-target')[1]!.trigger('click')
    await flushPromises()

    expect(wrapper.get('[role="alert"]').text()).toBe(
      'The weekly hours target could not be removed.',
    )
    expect(wrapper.findAll('.target-value').map((target) => target.text())).toEqual([
      'Not configured',
      '0',
      '37.5',
    ])
    expect((wrapper.findAll('.hours-input')[2]!.element as HTMLInputElement).value).toBe('37.5')
  })

  it('prevents month navigation with unsaved edits and can discard them', async () => {
    const wrapper = mount(WorkingTimeView)
    await flushPromises()
    vi.mocked(fetch).mockClear()
    await wrapper.findAll('.hours-input')[0]!.setValue('25')

    await wrapper.get('.next-month').trigger('click')
    await wrapper.get('#target-month').setValue('2027-02')

    expect(fetch).not.toHaveBeenCalled()
    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2026-12')
    expect(wrapper.get('[role="alert"]').text()).toBe(
      'Save or discard unsaved weekly hours before changing the month.',
    )

    await wrapper.get('.discard-edits').trigger('click')
    expect((wrapper.findAll('.hours-input')[0]!.element as HTMLInputElement).value).toBe('')
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)

    await wrapper.get('.next-month').trigger('click')
    await flushPromises()
    expect(fetch).toHaveBeenCalledWith('/api/monthly-working-time-targets?month=2027-01')
  })

  it('allows navigation after a row is saved without discarding other saved values', async () => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockResolvedValueOnce(
        jsonResponse({ employeeId: 1, month: '2026-12', weeklyHours: 20 }, 201),
      )
      .mockResolvedValueOnce(jsonResponse({ ...currentMonthView, month: '2027-01' }))
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.findAll('.hours-input')[0]!.setValue('20')
    await wrapper.findAll('.save-target')[0]!.trigger('click')
    await flushPromises()
    await wrapper.get('.next-month').trigger('click')
    await flushPromises()

    expect(fetch).toHaveBeenLastCalledWith('/api/monthly-working-time-targets?month=2027-01')
    expect(wrapper.find('.discard-edits').exists()).toBe(false)
  })

  it('shows loading, empty, and request-error states', async () => {
    let resolveRequest: ((response: Response) => void) | undefined
    vi.mocked(fetch).mockReturnValueOnce(
      new Promise((resolve) => {
        resolveRequest = resolve
      }),
    )
    const wrapper = mount(WorkingTimeView)
    expect(wrapper.get('[role="status"]').text()).toBe('Loading working time …')

    resolveRequest?.(jsonResponse({ ...currentMonthView, employees: [] }))
    await flushPromises()
    expect(wrapper.text()).toContain('No employees added yet.')
    expect(wrapper.find('.employee-list').exists()).toBe(false)

    vi.mocked(fetch).mockResolvedValueOnce(jsonResponse({ message: 'error' }, 500))
    await wrapper.get('.next-month').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toBe('The working time month could not be loaded.')
    expect(wrapper.text()).toContain('No employees added yet.')
  })

  it.each(['', '2026-13', 'not-a-month'])(
    'shows clear feedback for invalid month input %j without requesting it',
    async (month) => {
      const wrapper = mount(WorkingTimeView)
      await flushPromises()
      vi.mocked(fetch).mockClear()

      await wrapper.get('#target-month').setValue(month)

      expect(wrapper.get('[role="alert"]').text()).toBe('Enter a valid month in YYYY-MM format.')
      expect(fetch).not.toHaveBeenCalled()
      expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2026-12')
    },
  )

  it('ignores a late response from a previously selected month', async () => {
    let resolveCurrent: ((response: Response) => void) | undefined
    let resolveFuture: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveCurrent = resolve
        }),
      )
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveFuture = resolve
        }),
      )

    const wrapper = mount(WorkingTimeView)
    await wrapper.get('#target-month').setValue('2027-01')
    resolveFuture?.(
      jsonResponse({
        ...currentMonthView,
        month: '2027-01',
        employees: [{ ...currentMonthView.employees[1]!, weeklyHours: 40 }],
      }),
    )
    await flushPromises()
    expect(wrapper.get('.target-value').text()).toBe('40')

    resolveCurrent?.(jsonResponse(currentMonthView))
    await flushPromises()
    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2027-01')
    expect(wrapper.findAll('.employee-name').map((employee) => employee.text())).toEqual([
      'Grace Hopper',
    ])
    expect(wrapper.get('.target-value').text()).toBe('40')
  })

  it('preserves a newer draft when an earlier save finishes', async () => {
    let resolveSave: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveSave = resolve
        }),
      )
    const wrapper = mount(WorkingTimeView)
    await flushPromises()
    const input = wrapper.findAll('.hours-input')[2]!

    await input.setValue('42')
    await wrapper.findAll('.save-target')[2]!.trigger('click')
    await input.setValue('45')
    resolveSave?.(
      jsonResponse({ employeeId: 3, month: '2026-12', weeklyHours: 42 }),
    )
    await flushPromises()

    expect((input.element as HTMLInputElement).value).toBe('45')
    expect(wrapper.findAll('.target-value')[2]!.text()).toBe('42')

    await wrapper.get('.next-month').trigger('click')
    expect(fetch).toHaveBeenCalledTimes(2)
    expect(wrapper.get('[role="alert"]').text()).toBe(
      'Save or discard unsaved weekly hours before changing the month.',
    )
  })

  it('preserves a newer draft when an earlier removal finishes', async () => {
    let resolveRemoval: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveRemoval = resolve
        }),
      )
    const wrapper = mount(WorkingTimeView)
    await flushPromises()
    const input = wrapper.findAll('.hours-input')[2]!

    await wrapper.findAll('.remove-target')[1]!.trigger('click')
    await input.setValue('45')
    resolveRemoval?.(new Response(null, { status: 204 }))
    await flushPromises()

    expect((input.element as HTMLInputElement).value).toBe('45')
    expect(wrapper.findAll('.target-value')[2]!.text()).toBe('Not configured')
    await wrapper.get('.next-month').trigger('click')
    expect(fetch).toHaveBeenCalledTimes(2)
  })

  it.each(['success', 'failure'])(
    'does not show a stale mutation %s after changing months',
    async (outcome) => {
      let resolveMutation: ((response: Response) => void) | undefined
      vi.mocked(fetch)
        .mockResolvedValueOnce(jsonResponse(currentMonthView))
        .mockReturnValueOnce(
          new Promise((resolve) => {
            resolveMutation = resolve
          }),
        )
        .mockResolvedValueOnce(jsonResponse({ ...currentMonthView, month: '2027-01' }))
      const wrapper = mount(WorkingTimeView)
      await flushPromises()
      await wrapper.findAll('.hours-input')[0]!.setValue('20')
      await wrapper.findAll('.save-target')[0]!.trigger('click')
      await wrapper.get('.next-month').trigger('click')
      await wrapper.get('.discard-edits').trigger('click')
      await wrapper.get('.next-month').trigger('click')
      await flushPromises()

      resolveMutation?.(
        outcome === 'success'
          ? jsonResponse({ employeeId: 1, month: '2026-12', weeklyHours: 20 })
          : jsonResponse({ message: 'error' }, 500),
      )
      await flushPromises()

      expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2027-01')
      expect(wrapper.find('[role="status"]').exists()).toBe(false)
      expect(wrapper.find('[role="alert"]').exists()).toBe(false)
    },
  )

  it.each([
    { month: '0001-01', offset: 1, expected: '0001-02' },
    { month: '0099-12', offset: 1, expected: '0100-01' },
    { month: '0100-01', offset: -1, expected: '0099-12' },
  ])('navigates correctly from valid early year $month', async ({ month, offset, expected }) => {
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse({ ...currentMonthView, month }))
      .mockResolvedValueOnce(jsonResponse({ ...currentMonthView, month: expected }))
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.get(offset === 1 ? '.next-month' : '.previous-month').trigger('click')
    await flushPromises()

    expect(fetch).toHaveBeenLastCalledWith(
      `/api/monthly-working-time-targets?month=${expected}`,
    )
    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe(expected)
  })

  it('ignores an old mutation after leaving and returning to the same month', async () => {
    let resolveSave: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveSave = resolve
        }),
      )
      .mockResolvedValueOnce(jsonResponse({ ...currentMonthView, month: '2027-01' }))
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.findAll('.save-target')[2]!.trigger('click')
    await wrapper.get('.next-month').trigger('click')
    await flushPromises()
    await wrapper.get('.previous-month').trigger('click')
    await flushPromises()
    resolveSave?.(
      jsonResponse({ employeeId: 3, month: '2026-12', weeklyHours: 37.5 }),
    )
    await flushPromises()

    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2026-12')
    expect(wrapper.find('[role="status"]').exists()).toBe(false)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('ignores an old mutation that finishes while the next month is loading', async () => {
    let resolveSave: ((response: Response) => void) | undefined
    let resolveNextMonth: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveSave = resolve
        }),
      )
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveNextMonth = resolve
        }),
      )
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.findAll('.save-target')[2]!.trigger('click')
    await wrapper.get('.next-month').trigger('click')
    resolveSave?.(
      jsonResponse({ employeeId: 3, month: '2026-12', weeklyHours: 37.5 }),
    )
    await flushPromises()
    resolveNextMonth?.(jsonResponse({ ...currentMonthView, month: '2027-01' }))
    await flushPromises()

    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2027-01')
    expect(wrapper.find('[role="status"]').exists()).toBe(false)
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)
  })

  it('disables old-row mutation controls while the next month is loading', async () => {
    let resolveNextMonth: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveNextMonth = resolve
        }),
      )
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.get('.next-month').trigger('click')
    expect(wrapper.findAll('.save-target').every((button) => button.attributes('disabled') !== undefined)).toBe(true)
    expect(wrapper.findAll('.remove-target').every((button) => button.attributes('disabled') !== undefined)).toBe(true)
    expect(fetch).toHaveBeenCalledTimes(2)

    await wrapper.findAll('.save-target')[0]!.trigger('click')
    expect(fetch).toHaveBeenCalledTimes(2)
    resolveNextMonth?.(jsonResponse({ ...currentMonthView, month: '2027-01' }))
    await flushPromises()
  })

  it.each([
    { month: '0001-01', selector: '.previous-month' },
    { month: '9999-12', selector: '.next-month' },
  ])('does not request an invalid month beyond $month', async ({ month, selector }) => {
    vi.mocked(fetch).mockResolvedValueOnce(jsonResponse({ ...currentMonthView, month }))
    const wrapper = mount(WorkingTimeView)
    await flushPromises()
    vi.mocked(fetch).mockClear()

    await wrapper.get(selector).trigger('click')
    await flushPromises()

    expect(fetch).not.toHaveBeenCalled()
    expect(wrapper.get('[role="alert"]').text()).toBe('Enter a valid month in YYYY-MM format.')
    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe(month)
  })

  it('disables old-row hours inputs while the next month is loading', async () => {
    let resolveNextMonth: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveNextMonth = resolve
        }),
      )
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.get('.next-month').trigger('click')
    expect(
      wrapper.findAll('.hours-input').every((input) => input.attributes('disabled') !== undefined),
    ).toBe(true)

    resolveNextMonth?.(jsonResponse({ ...currentMonthView, month: '2027-01' }))
    await flushPromises()
    expect(
      wrapper.findAll('.hours-input').every((input) => input.attributes('disabled') === undefined),
    ).toBe(true)
  })

  it('keeps mutation outcomes when the requested month fails to load', async () => {
    let resolveSave: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveSave = resolve
        }),
      )
      .mockResolvedValueOnce(jsonResponse({ message: 'error' }, 500))
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.findAll('.save-target')[2]!.trigger('click')
    await wrapper.get('.next-month').trigger('click')
    await flushPromises()
    expect(wrapper.get('[role="alert"]').text()).toBe('The working time month could not be loaded.')

    resolveSave?.(jsonResponse({ employeeId: 3, month: '2026-12', weeklyHours: 37.5 }))
    await flushPromises()

    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2026-12')
    expect(wrapper.findAll('.target-value')[2]!.text()).toBe('37.5')
    expect(wrapper.get('[role="status"]').text()).toBe('Weekly hours saved for Alan Turing.')
  })

  it('retains deferred feedback across repeated navigation that ultimately fails', async () => {
    let resolveSave: ((response: Response) => void) | undefined
    let resolveSecondMonth: ((response: Response) => void) | undefined
    let resolveThirdMonth: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveSave = resolve
        }),
      )
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveSecondMonth = resolve
        }),
      )
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveThirdMonth = resolve
        }),
      )
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.findAll('.save-target')[2]!.trigger('click')
    await wrapper.get('.next-month').trigger('click')
    resolveSave?.(jsonResponse({ employeeId: 3, month: '2026-12', weeklyHours: 37.5 }))
    await flushPromises()
    await wrapper.get('#target-month').setValue('2027-02')
    resolveSecondMonth?.(jsonResponse({ ...currentMonthView, month: '2027-01' }))
    resolveThirdMonth?.(jsonResponse({ message: 'error' }, 500))
    await flushPromises()

    expect((wrapper.get('#target-month').element as HTMLInputElement).value).toBe('2026-12')
    expect(wrapper.get('[role="status"]').text()).toBe('Weekly hours saved for Alan Turing.')
  })

  it('retains feedback for concurrent row failures when navigation fails', async () => {
    let resolveFirstSave: ((response: Response) => void) | undefined
    let resolveSecondSave: ((response: Response) => void) | undefined
    let rejectMonthLoad: ((response: Response) => void) | undefined
    vi.mocked(fetch)
      .mockResolvedValueOnce(jsonResponse(currentMonthView))
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveFirstSave = resolve
        }),
      )
      .mockReturnValueOnce(
        new Promise((resolve) => {
          resolveSecondSave = resolve
        }),
      )
      .mockReturnValueOnce(
        new Promise((resolve) => {
          rejectMonthLoad = resolve
        }),
      )
    const wrapper = mount(WorkingTimeView)
    await flushPromises()

    await wrapper.findAll('.save-target')[1]!.trigger('click')
    await wrapper.findAll('.save-target')[2]!.trigger('click')
    await wrapper.get('.next-month').trigger('click')
    resolveFirstSave?.(jsonResponse({ message: 'first error' }, 500))
    resolveSecondSave?.(jsonResponse({ message: 'second error' }, 500))
    await flushPromises()
    expect(wrapper.find('[role="alert"]').exists()).toBe(false)

    rejectMonthLoad?.(jsonResponse({ message: 'error' }, 500))
    await flushPromises()

    expect(wrapper.findAll('[role="alert"]').map((alert) => alert.text())).toEqual(
      expect.arrayContaining([
        'The working time month could not be loaded.',
        'The weekly hours could not be saved.',
      ]),
    )
    expect(wrapper.findAll('[role="alert"]')).toHaveLength(3)
    expect(wrapper.findAll('.employee-card')[1]!.get('[role="alert"]').text()).toBe(
      'The weekly hours could not be saved.',
    )
    expect(wrapper.findAll('.employee-card')[2]!.get('[role="alert"]').text()).toBe(
      'The weekly hours could not be saved.',
    )
  })
})
