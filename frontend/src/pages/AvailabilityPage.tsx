import { useState, useEffect, useCallback } from 'react'
import { employeeApi, absenceApi, holidayApi } from '../api/client'
import type { EmployeeDetailDto, AbsenceResponse, AbsenceType } from '../api/types'
import AbsenceModal from '../components/availability/AbsenceModal'
import { ABSENCE_META, ABSENCE_TYPES, HOLIDAY_TEXT } from '../ui/absence'
import { isoDate, todayIso } from '../ui/dates'

const MONTH_NAMES = [
  'Janeiro', 'Fevereiro', 'Março', 'Abril', 'Maio', 'Junho',
  'Julho', 'Agosto', 'Setembro', 'Outubro', 'Novembro', 'Dezembro',
]
const WEEKDAY_LETTER = ['D', 'S', 'T', 'Q', 'Q', 'S', 'S']
const WEEKDAY_NAME = ['domingo', 'segunda', 'terça', 'quarta', 'quinta', 'sexta', 'sábado']
const NAME_W = 140
/** Narrowest a day column gets; past that the grid scrolls sideways instead of clipping. */
const DAY_MIN_W = 26

function monthDays(year: number, month: number): string[] {
  const days: string[] = []
  const d = new Date(year, month - 1, 1)
  while (d.getMonth() === month - 1) {
    days.push(isoDate(d))
    d.setDate(d.getDate() + 1)
  }
  return days
}

const dow = (dateStr: string) => new Date(dateStr + 'T00:00:00').getDay()
const isWeekend = (dateStr: string) => dow(dateStr) === 0 || dow(dateStr) === 6
const clamp = (v: string, min: string, max: string) => (v < min ? min : v > max ? max : v)
const fmt = (iso: string) =>
  new Date(iso + 'T00:00:00').toLocaleDateString('pt-PT', { day: 'numeric', month: 'short' })

/** Adjacent absences of the same type and person are drawn as one bar; each keeps its records. */
interface Bar { first: AbsenceResponse; parts: AbsenceResponse[]; start: string; end: string }

function mergeAbsences(raw: AbsenceResponse[]): Bar[] {
  const groups: Record<string, AbsenceResponse[]> = {}
  for (const a of raw) (groups[`${a.employee.id}|${a.type}`] ??= []).push(a)
  const bars: Bar[] = []
  for (const group of Object.values(groups)) {
    const sorted = [...group].sort((a, b) => a.startDate.localeCompare(b.startDate))
    let cur: Bar = { first: sorted[0], parts: [sorted[0]], start: sorted[0].startDate, end: sorted[0].endDate }
    for (const next of sorted.slice(1)) {
      const after = new Date(cur.end + 'T00:00:00')
      after.setDate(after.getDate() + 1)
      if (next.startDate <= isoDate(after)) {
        cur.parts.push(next)
        if (next.endDate > cur.end) cur.end = next.endDate
      } else {
        bars.push(cur)
        cur = { first: next, parts: [next], start: next.startDate, end: next.endDate }
      }
    }
    bars.push(cur)
  }
  return bars
}

interface BarProps { bar: Bar; days: string[]; onOpen: (absence: AbsenceResponse) => void }

function AbsenceBar({ bar, days, onOpen }: BarProps) {
  const first = days[0], last = days[days.length - 1]
  const startIdx = days.indexOf(clamp(bar.start, first, last))
  const endIdx   = days.indexOf(clamp(bar.end, first, last))
  if (startIdx === -1 || endIdx === -1) return null
  const n = days.length
  const meta = ABSENCE_META[bar.first.type]
  const range = bar.start === bar.end ? fmt(bar.start) : `${fmt(bar.start)} a ${fmt(bar.end)}`

  // A merged bar can hold several records: open the one under the click.
  const handleClick = (e: React.MouseEvent<HTMLButtonElement>) => {
    e.stopPropagation()
    if (bar.parts.length === 1) { onOpen(bar.first); return }
    const rect = e.currentTarget.getBoundingClientRect()
    const span = endIdx - startIdx + 1
    const date = days[startIdx + Math.min(span - 1, Math.floor(((e.clientX - rect.left) / rect.width) * span))]
    onOpen(bar.parts.find(p => p.startDate <= date && date <= p.endDate) ?? bar.first)
  }

  return (
    <button
      type="button"
      onClick={handleClick}
      aria-label={`${bar.first.employee.name}: ${meta.label}, ${range}. Editar`}
      title={`${meta.label}${bar.first.note ? `: ${bar.first.note}` : ''} (${range})`}
      style={{ left: `calc(${(startIdx / n) * 100}% + 2px)`, width: `calc(${((endIdx - startIdx + 1) / n) * 100}% - 4px)` }}
      className={`absolute top-1/2 -translate-y-1/2 h-8 ${meta.bar} rounded-md flex items-center px-2 hover:brightness-110 transition-[filter] overflow-hidden z-10`}
    >
      <span className="text-xs font-medium truncate select-none">{meta.label}</span>
    </button>
  )
}

