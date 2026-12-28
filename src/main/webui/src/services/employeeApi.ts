export interface Employee {
  id: number
  firstName: string
  lastName: string
}

const employeesUrl = '/api/employees'

async function readResponse(response: Response): Promise<Employee | Employee[]> {
  if (!response.ok) {
    throw new Error(`Request failed (${response.status})`)
  }

  return response.json()
}

export async function listEmployees(): Promise<Employee[]> {
  const response = await fetch(employeesUrl)
  return (await readResponse(response)) as Employee[]
}

export async function createEmployee(
  firstName: string,
  lastName: string,
): Promise<Employee> {
  const response = await fetch(employeesUrl, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({ firstName, lastName }),
  })

  return (await readResponse(response)) as Employee
}
