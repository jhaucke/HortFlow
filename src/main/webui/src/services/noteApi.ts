export interface Note {
  id: number
  text: string
  createdAt: string
}

const notesUrl = '/api/notes'

async function readResponse(response: Response): Promise<Note | Note[]> {
  if (!response.ok) {
    throw new Error(`Request failed (${response.status})`)
  }

  return response.json()
}

export async function listNotes(): Promise<Note[]> {
  const response = await fetch(notesUrl)
  return (await readResponse(response)) as Note[]
}

export async function createNote(text: string): Promise<Note> {
  const response = await fetch(notesUrl, {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
    },
    body: JSON.stringify({ text }),
  })

  return (await readResponse(response)) as Note
}
