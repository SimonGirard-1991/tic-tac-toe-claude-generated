import { Component, type ErrorInfo, type ReactNode } from 'react'

type Props = { children: ReactNode }
type State = { error: Error | null }

/**
 * Root-level error boundary. An unexpected throw anywhere in the tree is
 * caught here so the user sees a recoverable "Reload" screen instead of a
 * blank page. In dev the error is also logged to the console.
 *
 * React 19 still requires a class component for error boundaries — there is
 * no hook equivalent. Kept minimal on purpose.
 */
export class ErrorBoundary extends Component<Props, State> {
  state: State = { error: null }

  static getDerivedStateFromError(error: Error): State {
    return { error }
  }

  componentDidCatch(error: Error, info: ErrorInfo) {
    // Hook for your error tracker (Sentry, Rollbar, etc).
    console.error('Uncaught render error:', error, info)
  }

  render() {
    if (this.state.error) {
      return (
        <div
          role="alert"
          className="flex min-h-screen flex-col items-center justify-center gap-3 p-6 text-center"
        >
          <p className="text-lg font-medium">Something went wrong.</p>
          <p className="text-muted-foreground max-w-md text-sm">
            {this.state.error.message}
          </p>
          <button
            type="button"
            className="text-primary underline-offset-4 hover:underline"
            onClick={() => window.location.reload()}
          >
            Reload
          </button>
        </div>
      )
    }
    return this.props.children
  }
}
