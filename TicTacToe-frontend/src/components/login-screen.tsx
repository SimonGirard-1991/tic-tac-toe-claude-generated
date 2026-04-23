import { GoogleLogin } from '@react-oauth/google'
import { toast } from 'sonner'
import {
  Card,
  CardContent,
  CardDescription,
  CardFooter,
  CardHeader,
  CardTitle,
} from '@/components/ui/card'
import { useLoginWithGoogle } from '@/hooks/use-login-with-google'

export function LoginScreen() {
  const login = useLoginWithGoogle()
  const hasClientId = Boolean(import.meta.env.VITE_GOOGLE_CLIENT_ID)

  return (
    <main className="flex min-h-screen items-center justify-center p-6">
      <Card className="w-full max-w-sm">
        <CardHeader className="text-center">
          <CardTitle className="text-2xl">Tic Tac Toe</CardTitle>
          <CardDescription>Sign in with Google to start playing.</CardDescription>
        </CardHeader>
        <CardContent className="flex flex-col items-center gap-3">
          {!hasClientId && (
            <div
              role="alert"
              className="border-destructive text-destructive w-full rounded-md border px-3 py-2 text-center text-xs"
            >
              <strong>Google sign-in is not configured.</strong>
              <br />
              Set <code>VITE_GOOGLE_CLIENT_ID</code> in <code>.env.local</code> and restart the dev server.
            </div>
          )}
          <GoogleLogin
            onSuccess={(credential) => {
              if (!credential.credential) {
                toast.error('Google did not return a credential.')
                return
              }
              login.mutate(
                { idToken: credential.credential },
                {
                  onError: (err) => {
                    toast.error(`Sign-in failed: ${err.message}`)
                  },
                },
              )
            }}
            onError={() => {
              toast.error('Google sign-in was cancelled or blocked.')
            }}
          />
        </CardContent>
        <CardFooter className="text-muted-foreground justify-center text-xs">
          {login.isPending ? 'Signing you in…' : 'Your score will be saved to your account.'}
        </CardFooter>
      </Card>
    </main>
  )
}
