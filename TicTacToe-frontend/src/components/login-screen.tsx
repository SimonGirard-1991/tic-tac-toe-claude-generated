import { toast } from 'sonner'
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { oauthProviderList } from '@/auth/providers/registry'
import { useLoginWithOAuth } from '@/hooks/use-login-with-oauth'

/**
 * Auth entry point. Iterates the OAuth provider registry — this file knows
 * nothing about Google, GitHub, Apple, etc. Adding a provider is a registry
 * change, not an edit here.
 *
 * While a sign-in is in flight we unmount the provider buttons entirely
 * rather than visually "disabling" them: third-party widgets (Google's
 * GSI iframe in particular) remain keyboard-activatable under CSS
 * `pointer-events: none` + `aria-disabled`, so only unmount actually
 * prevents a double-submit.
 */
export function LoginScreen() {
  const login = useLoginWithOAuth()
  const configured = oauthProviderList.filter((p) => p.isConfigured())
  const unconfigured = oauthProviderList.filter((p) => !p.isConfigured())

  return (
    <main className="flex min-h-screen items-center justify-center p-6">
      <Card className="w-full max-w-sm">
        <CardHeader className="text-center">
          <CardTitle className="text-2xl">Tic Tac Toe</CardTitle>
          <CardDescription>
            {configured.length > 0
              ? 'Sign in to start playing.'
              : 'No sign-in providers are configured.'}
          </CardDescription>
        </CardHeader>
        <CardContent className="flex flex-col items-center gap-3">
          {unconfigured.length > 0 && (
            <div className="border-destructive text-destructive w-full rounded-md border px-3 py-2 text-left text-xs">
              <strong>
                {unconfigured.length === 1
                  ? 'A provider is not configured:'
                  : 'Some providers are not configured:'}
              </strong>
              <ul className="mt-1 list-disc pl-4">
                {unconfigured.map((p) => (
                  <li key={p.id}>
                    <span className="font-medium">{p.label}</span>
                    {p.configurationHint ? ` — ${p.configurationHint}` : null}
                  </li>
                ))}
              </ul>
            </div>
          )}
          {!login.isPending &&
            configured.map(({ id, Button }) => (
              <Button
                key={id}
                onCredential={(credential) => {
                  login.mutate(
                    { provider: id, credential },
                    {
                      onError: (err) => {
                        toast.error(`Sign-in failed: ${err.message}`)
                      },
                    },
                  )
                }}
                onError={(message) => toast.error(message)}
              />
            ))}
        </CardContent>
        <CardFooter
          aria-live="polite"
          className="text-muted-foreground justify-center text-xs"
        >
          {login.isPending
            ? 'Signing you in…'
            : 'Your score will be saved to your account.'}
        </CardFooter>
      </Card>
    </main>
  )
}
