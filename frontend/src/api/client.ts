import type {
  WeekSummaryResponse,
  WeekResponse,
  WeekWriteRequest,
  EmployeeDetailDto,
  WorkingHoursResponse,
  WorkingHoursRequest,
  FixedScheduleResponse,
  FixedScheduleRequest,
  AbsenceResponse,
  AbsenceRequest,
  HolidayResponse,
  HolidayRequest,
} from './types'

/** An HTTP error with the server's message in Portuguese, or a plain fallback by status. */
export class ApiError extends Error {
  constructor(public status: number, message: string) {
    super(message)
  }
}

const FALLBACK: Record<number, string> = {
  400: 'Os dados não são válidos. Verifique os campos e tente outra vez.',
  404: 'Não encontrado. Pode ter sido apagado entretanto; recarregue a página.',
  409: 'Já existe um registo que entra em conflito com este.',
  422: 'O horário tem erros que impedem esta ação.',
  500: 'Erro no servidor. Tente outra vez; se repetir, reinicie a aplicação.',
}

async function request<T>(url: string, options?: RequestInit): Promise<T> {
  let res: Response
  try {
    res = await fetch(url, {
      headers: { 'Content-Type': 'application/json' },
      ...options,
    })
  } catch {
    throw new ApiError(0, 'Sem ligação à aplicação. Confirme que a Farmacia Scheduler está aberta.')
  }
  if (!res.ok) {
    let message = ''
    try {
      const body = await res.json()
      message = typeof body?.message === 'string' ? body.message : ''
    } catch { /* not JSON */ }
    throw new ApiError(res.status, message || FALLBACK[res.status] || `Erro ${res.status}.`)
  }
  if (res.status === 204) return undefined as T
  return res.json() as Promise<T>
}

// --- Schedule ---

export const scheduleApi = {
  listByMonth: (year: number, month: number) =>
    request<WeekSummaryResponse[]>(`/api/schedules/weeks?year=${year}&month=${month}`),

  getWeek: (isoYear: number, isoWeek: number) =>
    request<WeekResponse>(`/api/schedules/weeks/${isoYear}/${isoWeek}`),

  generate: (isoYear: number, isoWeek: number) =>
    request<WeekResponse>(`/api/schedules/weeks/${isoYear}/${isoWeek}/generate`, { method: 'POST' }),

  save: (isoYear: number, isoWeek: number, body: WeekWriteRequest) =>
    request<WeekResponse>(`/api/schedules/weeks/${isoYear}/${isoWeek}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),

  publish: (isoYear: number, isoWeek: number) =>
    request<WeekResponse>(`/api/schedules/weeks/${isoYear}/${isoWeek}/publish`, { method: 'POST' }),

  regenerate: (isoYear: number, isoWeek: number) =>
    request<WeekResponse>(`/api/schedules/weeks/${isoYear}/${isoWeek}/regenerate`, { method: 'POST' }),

  replan: (isoYear: number, isoWeek: number) =>
    request<WeekResponse>(`/api/schedules/weeks/${isoYear}/${isoWeek}/replan`, { method: 'POST' }),

  delete: (isoYear: number, isoWeek: number) =>
    request<void>(`/api/schedules/weeks/${isoYear}/${isoWeek}`, { method: 'DELETE' }),
}

// --- Employees ---

export const employeeApi = {
  list: () =>
    request<EmployeeDetailDto[]>('/api/employees'),

  get: (id: number) =>
    request<EmployeeDetailDto>(`/api/employees/${id}`),

  update: (id: number, body: EmployeeDetailDto) =>
    request<EmployeeDetailDto>(`/api/employees/${id}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),

  listWorkingHours: (id: number) =>
    request<WorkingHoursResponse[]>(`/api/employees/${id}/working-hours`),

  addWorkingHours: (id: number, body: WorkingHoursRequest) =>
    request<WorkingHoursResponse>(`/api/employees/${id}/working-hours`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  deleteWorkingHours: (id: number, periodId: number) =>
    request<void>(`/api/employees/${id}/working-hours/${periodId}`, { method: 'DELETE' }),

  listFixedSchedule: (id: number) =>
    request<FixedScheduleResponse[]>(`/api/employees/${id}/fixed-schedule`),

  addFixedSchedule: (id: number, body: FixedScheduleRequest) =>
    request<FixedScheduleResponse>(`/api/employees/${id}/fixed-schedule`, {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  deleteFixedSchedule: (id: number, periodId: number) =>
    request<void>(`/api/employees/${id}/fixed-schedule/${periodId}`, { method: 'DELETE' }),
}

// --- Absences ---

export const absenceApi = {
  list: (from: string, to: string) =>
    request<AbsenceResponse[]>(`/api/absences?from=${from}&to=${to}`),

  create: (body: AbsenceRequest) =>
    request<AbsenceResponse>('/api/absences', {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  update: (id: number, body: AbsenceRequest) =>
    request<AbsenceResponse>(`/api/absences/${id}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),

  delete: (id: number) =>
    request<void>(`/api/absences/${id}`, { method: 'DELETE' }),
}

// --- Holidays ---

export const holidayApi = {
  list: (year: number) =>
    request<HolidayResponse[]>(`/api/holidays?year=${year}`),

  create: (body: HolidayRequest) =>
    request<HolidayResponse>('/api/holidays', {
      method: 'POST',
      body: JSON.stringify(body),
    }),

  update: (id: number, body: HolidayRequest) =>
    request<HolidayResponse>(`/api/holidays/${id}`, {
      method: 'PUT',
      body: JSON.stringify(body),
    }),

  delete: (id: number) =>
    request<void>(`/api/holidays/${id}`, { method: 'DELETE' }),
}
