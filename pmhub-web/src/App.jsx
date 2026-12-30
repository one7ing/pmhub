import { useEffect } from 'react'
import { BrowserRouter } from 'react-router-dom'
import AppRoutes from '@/router/AppRoutes'
import { useUiStore, applyTheme } from '@/store/ui'

export default function App() {
  const theme = useUiStore((s) => s.theme)

  useEffect(() => {
    applyTheme(theme)
  }, [theme])

  return (
    <BrowserRouter>
      <AppRoutes />
    </BrowserRouter>
  )
}
