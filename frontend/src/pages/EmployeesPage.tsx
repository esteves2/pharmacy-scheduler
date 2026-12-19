import { useState, useEffect } from 'react'
import { employeeApi, absenceApi, ApiError } from '../api/client'
import type { EmployeeDetailDto, AbsenceResponse, AbsenceType, WorkingHoursResponse, FixedScheduleResponse } from '../api/types'
import { ABSENCE_META } from '../ui/absence'
import { useEscape } from '../ui/useEscape'

// --- Reduced working hours (decision 036) ---

const fmtDate = (iso: string) =>
  new Date(iso + 'T00:00:00').toLocaleDateString('pt-PT', { day: 'numeric', month: 'short', year: 'numeric' })

function WorkingHoursSection({ employeeId, onChanged }: { employeeId: number; onChanged: () => void }) {
  const [periods, setPeriods] = useState<WorkingHoursResponse[]>([])
  const [start, setStart]     = useState('')
  const [end, setEnd]         = useState('')
  const [hours, setHours]     = useState('30')
  const [note, setNote]       = useState('')
  const [busy, setBusy]       = useState(false)
  const [error, setError]     = useState<string | null>(null)

  const load = () => employeeApi.listWorkingHours(employeeId).then(setPeriods).catch(() => {})
  useEffect(() => { load() }, [employeeId]) // eslint-disable-line react-hooks/exhaustive-deps

  const add = async () => {
    setError(null)
    if (!start) { setError('Indique a data de início.'); return }
    const h = parseInt(hours, 10)
    if (Number.isNaN(h) || h < 4 || h > 40) { setError('Horas semanais entre 4 e 40.'); return }
    setBusy(true)
    try {
      await employeeApi.addWorkingHours(employeeId, {
        startDate: start, endDate: end || null, weeklyHours: h, note: note.trim() || null,
      })
      setStart(''); setEnd(''); setNote('')
      await load(); onChanged()
    } catch (e) {
      setError(e instanceof ApiError && e.status === 409
        ? 'Este período sobrepõe-se a outro já registado.'
        : e instanceof Error ? e.message : 'Erro desconhecido')
    } finally {
      setBusy(false)
    }
  }

  const remove = async (periodId: number) => {
    setBusy(true)
    try {
      await employeeApi.deleteWorkingHours(employeeId, periodId)
      await load(); onChanged()
    } finally {
      setBusy(false)
    }
  }

  const input = 'w-full border border-rule rounded px-2 py-1.5 text-sm focus:border-brand'
  return (
    <section>
      <h3 className="text-sm font-semibold text-ink mb-1">Horário reduzido</h3>
      <p className="text-xs text-ink-soft mb-3">
        Horas semanais abaixo de 40 durante um período (amamentação, part-time…). O gerador distribui
        essas horas pelos dias úteis e não usa a pessoa na abertura nem no fecho.
      </p>

      {periods.length === 0 ? (
        <p className="text-sm text-ink-soft px-1 mb-3">Sem períodos — 40h/semana.</p>
      ) : (
        <ul className="flex flex-col gap-2 mb-3">
          {periods.map(p => (
            <li key={p.id} className="flex items-start justify-between bg-indigo-50 rounded-lg px-3 py-2">
              <div className="text-sm">
                <div className="font-semibold text-indigo-800">{p.weeklyHours}h/semana</div>
                <div className="text-xs text-indigo-700">
                  {fmtDate(p.startDate)} → {p.endDate ? fmtDate(p.endDate) : 'sem fim'}
                </div>
                {p.note && <div className="text-xs text-ink-soft mt-0.5">{p.note}</div>}
              </div>
              <button type="button" disabled={busy} onClick={() => remove(p.id)}
                className="text-xs text-red-700 hover:underline disabled:opacity-50">Remover</button>
            </li>
          ))}
        </ul>
      )}

      <div className="grid grid-cols-2 gap-2 bg-paper rounded-lg p-3">
        <div>
          <label htmlFor="emp-1" className="block text-xs text-ink-soft mb-1">Início</label>
          <input id="emp-1" type="date" value={start} onChange={e => setStart(e.target.value)} className={input} />
        </div>
        <div>
          <label htmlFor="emp-2" className="block text-xs text-ink-soft mb-1">Fim (opcional)</label>
          <input id="emp-2" type="date" value={end} onChange={e => setEnd(e.target.value)} className={input} />
        </div>
        <div>
          <label htmlFor="emp-3" className="block text-xs text-ink-soft mb-1">Horas/semana</label>
          <input id="emp-3" type="number" min={4} max={40} value={hours} onChange={e => setHours(e.target.value)} className={input} />
        </div>
        <div>
          <label htmlFor="emp-4" className="block text-xs text-ink-soft mb-1">Nota</label>
          <input id="emp-4" type="text" value={note} onChange={e => setNote(e.target.value)} placeholder="Amamentação" className={input} />
        </div>
        {error && <p className="col-span-2 text-xs text-red-600">{error}</p>}
        <button type="button" disabled={busy} onClick={add}
          className="col-span-2 border border-indigo-300 text-indigo-700 text-sm font-medium py-1.5 rounded hover:bg-indigo-50 disabled:opacity-50">
          Adicionar período
        </button>
      </div>
    </section>
  )
}

