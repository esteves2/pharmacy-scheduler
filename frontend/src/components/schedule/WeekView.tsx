import { useState, useEffect } from 'react'
import { scheduleApi, absenceApi, holidayApi } from '../../api/client'
import type {
  WeekResponse,
  WeekStatus,
  HourStatus,
  DayType,
  AssignmentResponse,
  EmployeeSummaryResponse,
  ValidationMessageResponse,
  EmployeeDto,
  WeekWriteRequest,
  AbsenceType,
} from '../../api/types'
import AssignmentModal from './AssignmentModal'
import { ABSENCE_META } from '../../ui/absence'
import { useEscape } from '../../ui/useEscape'

function isoWeekMonday(isoYear: number, isoWeek: number): Date {
  const jan4 = new Date(isoYear, 0, 4)
  const dow = jan4.getDay() === 0 ? 7 : jan4.getDay()
  const monday = new Date(jan4)
  monday.setDate(jan4.getDate() - (dow - 1) + (isoWeek - 1) * 7)
  return monday
}

function weekDates(isoYear: number, isoWeek: number): string[] {
  const monday = isoWeekMonday(isoYear, isoWeek)
  return Array.from({ length: 7 }, (_, i) => {
    const d = new Date(monday)
    d.setDate(monday.getDate() + i)
    const y = d.getFullYear()
    const m = String(d.getMonth() + 1).padStart(2, '0')
    const day = String(d.getDate()).padStart(2, '0')
    return `${y}-${m}-${day}`
  })
}

function formatDate(dateStr: string) {
  const d = new Date(dateStr + 'T00:00:00')
  return d.toLocaleDateString('pt-PT', { day: 'numeric', month: 'short' })
}

function computeHours(start: string, end: string, bStart: string | null, bEnd: string | null): number {
  const toMins = (t: string) => { const [h, m] = t.split(':').map(Number); return h * 60 + m }
  let mins = toMins(end) - toMins(start)
  if (bStart && bEnd) mins -= toMins(bEnd) - toMins(bStart)
  return Math.max(0, mins / 60)
}

const DAY_LABELS = ['Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb', 'Dom']

function StatusBadge({ status }: { status: WeekStatus }) {
  if (status === 'DRAFT') {
    return <span className="text-xs bg-amber-100 text-amber-800 px-2 py-0.5 rounded-full font-medium">Rascunho</span>
  }
  return <span className="text-xs bg-brand-faint text-brand-dark px-2 py-0.5 rounded-full font-medium">Publicada</span>
}

function HoursBadge({ hours, status }: { hours: number; status: HourStatus }) {
  const colour = status === 'OVERTIME' ? 'text-red-700' : status === 'UNDERTIME' ? 'text-amber-800' : 'text-ink'
  return <span className={`text-md font-semibold ${colour}`}>{hours.toFixed(1)}h</span>
}

const ROLE_BAR: Record<string, string> = { F: 'bg-brand', T: 'bg-slate-500' }

function RolePill({ role }: { role: string }) {
  return (
    <span className="inline-flex items-center gap-1 text-xs text-ink-soft font-sans">
      <span className={`w-2.5 h-1.5 rounded-full ${ROLE_BAR[role] ?? 'bg-slate-500'}`} aria-hidden="true" />
      {role === 'F' ? 'Farm.' : 'Téc.'}
    </span>
  )
}

/** Day scale for the shift bars: the pharmacy is open 08:00-22:00. */
const DAY_START = 8 * 60
const DAY_END = 22 * 60
const toMin = (t: string) => { const [h, m] = t.split(':').map(Number); return h * 60 + m }
const pct = (min: number) => `${(Math.min(Math.max(min, DAY_START), DAY_END) - DAY_START) / (DAY_END - DAY_START) * 100}%`

/**
 * The shift drawn on the 08-22 day (decision 042): openers sit left, closers right, a lunch
 * break is a gap. Green for pharmacists, slate for técnicas, so pharmacist coverage at opening
 * and closing reads at a glance.
 */
