export interface EmployeeTarget {
  id: number
  firstName: string
  lastName: string
  weeklyHours: number | null
}

export interface MonthView {
  month: string
  editable: boolean
  employees: EmployeeTarget[]
}

export interface MonthlyWorkingTimeTarget {
  employeeId: number
  month: string
  weeklyHours: number
}

const monthViewsUrl = '/api/monthly-working-time-targets'

async function readResponse<T>(response: Response): Promise<T> {
  if (!response.ok) {
    throw new Error(`Request failed (${response.status})`)
  }

  return response.json() as Promise<T>
}

export async function getMonthView(month?: string): Promise<MonthView> {
  const url =
    month === undefined
      ? monthViewsUrl
      : `${monthViewsUrl}?month=${encodeURIComponent(month)}`
  const response = await fetch(url)
  return readResponse<MonthView>(response)
}

export async function saveMonthlyWorkingTimeTarget(
  employeeId: number,
  month: string,
  weeklyHours: number,
): Promise<MonthlyWorkingTimeTarget> {
  const response = await fetch(
    `/api/employees/${employeeId}/monthly-working-time-targets/${encodeURIComponent(month)}`,
    {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ weeklyHours }),
    },
  )
  return readResponse<MonthlyWorkingTimeTarget>(response)
}

export async function removeMonthlyWorkingTimeTarget(
  employeeId: number,
  month: string,
): Promise<void> {
  const response = await fetch(
    `/api/employees/${employeeId}/monthly-working-time-targets/${encodeURIComponent(month)}`,
    { method: 'DELETE' },
  )
  if (!response.ok) {
    throw new Error(`Request failed (${response.status})`)
  }
}
