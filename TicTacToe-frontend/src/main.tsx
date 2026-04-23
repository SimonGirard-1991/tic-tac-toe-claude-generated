import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { GoogleOAuthProvider } from '@react-oauth/google'
import { QueryClientProvider } from '@tanstack/react-query'
import { Toaster } from '@/components/ui/sonner'
import { ErrorBoundary } from '@/components/error-boundary'
import { ThemeProvider } from '@/providers/theme-provider'
import { queryClient } from '@/providers/query-client'
import App from './App.tsx'
import './index.css'

const googleClientId = import.meta.env.VITE_GOOGLE_CLIENT_ID

if (!googleClientId) {
  // Fail loud in the console. The UI also surfaces this on the login screen
  // so it's visible without devtools open.
  console.error(
    'VITE_GOOGLE_CLIENT_ID is not set. Copy .env.example to .env.local and fill it in.',
  )
}

const rootEl = document.getElementById('root')
if (!rootEl) throw new Error('Missing #root element')

createRoot(rootEl).render(
  <StrictMode>
    <ErrorBoundary>
      <GoogleOAuthProvider clientId={googleClientId ?? ''}>
        <QueryClientProvider client={queryClient}>
          <ThemeProvider>
            <App />
            <Toaster richColors />
          </ThemeProvider>
        </QueryClientProvider>
      </GoogleOAuthProvider>
    </ErrorBoundary>
  </StrictMode>,
)