function ShiftBar({ a, role }: { a: AssignmentResponse; role: string }) {
  const segments: [number, number][] = a.breakStart && a.breakEnd
    ? [[toMin(a.startTime), toMin(a.breakStart)], [toMin(a.breakEnd), toMin(a.endTime)]]
    : [[toMin(a.startTime), toMin(a.endTime)]]
  return (
    <span className="relative block h-1.5 mt-1 mb-0.5 rounded-full bg-rule/70" aria-hidden="true">
      {segments.map(([from, to], i) => (
        <span key={i} className={`absolute top-0 h-full rounded-full ${ROLE_BAR[role] ?? 'bg-slate-500'}`}
          style={{ left: pct(from), width: `calc(${pct(to)} - ${pct(from)})` }} />
      ))}
    </span>
  )
}

interface AssignmentCellProps {
  assignment: AssignmentResponse | null
  role: string
  absence: AbsenceType | null
  editable: boolean
  /** Accessible name for the cell's edit button. */
  label: string
  onClick: () => void
}

function AssignmentCell({ assignment, role, absence, editable, label, onClick }: AssignmentCellProps) {
  const meta = absence ? ABSENCE_META[absence] : null
  const content = assignment ? (
    <>
      <span className="block text-sm font-medium text-ink leading-tight">{assignment.startTime}–{assignment.endTime}</span>
      <ShiftBar a={assignment} role={role} />
      <span className="flex justify-between text-xs text-ink-soft leading-tight">
        <span>{assignment.hours.toFixed(1)}h</span>
        {assignment.breakStart && (
          <span className="text-amber-800" title={`Pausa de almoço ${assignment.breakStart}–${assignment.breakEnd}`}>
            pausa {assignment.breakStart.slice(0, 2)}h
          </span>
        )}
      </span>
    </>
  ) : meta ? (
    <span className={`text-xs font-medium ${meta.text}`}>{meta.label}</span>
  ) : (
    <span className="text-ink-soft/50" aria-label="Sem turno">—</span>
  )
  return (
    <td className={`border-b border-r border-rule p-0 text-left align-middle ${meta ? meta.tint : ''}`}>
      {editable ? (
        <button type="button" onClick={onClick} aria-label={label}
          className="w-full h-full min-h-[52px] px-2 py-1.5 text-left hover:bg-brand-faint focus-visible:outline-offset-[-2px]">
          {content}
        </button>
      ) : (
        <div className="px-2 py-1.5 min-h-[52px] flex flex-col justify-center">{content}</div>
      )}
    </td>
  )
}

