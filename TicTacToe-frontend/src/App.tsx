import { GameScreen } from '@/components/game-screen'
import { LoginScreen } from '@/components/login-screen'
import { useMe } from '@/hooks/use-me'

/**
 * Auth-gated root. Three explicit branches — loading, logged-out, logged-in —
 * so the UI never renders undefined data and the user always sees *something*.
 */
export default function App() {
  const me = useMe()

  if (me.isPending) {
    return (
      <div
        role="status"
        aria-live="polite"
        className="flex min-h-screen items-center justify-center text-sm text-muted-foreground"
      >
        Loading…
      </div>
    )
  }

  if (me.isError) {
    return (
      <div
        role="alert"
        className="flex min-h-screen flex-col items-center justify-center gap-2 p-6 text-center"
      >
        <p className="text-lg font-medium">Something went wrong.</p>
        <p className="text-sm text-muted-foreground">{me.error.message}</p>
        <button
          type="button"
          className="text-primary underline-offset-4 hover:underline"
          onClick={() => me.refetch()}
        >
          Try again
        </button>
      </div>
    )
  }

  if (me.data === null) {
    return <LoginScreen />
  }

  return <GameScreen me={me.data} />
}