// --- Fixed weekday schedule (decision 040) ---

function FixedScheduleSection({ employeeId, onChanged }: { employeeId: number; onChanged: () => void }) {
  const [periods, setPeriods] = useState<FixedScheduleResponse[]>([])
  const [start, setStart]     = useState('')
  const [end, setEnd]         = useState('')
  const [from, setFrom]       = useState('10:00')
  const [to, setTo]           = useState('18:00')
  const [note, setNote]       = useState('')
  const [busy, setBusy]       = useState(false)
  const [error, setError]     = useState<string | null>(null)

  const load = () => employeeApi.listFixedSchedule(employeeId).then(setPeriods).catch(() => {})
  useEffect(() => { load() }, [employeeId]) // eslint-disable-line react-hooks/exhaustive-deps

  const add = async () => {
    setError(null)
    if (!start) { setError('Indique a data de início.'); return }
    if (!from || !to || from >= to) { setError('A hora de saída tem de ser depois da de entrada.'); return }
    setBusy(true)
    try {
      await employeeApi.addFixedSchedule(employeeId, {
        startDate: start, endDate: end || null, startTime: from, endTime: to, note: note.trim() || null,
      })
      setStart(''); setEnd(''); setNote('')
      await load(); onChanged()
    } catch (e) {
      setError(e instanceof ApiError && e.status === 409
        ? 'Este período sobrepõe-se a outro já registado.'
        : e instanceof Error ? e.message : 'Erro desconhecido')
    } finally {
      setBusy(false)
    }
  }

  const remove = async (periodId: number) => {
    setBusy(true)
    try {
      await employeeApi.deleteFixedSchedule(employeeId, periodId)
      await load(); onChanged()
    } finally {
      setBusy(false)
    }
  }

  const input = 'w-full border border-rule rounded px-2 py-1.5 text-sm focus:border-brand'
  return (
    <section>
      <h3 className="text-sm font-semibold text-ink mb-1">Horário fixo</h3>
      <p className="text-xs text-ink-soft mb-3">
        O mesmo turno de segunda a sexta, sem fins de semana nem feriados. Se numa semana faltar
        farmacêutica na abertura ou no fecho, o gerador tira a pessoa do horário fixo nessa semana.
      </p>

      {periods.length === 0 ? (
        <p className="text-sm text-ink-soft px-1 mb-3">Sem horário fixo — entra na rotação normal.</p>
      ) : (
        <ul className="flex flex-col gap-2 mb-3">
          {periods.map(p => (
            <li key={p.id} className="flex items-start justify-between bg-sky-50 rounded-lg px-3 py-2">
              <div className="text-sm">
                <div className="font-semibold text-sky-800">{p.startTime}–{p.endTime}, seg–sex</div>
                <div className="text-xs text-sky-700">
                  {fmtDate(p.startDate)} → {p.endDate ? fmtDate(p.endDate) : 'sem fim'}
                </div>
                {p.note && <div className="text-xs text-ink-soft mt-0.5">{p.note}</div>}
              </div>
              <button type="button" disabled={busy} onClick={() => remove(p.id)}
                className="text-xs text-red-700 hover:underline disabled:opacity-50">Remover</button>
            </li>
          ))}
        </ul>
      )}

      <div className="grid grid-cols-2 gap-2 bg-paper rounded-lg p-3">
        <div>
          <label htmlFor="emp-5" className="block text-xs text-ink-soft mb-1">Início</label>
          <input id="emp-5" type="date" value={start} onChange={e => setStart(e.target.value)} className={input} />
        </div>
        <div>
          <label htmlFor="emp-6" className="block text-xs text-ink-soft mb-1">Fim (opcional)</label>
          <input id="emp-6" type="date" value={end} onChange={e => setEnd(e.target.value)} className={input} />
        </div>
        <div>
          <label htmlFor="emp-7" className="block text-xs text-ink-soft mb-1">Entrada</label>
          <input id="emp-7" type="time" step={1800} value={from} onChange={e => setFrom(e.target.value)} className={input} />
        </div>
        <div>
          <label htmlFor="emp-8" className="block text-xs text-ink-soft mb-1">Saída</label>
          <input id="emp-8" type="time" step={1800} value={to} onChange={e => setTo(e.target.value)} className={input} />
        </div>
        <div className="col-span-2">
          <label htmlFor="emp-9" className="block text-xs text-ink-soft mb-1">Nota</label>
          <input id="emp-9" type="text" value={note} onChange={e => setNote(e.target.value)} className={input} />
        </div>
        {error && <p className="col-span-2 text-xs text-red-600">{error}</p>}
        <button type="button" disabled={busy} onClick={add}
          className="col-span-2 border border-sky-300 text-sky-700 text-sm font-medium py-1.5 rounded hover:bg-sky-50 disabled:opacity-50">
          Adicionar horário fixo
        </button>
      </div>
    </section>
  )
}

