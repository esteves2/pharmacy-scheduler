import { Link, NavLink, Outlet } from 'react-router-dom'

const links = [
  { to: '/schedule',     label: 'Horários' },
  { to: '/availability', label: 'Disponibilidade' },
  { to: '/employees',    label: 'Funcionários' },
  { to: '/holidays',     label: 'Feriados' },
]

/** The pharmacy's green cross, the sign outside every Portuguese farmácia. */
export function PharmacyCross({ className = 'w-6 h-6' }: { className?: string }) {
  return (
    <svg viewBox="0 0 24 24" className={className} aria-hidden="true">
      <path fill="currentColor"
        d="M8.5 2h7a1 1 0 0 1 1 1v5.5H22a1 1 0 0 1 1 1v5a1 1 0 0 1-1 1h-5.5V21a1 1 0 0 1-1 1h-7a1 1 0 0 1-1-1v-5.5H2a1 1 0 0 1-1-1v-5a1 1 0 0 1 1-1h5.5V3a1 1 0 0 1 1-1Z" />
    </svg>
  )
}

const todayLabel = new Date().toLocaleDateString('pt-PT', { weekday: 'long', day: 'numeric', month: 'long' })

/**
 * Top bar instead of a sidebar (decision 042): the week grid gets the full window width, and the
 * pharmacy's cross and name lead, the way the sign does outside.
 */
export default function Layout() {
  return (
    <div className="flex flex-col h-screen bg-paper text-ink">
      <header className="shrink-0 bg-white border-b border-rule">
        <div className="flex items-center gap-8 px-6 h-14">
          <Link to="/schedule" title="Voltar ao início (Horários)"
            className="flex items-center gap-2.5 -mx-2 px-2 py-1 rounded-md hover:bg-brand-faint">
            <PharmacyCross className="w-6 h-6 text-brand-light" />
            <span className="text-md font-semibold text-brand-dark tracking-tight">Farmácia Esperança</span>
          </Link>
          <nav aria-label="Principal" className="flex items-stretch h-full gap-1">
            {links.map(({ to, label }) => (
              <NavLink
                key={to}
                to={to}
                className={({ isActive }) =>
                  `flex items-center px-3 border-b-2 text-base font-medium transition-colors ${
                    isActive
                      ? 'border-brand text-ink'
                      : 'border-transparent text-ink-soft hover:text-ink hover:border-rule'
                  }`
                }
              >
                {label}
              </NavLink>
            ))}
          </nav>
          <span className="ml-auto text-sm text-ink-soft first-letter:uppercase">{todayLabel}</span>
        </div>
      </header>

      <main className="flex-1 min-h-0 overflow-auto">
        <Outlet />
      </main>
    </div>
  )
}