function ValidationPanel({ messages }: { messages: ValidationMessageResponse[] }) {
  const [open, setOpen] = useState(true)
  if (messages.length === 0) return null
  const errors   = messages.filter(m => m.severity === 'ERROR')
  const warnings = messages.filter(m => m.severity === 'WARNING')
  const infos    = messages.filter(m => m.severity === 'INFO')
  return (
    <div className="mt-5 sheet overflow-hidden">
      <button onClick={() => setOpen(o => !o)} aria-expanded={open}
        className="w-full flex items-center justify-between px-4 py-2.5 text-base font-medium text-ink hover:bg-brand-faint">
        <span>
          Validação
          {errors.length > 0 && (
            <span className="ml-2 text-xs bg-red-100 text-red-700 px-1.5 py-0.5 rounded-full">
              {errors.length} erro{errors.length > 1 ? 's' : ''}
            </span>
          )}
          {warnings.length > 0 && (
            <span className="ml-2 text-xs bg-amber-100 text-amber-800 px-1.5 py-0.5 rounded-full">
              {warnings.length} aviso{warnings.length > 1 ? 's' : ''}
            </span>
          )}
          {infos.length > 0 && (
            <span className="ml-2 text-xs bg-gray-100 text-ink px-1.5 py-0.5 rounded-full">
              {infos.length} nota{infos.length > 1 ? 's' : ''}
            </span>
          )}
        </span>
        <span className="text-xs text-ink-soft">{open ? 'Ocultar' : 'Mostrar'}</span>
      </button>
      {open && (
        <ul className="divide-y divide-rule">
          {messages.map((m, i) => (
            <li key={i} className="flex items-start gap-3 px-4 py-2 text-sm">
              <span className={`mt-0.5 text-xs font-semibold shrink-0 w-12 ${
                m.severity === 'ERROR' ? 'text-red-700' : m.severity === 'WARNING' ? 'text-amber-800' : 'text-ink-soft'
              }`}>
                {m.severity === 'ERROR' ? 'Erro' : m.severity === 'WARNING' ? 'Aviso' : 'Nota'}
              </span>
              <span className="text-ink">
                {m.date && <span className="text-ink-soft mr-1.5">{formatDate(m.date)}{m.hour != null ? `, ${String(m.hour).padStart(2, '0')}:00` : ''}</span>}
                {m.message}
              </span>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

interface ModalState { date: string; employee: EmployeeDto; employeeIndex: number }

interface Props {
  isoYear: number
  isoWeek: number
  weekData: WeekResponse | null
  loading: boolean
  error: string | null
  onBack: () => void
  onWeekDataChange: (data: WeekResponse) => void
  onDeleted: () => void
}

export default function WeekView({ isoYear, isoWeek, weekData, loading, error, onBack, onWeekDataChange, onDeleted }: Props) {
  const [actionLoading, setActionLoading] = useState(false)
  const [actionError,   setActionError]   = useState<string | null>(null)
  const [localMap,      setLocalMap]      = useState<Record<string, AssignmentResponse | null>>({})
  const [isDirty,       setIsDirty]       = useState(false)
  const [modal,         setModal]         = useState<ModalState | null>(null)
  const [saveIssues,       setSaveIssues]       = useState<string[] | null>(null)
  const [showDeleteConfirm,  setShowDeleteConfirm]  = useState(false)
  const [showPublishConfirm, setShowPublishConfirm] = useState(false)
  const [showLeaveConfirm,   setShowLeaveConfirm]   = useState(false)
  // absence map: "${empId}|${date}" -> AbsenceType
  const [absenceMap,    setAbsenceMap]    = useState<Record<string, AbsenceType>>({})

  const dates = weekDates(isoYear, isoWeek)
  useEscape(() => { setSaveIssues(null); setShowDeleteConfirm(false); setShowPublishConfirm(false); setShowLeaveConfirm(false) })

  useEffect(() => {
    if (!weekData) { setLocalMap({}); setIsDirty(false); return }
    const map: Record<string, AssignmentResponse | null> = {}
    for (const day of weekData.days)
      for (const a of day.assignments)
        map[`${day.date}|${a.employee.id}`] = a
    setLocalMap(map)
    setIsDirty(false)
  }, [weekData])

  // Warn before closing the window with unsaved edits.
  useEffect(() => {
    if (!isDirty) return
    const warn = (e: BeforeUnloadEvent) => { e.preventDefault(); e.returnValue = '' }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [isDirty])

  // Closed holidays this week (decision 043): shown as one "Farmácia fechada" row.
  const [closedDays, setClosedDays] = useState<Record<string, string>>({})
  useEffect(() => {
    const years = Array.from(new Set([dates[0].slice(0, 4), dates[6].slice(0, 4)])).map(Number)
    Promise.all(years.map(y => holidayApi.list(y)))
      .then(lists => {
        const map: Record<string, string> = {}
        lists.flat().forEach(h => { if (h.closed) map[h.date] = h.name })
        setClosedDays(map)
      })
      .catch(() => setClosedDays({}))
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isoYear, isoWeek])

  // Fetch absences covering this week
  useEffect(() => {
    absenceApi.list(dates[0], dates[6]).then(absences => {
      const map: Record<string, AbsenceType> = {}
      for (const abs of absences) {
        for (const date of dates) {
          if (date >= abs.startDate && date <= abs.endDate) {
            map[`${abs.employee.id}|${date}`] = abs.type
          }
        }
      }
      setAbsenceMap(map)
    }).catch(() => {/* non-critical, fail silently */})
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [isoYear, isoWeek])

  const buildSaveRequest = (): WeekWriteRequest => ({
    assignments: Object.entries(localMap)
      .filter(([, a]) => a !== null)
      .map(([key, a]) => {
        const date = key.split('|')[0]
        return { id: a!.id < 0 ? null : a!.id, employeeId: a!.employee.id, date,
                 startTime: a!.startTime, endTime: a!.endTime, breakStart: a!.breakStart, breakEnd: a!.breakEnd }
      }),
  })

  const runAction = async (fn: () => Promise<WeekResponse>) => {
    setActionLoading(true); setActionError(null)
    try { onWeekDataChange(await fn()) }
    catch (e) { setActionError(e instanceof Error ? e.message : 'Erro desconhecido') }
    finally { setActionLoading(false) }
  }

  const collectSaveIssues = (): string[] => {
    if (!weekData) return []
    const issues: string[] = []
    for (const m of weekData.validationMessages)
      if (m.severity === 'ERROR' || m.severity === 'WARNING') issues.push(m.message)
    for (const s of weekData.employeeSummaries) {
      if (s.status === 'OVERTIME')  issues.push(`${s.employee.name}: horas a mais (${s.weeklyHours.toFixed(1)}h)`)
      if (s.status === 'UNDERTIME') issues.push(`${s.employee.name}: horas a menos (${s.weeklyHours.toFixed(1)}h de ${s.targetHours}h)`)
    }
    return issues
  }

  const doSave = async () => {
    setActionLoading(true); setActionError(null); setSaveIssues(null)
    try { onWeekDataChange(await scheduleApi.save(isoYear, isoWeek, buildSaveRequest())) }
    catch (e) { setActionError(e instanceof Error ? e.message : 'Erro desconhecido') }
    finally { setActionLoading(false) }
  }

  const handleSave = () => {
    const issues = collectSaveIssues()
    if (issues.length > 0) { setSaveIssues(issues); return }
    doSave()
  }

  const handleDelete = async () => {
    setActionLoading(true); setActionError(null); setShowDeleteConfirm(false)
    try { await scheduleApi.delete(isoYear, isoWeek); onDeleted() }
    catch (e) { setActionError(e instanceof Error ? e.message : 'Erro desconhecido') }
    finally { setActionLoading(false) }
  }

  const handleCellClick = (date: string, employee: EmployeeDto, employeeIndex: number) =>
    setModal({ date, employee, employeeIndex })

  const handleNavPrev = () => {
    if (!modal || modal.employeeIndex <= 0) return
    const prev = employees[modal.employeeIndex - 1]
    setModal({ date: modal.date, employee: prev.employee, employeeIndex: modal.employeeIndex - 1 })
  }

  const handleNavNext = () => {
    if (!modal || modal.employeeIndex >= employees.length - 1) return
    const next = employees[modal.employeeIndex + 1]
    setModal({ date: modal.date, employee: next.employee, employeeIndex: modal.employeeIndex + 1 })
  }

  const handleModalConfirm = (start: string, end: string, bStart: string | null, bEnd: string | null) => {
    if (!modal) return
    const key = `${modal.date}|${modal.employee.id}`
    const existing = localMap[key]
    setLocalMap(prev => ({
      ...prev,
      [key]: { id: existing?.id ?? -1, employee: modal.employee,
               startTime: start, endTime: end, breakStart: bStart, breakEnd: bEnd,
               hours: computeHours(start, end, bStart, bEnd) },
    }))
    setIsDirty(true); setModal(null)
  }

  const handleModalDelete = () => {
    if (!modal) return
    setLocalMap(prev => ({ ...prev, [`${modal.date}|${modal.employee.id}`]: null }))
    setIsDirty(true); setModal(null)
  }

  const weekTitle = `Semana ${isoWeek} · ${formatDate(dates[0])} – ${formatDate(dates[6])}`

  const dayTypeByDate: Record<string, DayType> = {}
  if (weekData) for (const day of weekData.days) dayTypeByDate[day.date] = day.dayType

  // Fixed column order, the same every week: pharmacists, then técnicas, each by id (decision 041).
  const employees: EmployeeSummaryResponse[] = weekData
    ? [...weekData.employeeSummaries].sort((a, b) =>
        (a.employee.role === b.employee.role ? 0 : a.employee.role === 'F' ? -1 : 1) || a.employee.id - b.employee.id)
    : []

  const isEditable = weekData?.status === 'DRAFT'
  const hasErrors  = (weekData?.validationMessages ?? []).some(m => m.severity === 'ERROR')

  return (
    <div className="px-6 py-5 min-w-0">
      <div className="flex items-center gap-4 mb-6">
        <button onClick={() => isDirty ? setShowLeaveConfirm(true) : onBack()} className="btn-quiet -ml-3">‹ Mês</button>
        <h1 className="text-xl font-semibold text-ink tracking-tight">{weekTitle}</h1>
        {weekData && <StatusBadge status={weekData.status} />}
        {isDirty && (
          <span className="text-xs text-amber-600 bg-amber-50 border border-amber-200 px-2 py-0.5 rounded-full">
            Alterações por guardar
          </span>
        )}
      </div>

      <div className="flex items-center gap-2 mb-4">
        {!weekData && (
          <button disabled={actionLoading} onClick={() => runAction(() => scheduleApi.generate(isoYear, isoWeek))}
            className="btn-primary">
            Gerar horário
          </button>
        )}
        {weekData && weekData.status === 'DRAFT' && (
          <>
            {isDirty && (
              <button disabled={actionLoading} onClick={handleSave}
                className="btn-primary">
                Guardar alterações
              </button>
            )}
            <button
              disabled={actionLoading || isDirty}
              onClick={() => hasErrors ? setShowPublishConfirm(true) : runAction(() => scheduleApi.publish(isoYear, isoWeek))}
              title={isDirty ? 'Guarde as alterações antes de publicar' : undefined}
              className="btn-primary">
              Publicar
            </button>
          </>
        )}
        {weekData && (
          <>
            <button disabled={actionLoading}
              onClick={() => runAction(weekData.status === 'DRAFT'
                ? () => scheduleApi.regenerate(isoYear, isoWeek)
                : () => scheduleApi.replan(isoYear, isoWeek))}
              title={weekData.status === 'DRAFT'
                ? 'Deita fora este rascunho e gera a semana de novo'
                : 'Mantém os dias que já passaram, volta a planear de hoje em diante e guarda como rascunho'}
              className="btn-secondary">
              {weekData.status === 'DRAFT' ? 'Gerar de novo' : 'Replanear a partir de hoje'}
            </button>
            <button disabled={actionLoading} onClick={() => setShowDeleteConfirm(true)}
              className="ml-auto btn-danger-quiet">
              {weekData.status === 'DRAFT' ? 'Apagar rascunho' : 'Apagar horário'}
            </button>
          </>
        )}
      </div>

      {(error || actionError) && (
        <p role="alert" className="text-sm text-red-700 mb-4 bg-red-50 border border-red-200 rounded px-3 py-2">{error ?? actionError}</p>
      )}
      {loading && <p className="text-sm text-ink-soft">A carregar…</p>}

      {weekData && (
        <>
          <div className="flex items-center gap-4 mb-2 text-xs text-ink-soft" aria-hidden="true">
            <span className="inline-flex items-center gap-1.5"><span className="w-4 h-1.5 rounded-full bg-brand" />Farmacêutica</span>
            <span className="inline-flex items-center gap-1.5"><span className="w-4 h-1.5 rounded-full bg-slate-500" />Técnica</span>
            <span>Barras de 08h a 22h</span>
          </div>
          <div className="sheet overflow-x-auto">
            <table className="font-condensed border-separate border-spacing-0 min-w-full">
              <caption className="sr-only">{weekTitle}: turnos por pessoa e dia</caption>
              <thead>
                <tr>
                  <th scope="col" className="sticky left-0 z-20 border-b border-r border-rule px-3 py-2 text-left text-sm font-medium text-ink-soft bg-white w-20">
                    Dia
                  </th>
                  {employees.map(s => (
                    <th key={s.employee.id} scope="col" className="border-b border-r border-rule px-2 py-2 text-left min-w-[78px] bg-white align-bottom">
                      <div className="text-md font-semibold text-ink leading-tight">{s.employee.name}</div>
                      <RolePill role={s.employee.role} />
                      {s.targetHours < 40 && (
                        <div className="text-xs text-ink-soft" title="Horário reduzido">{s.targetHours}h/sem</div>
                      )}
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {dates.map((date, i) => {
                  const dayType = dayTypeByDate[date]
                  if (closedDays[date]) {
                    return (
                      <tr key={date} className="bg-paper">
                        <th scope="row" className="sticky left-0 z-10 border-b border-r border-rule px-3 py-2 w-20 text-left font-normal bg-paper">
                          <div className="text-md font-semibold text-ink leading-tight">{DAY_LABELS[i]}</div>
                          <div className="text-xs text-ink-soft">{formatDate(date)}</div>
                        </th>
                        <td colSpan={employees.length} className="border-b border-rule px-3 py-3 text-base text-ink-soft">
                          <span className="font-medium text-ink">Farmácia fechada</span>, {closedDays[date]}
                        </td>
                      </tr>
                    )
                  }
                  const bg = dayType === 'HOLIDAY' ? 'bg-orange-50' : (dayType === 'SATURDAY' || dayType === 'SUNDAY') ? 'bg-paper' : 'bg-white'
                  return (
                    <tr key={date} className={bg}>
                      <th scope="row" className={`sticky left-0 z-10 border-b border-r border-rule px-3 py-2 w-20 text-left font-normal ${bg}`}>
                        <div className="text-md font-semibold text-ink leading-tight">{DAY_LABELS[i]}</div>
                        <div className="text-xs text-ink-soft">{formatDate(date)}</div>
                        {dayType === 'HOLIDAY' && <div className="text-xs text-orange-800 font-medium">Feriado</div>}
                      </th>
                      {employees.map((s, empIdx) => {
                        const mapKey = `${date}|${s.employee.id}`
                        const absKey = `${s.employee.id}|${date}`
                        return (
                          <AssignmentCell
                            key={s.employee.id}
                            assignment={mapKey in localMap ? localMap[mapKey] : null}
                            role={s.employee.role}
                            absence={absenceMap[absKey] ?? null}
                            editable={isEditable}
                            label={`${s.employee.name}, ${DAY_LABELS[i]} ${formatDate(date)}: editar turno`}
                            onClick={() => handleCellClick(date, s.employee, empIdx)}
                          />
                        )
                      })}
                    </tr>
                  )
                })}
                <tr className="bg-paper">
                  <th scope="row" className="sticky left-0 z-10 bg-paper border-r border-rule px-3 py-2 text-left text-sm font-medium text-ink-soft">
                    {isDirty ? <span title="Guarde para atualizar os totais">Total *</span> : 'Total'}
                  </th>
                  {employees.map(s => (
                    <td key={s.employee.id} className="border-r border-rule px-2 py-2 text-left">
                      <HoursBadge hours={s.weeklyHours} status={s.status} />
                    </td>
                  ))}
                </tr>
              </tbody>
            </table>
          </div>
          <ValidationPanel messages={weekData.validationMessages} />
        </>
      )}

      {modal && (
        <AssignmentModal
          key={`${modal.date}|${modal.employee.id}`}
          employeeName={modal.employee.name}
          date={modal.date}
          existing={localMap[`${modal.date}|${modal.employee.id}`] ?? null}
          hasPrev={modal.employeeIndex > 0}
          hasNext={modal.employeeIndex < employees.length - 1}
          onNavPrev={handleNavPrev}
          onNavNext={handleNavNext}
          onConfirm={handleModalConfirm}
          onDelete={handleModalDelete}
          onCancel={() => setModal(null)}
        />
      )}

      {saveIssues && (
        <>
          <div className="fixed inset-0 bg-black/20 z-40" onClick={() => setSaveIssues(null)} aria-hidden="true" />
          <div className="fixed inset-0 z-50 flex items-center justify-center p-4">
            <div role="dialog" aria-modal="true" aria-label="Guardar com avisos" className="bg-white rounded-lg shadow-xl w-full max-w-sm">
              <div className="px-5 py-4 border-b border-rule">
                <h3 className="text-sm font-semibold text-ink">Guardar com avisos?</h3>
                <p className="text-xs text-ink-soft mt-0.5">O horário tem os seguintes problemas:</p>
              </div>
              <ul className="px-5 py-3 flex flex-col gap-1.5 max-h-48 overflow-y-auto">
                {saveIssues.map((issue, i) => (
                  <li key={i} className="text-xs text-amber-700 flex items-start gap-1.5">
                    <span className="mt-0.5 shrink-0" aria-hidden="true">•</span>
                    <span>{issue}</span>
                  </li>
                ))}
              </ul>
              <div className="px-5 py-3 border-t border-rule flex gap-2">
                <button onClick={doSave}
                  className="flex-1 bg-brand text-white text-sm font-medium py-2 rounded hover:bg-brand-dark">
                  Guardar mesmo assim
                </button>
                <button onClick={() => setSaveIssues(null)}
                  className="flex-1 border border-rule text-ink text-sm font-medium py-2 rounded hover:bg-paper">
                  Cancelar
                </button>
              </div>
            </div>
          </div>
        </>
      )}

 
      {showPublishConfirm && weekData && (
        <div className="fixed inset-0 bg-black/30 flex items-center justify-center z-50"
          onClick={() => setShowPublishConfirm(false)}>
          <div role="dialog" aria-modal="true" aria-label="Publicar com erros" className="bg-white rounded-lg shadow-xl p-6 w-80 flex flex-col gap-4"
            onClick={e => e.stopPropagation()}>
            <div>
              <p className="text-sm font-semibold text-ink mb-1">Publicar com erros?</p>
              <p className="text-xs text-ink-soft">O horário tem os seguintes problemas:</p>
              <ul className="mt-2 flex flex-col gap-1">
                {weekData.validationMessages.filter(m => m.severity === 'ERROR').map((m, i) => (
                  <li key={i} className="text-xs text-red-600 flex items-start gap-1.5">
                    <span className="shrink-0" aria-hidden="true">•</span>
                    <span>{m.message}</span>
                  </li>
                ))}
              </ul>
            </div>
            <div className="flex gap-2 justify-end">
              <button onClick={() => setShowPublishConfirm(false)}
                className="px-4 py-1.5 text-sm rounded-lg border border-rule text-ink-soft hover:bg-paper">
                Cancelar
              </button>
              <button onClick={() => { setShowPublishConfirm(false); runAction(() => scheduleApi.publish(isoYear, isoWeek)) }}
                className="btn-primary">
                Publicar mesmo assim
              </button>
            </div>
          </div>
        </div>
      )}

      {showLeaveConfirm && (
        <div className="fixed inset-0 bg-black/30 flex items-center justify-center z-50"
          onClick={() => setShowLeaveConfirm(false)}>
          <div role="dialog" aria-modal="true" aria-label="Alterações por guardar"
            className="bg-white rounded-lg shadow-xl p-6 w-[26rem] flex flex-col gap-4" onClick={e => e.stopPropagation()}>
            <div>
              <p className="text-base font-semibold text-ink mb-1">Sair sem guardar?</p>
              <p className="text-sm text-ink-soft">As alterações a esta semana perdem-se.</p>
            </div>
            <div className="flex gap-2 justify-end">
              <button onClick={() => setShowLeaveConfirm(false)} className="btn-secondary">Continuar a editar</button>
              <button onClick={() => { setShowLeaveConfirm(false); onBack() }} className="btn-danger">Sair sem guardar</button>
            </div>
          </div>
        </div>
      )}

      {showDeleteConfirm && weekData && (
        <div className="fixed inset-0 bg-black/30 flex items-center justify-center z-50"
          onClick={() => setShowDeleteConfirm(false)}>
          <div role="dialog" aria-modal="true" aria-label="Apagar horário" className="bg-white rounded-lg shadow-xl p-6 w-80 flex flex-col gap-4"
            onClick={e => e.stopPropagation()}>
            <div>
              <p className="text-sm font-semibold text-ink mb-1">
                {weekData.status === 'DRAFT' ? 'Apagar rascunho?' : 'Apagar horário publicado?'}
              </p>
              <p className="text-xs text-ink-soft">Esta ação não pode ser desfeita.</p>
            </div>
            <div className="flex gap-2 justify-end">
              <button onClick={() => setShowDeleteConfirm(false)}
                className="px-4 py-1.5 text-sm rounded-lg border border-rule text-ink-soft hover:bg-paper">
                Cancelar
              </button>
              <button onClick={handleDelete}
                className="btn-danger">
                Apagar
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  )
}
