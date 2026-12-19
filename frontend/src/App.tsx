import { BrowserRouter, Routes, Route, Navigate, useLocation } from 'react-router-dom'
import Layout from './components/Layout'
import SchedulePage from './pages/SchedulePage'
import AvailabilityPage from './pages/AvailabilityPage'
import EmployeesPage from './pages/EmployeesPage'
import HolidaysPage from './pages/HolidaysPage'

/**
 * Every navigation to /schedule (the logo, the Horários tab) starts the page fresh: this month's
 * overview, not whatever week was open. The location key changes on each click, remounting it.
 */
function ScheduleHome() {
  const location = useLocation()
  return <SchedulePage key={location.key} />
}

export default function App() {
  return (
    <BrowserRouter>
      <Routes>
        <Route path="/" element={<Layout />}>
          <Route index element={<Navigate to="/schedule" replace />} />
          <Route path="schedule" element={<ScheduleHome />} />
          <Route path="availability" element={<AvailabilityPage />} />
          <Route path="employees" element={<EmployeesPage />} />
          <Route path="holidays" element={<HolidaysPage />} />
        </Route>
      </Routes>
    </BrowserRouter>
  )
}