interface SlideOverProps {
  employee: EmployeeDetailDto
  onSave: (updated: EmployeeDetailDto) => void
  onClose: () => void
  onWorkingHoursChanged: () => void
}

function SlideOver({ employee, onSave, onClose, onWorkingHoursChanged }: SlideOverProps) {
  useEscape(onClose)
  const [name, setName]                   = useState(employee.name)
  const [role, setRole]                   = useState<'F' | 'T'>(employee.role)
  const [phone, setPhone]                 = useState(employee.phone ?? '')
  const [email, setEmail]                 = useState(employee.email ?? '')
  const [notes, setNotes]                 = useState(employee.notes ?? '')
  const [birthday, setBirthday]           = useState(employee.birthday ?? '')
  const [remaining, setRemaining]         = useState(String(employee.holidaysRemaining))
  const [saving, setSaving]               = useState(false)
  const [error, setError]                 = useState<string | null>(null)

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    const remainingDays = parseInt(remaining, 10)
    if (Number.isNaN(remainingDays)) { setError('Dias de férias restantes inválidos.'); return }
    setSaving(true)
    setError(null)
    try {
      const updated = await employeeApi.update(employee.id, {
        ...employee,
        name,
        role,
        phone: phone.trim() || null,
        email: email.trim() || null,
        notes: notes.trim() || null,
        birthday: birthday.trim() || null,
        holidaysRemaining: remainingDays,
      })
      onSave(updated)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Erro desconhecido')
    } finally {
      setSaving(false)
    }
  }

  return (
    <>
      <div className="fixed inset-0 bg-black/20 z-40" onClick={onClose} aria-hidden="true" />
      <div role="dialog" aria-modal="true" aria-label={`Editar ${employee.name}`}
        className="fixed right-0 top-0 h-full w-96 bg-white shadow-xl z-50 flex flex-col overflow-y-auto overscroll-contain">
        <div className="flex items-center justify-between px-6 py-4 border-b border-rule sticky top-0 bg-white">
          <h2 className="text-base font-semibold text-ink">Editar funcionário</h2>
          <button onClick={onClose} aria-label="Fechar" className="text-ink-soft hover:text-ink text-xl leading-none w-8 h-8 rounded">×</button>
        </div>

        <form onSubmit={handleSubmit} className="flex flex-col gap-5 px-6 py-6 flex-1">

          {/* Identity */}
          <section>
            <h3 className="text-sm font-semibold text-ink mb-3">Identificação</h3>
            <div className="flex flex-col gap-3">
              <div>
                <label htmlFor="emp-10" className="block text-xs font-medium text-ink-soft mb-1">Nome</label>
                <input id="emp-10"
                  type="text"
                  value={name}
                  onChange={e => setName(e.target.value)}
                  required
                  className="w-full border border-rule rounded px-3 py-2 text-sm focus:border-brand"
                />
              </div>
              <div>
                <label htmlFor="emp-11" className="block text-xs font-medium text-ink-soft mb-1">Função</label>
                <select id="emp-11"
                  value={role}
                  onChange={e => setRole(e.target.value as 'F' | 'T')}
                  className="w-full border border-rule rounded px-3 py-2 text-sm focus:border-brand"
                >
                  <option value="F">Farmacêutica (F)</option>
                  <option value="T">Técnica (T)</option>
                </select>
              </div>
              <div>
                <label htmlFor="emp-12" className="block text-xs font-medium text-ink-soft mb-1">Data de nascimento</label>
                <input id="emp-12"
                  type="date"
                  value={birthday}
                  onChange={e => setBirthday(e.target.value)}
                  className="w-full border border-rule rounded px-3 py-2 text-sm focus:border-brand"
                />
              </div>
            </div>
          </section>

          {/* Contacts */}
          <section>
            <h3 className="text-sm font-semibold text-ink mb-3">Contactos</h3>
            <div className="flex flex-col gap-3">
              <div>
                <label htmlFor="emp-13" className="block text-xs font-medium text-ink-soft mb-1">Telemóvel</label>
                <input id="emp-13"
                  type="tel"
                  inputMode="tel"
                  autoComplete="off"
                  value={phone}
                  onChange={e => setPhone(e.target.value)}
                  placeholder="+351 912 345 678"
                  className="w-full border border-rule rounded px-3 py-2 text-sm focus:border-brand"
                />
              </div>
              <div>
                <label htmlFor="emp-14" className="block text-xs font-medium text-ink-soft mb-1">Email</label>
                <input id="emp-14"
                  type="email"
                  autoComplete="off"
                  spellCheck={false}
                  value={email}
                  onChange={e => setEmail(e.target.value)}
                  placeholder="nome@exemplo.pt"
                  className="w-full border border-rule rounded px-3 py-2 text-sm focus:border-brand"
                />
              </div>
            </div>
          </section>

          {/* Holiday balance */}
          <section>
            <h3 className="text-sm font-semibold text-ink mb-3">Férias</h3>
            <div className="flex items-center justify-between bg-paper rounded-lg px-4 py-3">
              <span className="text-sm text-ink-soft">Dias usados este ano</span>
              <span className="text-sm font-semibold text-ink">
                {employee.holidaysUsed} / 22
              </span>
            </div>
            <div className="flex items-center justify-between px-4 py-2">
              <label htmlFor="holidays-remaining" className="text-sm text-ink-soft">Dias restantes</label>
              <input
                id="holidays-remaining"
                type="number"
                value={remaining}
                onChange={e => setRemaining(e.target.value)}
                className={`w-20 border border-rule rounded px-2 py-1 text-sm text-right font-semibold focus:border-brand ${parseInt(remaining, 10) <= 0 ? 'text-red-700' : 'text-ink'}`}
              />
            </div>
            <p className="text-xs text-ink-soft px-4">
              Pode ajustar à mão (ex.: dias transitados do ano anterior). As férias marcadas depois
              continuam a descontar a partir deste valor.
            </p>
          </section>

          <WorkingHoursSection employeeId={employee.id} onChanged={onWorkingHoursChanged} />

          <FixedScheduleSection employeeId={employee.id} onChanged={onWorkingHoursChanged} />

          {/* Notes */}
          <section>
            <h3 className="text-sm font-semibold text-ink mb-3">Notas</h3>
            <textarea
              aria-label="Notas"
              value={notes}
              onChange={e => setNotes(e.target.value)}
              rows={4}
              placeholder="Ex.: contrato termina em dezembro, prefere manhãs…"
              className="w-full border border-rule rounded px-3 py-2 text-sm focus:border-brand resize-none"
            />
          </section>

          {error && (
            <p className="text-sm text-red-600 bg-red-50 border border-red-200 rounded px-3 py-2">{error}</p>
          )}

          <div className="flex gap-2 mt-auto pt-2">
            <button
              type="submit"
              disabled={saving}
              className="flex-1 bg-brand text-white text-sm font-medium py-2 rounded hover:bg-brand-dark disabled:opacity-50"
            >
              {saving ? 'A guardar…' : 'Guardar'}
            </button>
            <button
              type="button"
              onClick={onClose}
              className="flex-1 border border-rule text-ink text-sm font-medium py-2 rounded hover:bg-paper"
            >
              Cancelar
            </button>
          </div>
        </form>
      </div>
    </>
  )
}

