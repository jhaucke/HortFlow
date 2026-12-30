export interface Employee {
  id: number
  firstName: string
  lastName: string
}

export type EmployeeName = Pick<Employee, 'firstName' | 'lastName'>

const employeesUrl = '/api/employees'

async function readResponse<T>(response: Response): Promise<T> {
  if (!response.ok) {
    throw new Error(`Request failed (${response.status})`)
  }

  return response.json() as Promise<T>
}

export async function listEmployees(): Promise<Employee[]> {
  const response = await fetch(employeesUrl)
  return readResponse<Employee[]>(response)
}

export async function createEmployee(name: EmployeeName): Promise<Employee> {
  const response = await fetch(employeesUrl, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(name),
  })

  return readResponse<Employee>(response)
}

export async function updateEmployee(id: number, name: EmployeeName): Promise<Employee> {
  const response = await fetch(`${employeesUrl}/${id}`, {
    method: 'PUT',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify(name),
  })

  return readResponse<Employee>(response)
}

export class EmployeeRequestError extends Error {
  constructor(readonly status: number) {
    super(`Request failed (${status})`)
  }
}

export async function deleteEmployee(id: number): Promise<void> {
  const response = await fetch(`${employeesUrl}/${id}`, { method: 'DELETE' })
  if (!response.ok) {
    throw new EmployeeRequestError(response.status)
  }
}