type ModalState =
  | { kind: 'new'; employee: EmployeeDetailDto | null; date: string }
  | { kind: 'edit'; absence: AbsenceResponse }

export default function AvailabilityPage() {
  const now = new Date()
  const [year, setYear]           = useState(now.getFullYear())
  const [month, setMonth]         = useState(now.getMonth() + 1)
  const [employees, setEmployees] = useState<EmployeeDetailDto[]>([])
  const [absences, setAbsences]   = useState<AbsenceResponse[]>([])
  const [holidays, setHolidays]   = useState<Record<string, string>>({})
  const [loading, setLoading]     = useState(false)
  const [error, setError]         = useState<string | null>(null)
  const [modal, setModal]         = useState<ModalState | null>(null)
  const today = todayIso()

  const prev = () => month === 1 ? (setYear(y => y - 1), setMonth(12)) : setMonth(m => m - 1)
  const next = () => month === 12 ? (setYear(y => y + 1), setMonth(1)) : setMonth(m => m + 1)

  const load = useCallback(async () => {
    setLoading(true)
    setError(null)
    try {
      const mm   = String(month).padStart(2, '0')
      const last = new Date(year, month, 0).getDate()
      const [emps, abs, hols] = await Promise.all([
        employeeApi.list(),
        absenceApi.list(`${year}-${mm}-01`, `${year}-${mm}-${String(last).padStart(2, '0')}`),
        holidayApi.list(year),
      ])
      setEmployees(emps)
      setAbsences(abs)
      const map: Record<string, string> = {}
      hols.forEach(h => { map[h.date] = h.closed ? `${h.name} (farmácia fechada)` : h.name })
      setHolidays(map)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Erro desconhecido')
    } finally {
      setLoading(false)
    }
  }, [year, month])

  useEffect(() => { load() }, [load])

  const handleSave = async (employeeId: number, startDate: string, endDate: string, type: AbsenceType, note: string | null) => {
    const body = { employeeId, startDate, endDate, type, note }
    if (modal?.kind === 'edit') await absenceApi.update(modal.absence.id, body)
    else await absenceApi.create(body)
    setModal(null)
    load()
  }

  const handleDelete = async () => {
    if (modal?.kind !== 'edit') return
    await absenceApi.delete(modal.absence.id)
    setModal(null)
    load()
  }

  const days = monthDays(year, month)
  const barsByEmployee: Record<number, Bar[]> = {}
  for (const bar of mergeAbsences(absences)) (barsByEmployee[bar.first.employee.id] ??= []).push(bar)

  const columnTint = (d: string) => holidays[d] ? 'bg-orange-50' : isWeekend(d) ? 'bg-paper' : ''

  return (
    <div className="p-6 flex flex-col h-full min-w-[720px]">
      <div className="flex items-center gap-3 mb-4">
        <button onClick={prev} aria-label="Mês anterior"
          className="w-9 h-9 flex items-center justify-center rounded-full hover:bg-black/5 text-ink-soft text-xl">‹</button>
        <h1 className="text-xl font-semibold w-48 text-center text-ink">{MONTH_NAMES[month - 1]} {year}</h1>
        <button onClick={next} aria-label="Mês seguinte"
          className="w-9 h-9 flex items-center justify-center rounded-full hover:bg-black/5 text-ink-soft text-xl">›</button>
        <button onClick={() => setModal({ kind: 'new', employee: null, date: today })}
          className="ml-auto px-4 py-2 bg-brand text-white text-sm font-medium rounded-lg hover:bg-brand-dark">
          Adicionar ausência
        </button>
      </div>

      <div className="flex flex-wrap gap-x-5 gap-y-2 mb-4" aria-label="Legenda">
        {ABSENCE_TYPES.map(type => (
          <div key={type} className="flex items-center gap-2">
            <span className={`w-3 h-3 rounded ${ABSENCE_META[type].dot}`} aria-hidden="true" />
            <span className="text-sm text-ink-soft">{ABSENCE_META[type].label}</span>
          </div>
        ))}
        <div className="flex items-center gap-2">
          <span className="w-3 h-3 rounded bg-orange-100 border border-orange-300" aria-hidden="true" />
          <span className="text-sm text-ink-soft">Feriado</span>
        </div>
      </div>

      {error && <p role="alert" className="text-sm text-red-700 mb-4 bg-red-50 border border-red-200 rounded px-3 py-2">{error}</p>}
      {loading && <p className="text-sm text-ink-soft">A carregar…</p>}

      {!loading && (
        <div className="flex-1 rounded-lg border border-rule bg-white overflow-x-auto">
         <div className="flex flex-col h-full" style={{ minWidth: NAME_W + days.length * DAY_MIN_W }}>
          <div className="flex border-b border-rule bg-paper shrink-0">
            <div className="sticky left-0 z-20 bg-paper shrink-0 border-r border-rule px-3 py-3 text-sm font-medium text-ink-soft" style={{ width: NAME_W }}>
              Funcionário
            </div>
            <div className="flex flex-1">
              {days.map(d => {
                const holiday = holidays[d]
                const isToday = d === today
                return (
                  <div key={d} className={`flex-1 py-2 text-center ${columnTint(d)}`}
                    title={holiday ? `Feriado: ${holiday}` : WEEKDAY_NAME[dow(d)]}>
                    <div className={`text-[13px] font-semibold mx-auto w-6 h-6 flex items-center justify-center rounded-full
                      ${isToday ? 'bg-brand text-white' : holiday ? HOLIDAY_TEXT : isWeekend(d) ? 'text-ink-soft' : 'text-ink'}`}>
                      {Number(d.slice(8, 10))}
                    </div>
                    <div className={`text-xs mt-0.5 ${holiday ? HOLIDAY_TEXT + ' font-semibold' : 'text-ink-soft'}`}>
                      {holiday ? 'F' : WEEKDAY_LETTER[dow(d)]}
                    </div>
                  </div>
                )
              })}
            </div>
          </div>

          <div className="flex-1 flex flex-col">
            {employees.map(emp => (
              <div key={emp.id} className="flex-1 flex border-b border-rule last:border-b-0 min-h-[44px]">
                <div className="sticky left-0 z-20 bg-white shrink-0 border-r border-rule px-3 flex flex-col justify-center" style={{ width: NAME_W }}>
                  <div className="text-sm font-medium text-ink">{emp.name}</div>
                  <div className="text-xs text-ink-soft">{emp.role === 'F' ? 'Farmacêutica' : 'Técnica'}</div>
                </div>
                <div className="relative flex-1">
                  <div className="absolute inset-0 flex">
                    {days.map(d => (
                      <div key={d}
                        className={`flex-1 h-full cursor-pointer hover:bg-brand-faint ${columnTint(d)}`}
                        onClick={() => setModal({ kind: 'new', employee: emp, date: d })}
                        title={`Nova ausência para ${emp.name} a ${fmt(d)}`} />
                    ))}
                  </div>
                  {(barsByEmployee[emp.id] ?? []).map(bar => (
                    <AbsenceBar key={bar.first.id} bar={bar} days={days}
                      onOpen={absence => setModal({ kind: 'edit', absence })} />
                  ))}
                </div>
              </div>
            ))}
          </div>
         </div>
        </div>
      )}

      {modal && (
        <AbsenceModal
          employees={employees}
          employee={modal.kind === 'new' ? modal.employee : null}
          initial={modal.kind === 'edit' ? modal.absence : null}
          defaultStart={modal.kind === 'new' ? modal.date : ''}
          defaultEnd={modal.kind === 'new' ? modal.date : ''}
          onSave={handleSave}
          onDelete={modal.kind === 'edit' ? handleDelete : undefined}
          onCancel={() => setModal(null)}
        />
      )}
    </div>
  )
}