// --- Status derivation from absences ---

type StatusKey = 'AVAILABLE' | AbsenceType

const STATUS_STYLES: Record<StatusKey, { label: string; bg: string; text: string; dot: string }> = {
  AVAILABLE:  { label: 'Disponível',  bg: 'bg-emerald-50', text: 'text-emerald-700', dot: 'bg-emerald-500' },
  // Absence types share the app-wide palette (decision 041).
  ...Object.fromEntries((Object.keys(ABSENCE_META) as AbsenceType[]).map(t =>
    [t, { label: ABSENCE_META[t].label, bg: ABSENCE_META[t].tint, text: ABSENCE_META[t].text, dot: ABSENCE_META[t].dot }])) as
    Record<AbsenceType, { label: string; bg: string; text: string; dot: string }>,
}

const pad = (n: number) => String(n).padStart(2, '0')
const isoDate = (d: Date) => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
const shortDate = (dateStr: string) =>
  new Date(dateStr + 'T00:00:00').toLocaleDateString('pt-PT', { day: 'numeric', month: 'short' })

interface EmployeeStatus {
  today: AbsenceType | null
  upcoming: { type: AbsenceType; start: string } | null
}

function deriveStatus(empId: number, absences: AbsenceResponse[], todayStr: string): EmployeeStatus {
  const mine = absences.filter(a => a.employee.id === empId)
  const current = mine.find(a => a.startDate <= todayStr && todayStr <= a.endDate)
  if (current) return { today: current.type, upcoming: null }
  const next = mine
    .filter(a => a.startDate > todayStr)
    .sort((a, b) => a.startDate.localeCompare(b.startDate))[0]
  return { today: null, upcoming: next ? { type: next.type, start: next.startDate } : null }
}

