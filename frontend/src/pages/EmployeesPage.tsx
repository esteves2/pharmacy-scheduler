import { useState, useEffect } from 'react'
import { employeeApi, absenceApi } from '../api/client'
import type { EmployeeDetailDto, AbsenceResponse, AbsenceType } from '../api/types'

interface SlideOverProps {
  employee: EmployeeDetailDto
  onSave: (updated: EmployeeDetailDto) => void
  onClose: () => void
}

function SlideOver({ employee, onSave, onClose }: SlideOverProps) {
  const [name, setName]                   = useState(employee.name)
  const [role, setRole]                   = useState<'F' | 'T'>(employee.role)
  const [phone, setPhone]                 = useState(employee.phone ?? '')
  const [email, setEmail]                 = useState(employee.email ?? '')
  const [notes, setNotes]                 = useState(employee.notes ?? '')
  const [birthday, setBirthday]           = useState(employee.birthday ?? '')
  const [saving, setSaving]               = useState(false)
  const [error, setError]                 = useState<string | null>(null)

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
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
      <div className="fixed inset-0 bg-black/20 z-40" onClick={onClose} />
      <div className="fixed right-0 top-0 h-full w-96 bg-white shadow-xl z-50 flex flex-col overflow-y-auto">
        <div className="flex items-center justify-between px-6 py-4 border-b border-gray-200 sticky top-0 bg-white">
          <h2 className="text-base font-semibold text-gray-800">Editar funcionário</h2>
          <button onClick={onClose} className="text-gray-400 hover:text-gray-600 text-xl leading-none">×</button>
        </div>

        <form onSubmit={handleSubmit} className="flex flex-col gap-5 px-6 py-6 flex-1">

          {/* Identity */}
          <section>
            <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-3">Identificação</h3>
            <div className="flex flex-col gap-3">
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Nome</label>
                <input
                  type="text"
                  value={name}
                  onChange={e => setName(e.target.value)}
                  required
                  className="w-full border border-gray-300 rounded px-3 py-2 text-sm focus:outline-none focus:border-brand"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Função</label>
                <select
                  value={role}
                  onChange={e => setRole(e.target.value as 'F' | 'T')}
                  className="w-full border border-gray-300 rounded px-3 py-2 text-sm focus:outline-none focus:border-brand"
                >
                  <option value="F">Farmacêutica (F)</option>
                  <option value="T">Técnica (T)</option>
                </select>
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Data de nascimento</label>
                <input
                  type="date"
                  value={birthday}
                  onChange={e => setBirthday(e.target.value)}
                  className="w-full border border-gray-300 rounded px-3 py-2 text-sm focus:outline-none focus:border-brand"
                />
              </div>
            </div>
          </section>

          {/* Contacts */}
          <section>
            <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-3">Contactos</h3>
            <div className="flex flex-col gap-3">
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Telemóvel</label>
                <input
                  type="tel"
                  value={phone}
                  onChange={e => setPhone(e.target.value)}
                  placeholder="+351 912 345 678"
                  className="w-full border border-gray-300 rounded px-3 py-2 text-sm focus:outline-none focus:border-brand"
                />
              </div>
              <div>
                <label className="block text-xs font-medium text-gray-600 mb-1">Email</label>
                <input
                  type="email"
                  value={email}
                  onChange={e => setEmail(e.target.value)}
                  placeholder="nome@exemplo.pt"
                  className="w-full border border-gray-300 rounded px-3 py-2 text-sm focus:outline-none focus:border-brand"
                />
              </div>
            </div>
          </section>

          {/* Holiday balance */}
          <section>
            <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-3">Férias</h3>
            <div className="flex items-center justify-between bg-gray-50 rounded-lg px-4 py-3">
              <span className="text-sm text-gray-600">Dias usados este ano</span>
              <span className="text-sm font-semibold text-gray-800">
                {employee.holidaysUsed} / 22
              </span>
            </div>
            <div className="flex items-center justify-between px-4 py-2">
              <span className="text-sm text-gray-500">Dias restantes</span>
              <span className={`text-sm font-semibold ${employee.holidaysRemaining === 0 ? 'text-red-600' : 'text-green-700'}`}>
                {employee.holidaysRemaining}
              </span>
            </div>
          </section>

          {/* Notes */}
          <section>
            <h3 className="text-xs font-semibold text-gray-400 uppercase tracking-wide mb-3">Notas</h3>
            <textarea
              value={notes}
              onChange={e => setNotes(e.target.value)}
              rows={4}
              placeholder="Contrato termina em Dezembro, prefere manhãs..."
              className="w-full border border-gray-300 rounded px-3 py-2 text-sm focus:outline-none focus:border-brand resize-none"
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
              {saving ? 'A guardar...' : 'Guardar'}
            </button>
            <button
              type="button"
              onClick={onClose}
              className="flex-1 border border-gray-300 text-gray-700 text-sm font-medium py-2 rounded hover:bg-gray-50"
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
  FERIAS:     { label: 'Férias',      bg: 'bg-blue-50',    text: 'text-blue-700',    dot: 'bg-blue-500'    },
  SICK:       { label: 'Doença',      bg: 'bg-red-50',     text: 'text-red-700',     dot: 'bg-red-500'     },
  FOLGA:      { label: 'Folga',       bg: 'bg-slate-100',  text: 'text-slate-600',   dot: 'bg-slate-400'   },
  MATERNITY:  { label: 'Maternidade', bg: 'bg-pink-50',    text: 'text-pink-700',    dot: 'bg-pink-500'    },
  BIRTHDAY:   { label: 'Aniversário', bg: 'bg-amber-50',   text: 'text-amber-700',   dot: 'bg-amber-500'   },
  TRAINING:   { label: 'Formação',    bg: 'bg-indigo-50',  text: 'text-indigo-700',  dot: 'bg-indigo-500'  },
  OTHER:      { label: 'Ausência',    bg: 'bg-orange-50',  text: 'text-orange-700',  dot: 'bg-orange-500'  },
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

  const todayStr = isoDate(new Date())

  return (
    <div className="p-8 max-w-5xl mx-auto">
      <h1 className="text-2xl font-semibold text-gray-800 mb-6">Funcionários</h1>

      {error && (
        <p className="text-sm text-red-600 mb-4 bg-red-50 border border-red-200 rounded px-3 py-2">{error}</p>
      )}

      {loading ? (
        <p className="text-sm text-gray-400">A carregar...</p>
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
                className="group text-left bg-white border border-gray-200 rounded-xl p-4 shadow-sm hover:shadow-md hover:border-gray-300 transition-all flex flex-col gap-3"
              >
                <div className="flex items-start justify-between gap-2">
                  <span className="text-base font-semibold text-gray-800 leading-tight">{emp.name}</span>
                  <span className={`text-xs px-2 py-0.5 rounded-full font-medium shrink-0 ${emp.role === 'F' ? 'bg-brand-faint text-brand' : 'bg-teal-100 text-teal-700'}`}>
                    {emp.role === 'F' ? 'Farmacêutica' : 'Técnica'}
                  </span>
                </div>

                <div className="flex flex-col gap-1">
                  <StatusPill status={status} />
                  {upcomingLabel && (
                    <span className="text-xs text-gray-400 pl-0.5">{upcomingLabel}</span>
                  )}
                </div>

                <div className="mt-auto pt-3 border-t border-gray-100 flex items-center justify-between">
                  <span className="text-xs text-gray-500">Férias restantes</span>
                  <span className={`text-sm font-semibold ${emp.holidaysRemaining === 0 ? 'text-red-600' : 'text-gray-800'}`}>
                    {emp.holidaysRemaining}<span className="text-xs font-normal text-gray-400"> / 22</span>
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
        />
      )}
    </div>
  )
}