function StatusPill({ status }: { status: EmployeeStatus }) {
  const key: StatusKey = status.today ?? 'AVAILABLE'
  const s = STATUS_STYLES[key]
  return (
    <span className={`inline-flex items-center gap-1.5 text-xs font-medium px-2.5 py-1 rounded-full ${s.bg} ${s.text}`}>
      <span className={`w-1.5 h-1.5 rounded-full ${s.dot}`} />
      {s.label}
    </span>
  )
}

export default function EmployeesPage() {
  const [employees, setEmployees] = useState<EmployeeDetailDto[]>([])
  const [absences,  setAbsences]  = useState<AbsenceResponse[]>([])
  const [loading, setLoading]     = useState(false)
  const [error, setError]         = useState<string | null>(null)
  const [editing, setEditing]     = useState<EmployeeDetailDto | null>(null)

  useEffect(() => {
    setLoading(true)
    employeeApi.list()
      .then(setEmployees)
      .catch(e => setError(e instanceof Error ? e.message : 'Erro desconhecido'))
      .finally(() => setLoading(false))

    const today = new Date()
    const horizon = new Date(today)
    horizon.setDate(today.getDate() + 14)
    absenceApi.list(isoDate(today), isoDate(horizon))
      .then(setAbsences)
      .catch(() => {/* status is a non-critical enrichment; fail silently */})
  }, [])

  const handleSave = (updated: EmployeeDetailDto) => {
    setEmployees(prev => prev.map(e => e.id === updated.id ? updated : e))
    setEditing(null)
  }

  // Reduced-hours periods change the card's weekly hours, so refresh the list.
  const refreshEmployees = () => {
    employeeApi.list().then(setEmployees).catch(() => {})
  }

  const todayStr = isoDate(new Date())

  return (
    <div className="p-8 max-w-5xl mx-auto">
      <h1 className="text-2xl font-semibold text-ink mb-6">Funcionários</h1>

      {error && (
        <p className="text-sm text-red-600 mb-4 bg-red-50 border border-red-200 rounded px-3 py-2">{error}</p>
      )}

      {loading ? (
        <p className="text-sm text-ink-soft">A carregar…</p>
      ) : (
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
          {employees.map(emp => {
            const status = deriveStatus(emp.id, absences, todayStr)
            const upcomingLabel = status.upcoming
              ? `${STATUS_STYLES[status.upcoming.type].label} a partir de ${shortDate(status.upcoming.start)}`
              : null
            return (
              <button
                key={emp.id}
                onClick={() => setEditing(emp)}
                className="group text-left bg-white border border-rule rounded-lg p-4 hover:border-brand/40 transition-colors flex flex-col gap-3"
              >
                <div className="flex items-start justify-between gap-2">
                  <span className="text-base font-semibold text-ink leading-tight">{emp.name}</span>
                  <span className={`text-xs px-2 py-0.5 rounded-full font-medium shrink-0 ${emp.role === 'F' ? 'bg-brand-faint text-brand-dark' : 'bg-slate-100 text-slate-700'}`}>
                    {emp.role === 'F' ? 'Farmacêutica' : 'Técnica'}
                  </span>
                </div>

                <div className="flex flex-col gap-1">
                  <div className="flex items-center gap-2 flex-wrap">
                    <StatusPill status={status} />
                    {emp.weeklyHours < 40 && (
                      <span className="text-xs font-medium px-2 py-1 rounded-full bg-gray-100 text-ink"
                            title="Horário reduzido">
                        {emp.weeklyHours}h/sem
                      </span>
                    )}
                    {emp.fixedShift && (
                      <span className="text-xs font-medium px-2 py-1 rounded-full bg-gray-100 text-ink"
                            title="Horário fixo, segunda a sexta">
                        {emp.fixedShift.replace('-', '–')}
                      </span>
                    )}
                  </div>
                  {upcomingLabel && (
                    <span className="text-xs text-ink-soft pl-0.5">{upcomingLabel}</span>
                  )}
                </div>

                <div className="mt-auto pt-3 border-t border-rule flex items-center justify-between">
                  <span className="text-xs text-ink-soft">Férias restantes</span>
                  <span className={`text-sm font-semibold ${emp.holidaysRemaining <= 0 ? 'text-red-600' : 'text-ink'}`}>
                    {emp.holidaysRemaining}<span className="text-xs font-normal text-ink-soft"> / 22</span>
                  </span>
                </div>
              </button>
            )
          })}
        </div>
      )}

      {editing && (
        <SlideOver
          employee={editing}
          onSave={handleSave}
          onClose={() => setEditing(null)}
          onWorkingHoursChanged={refreshEmployees}
        />
      )}
    </div>
  )
}
