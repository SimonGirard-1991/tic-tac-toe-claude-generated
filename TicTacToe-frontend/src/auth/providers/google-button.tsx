import { GoogleLogin, GoogleOAuthProvider } from '@react-oauth/google'
import type { OAuthLoginButtonProps } from './types'

/**
 * Google sign-in widget. Encapsulates the `@react-oauth/google` SDK so that
 * neither the app root nor the LoginScreen needs to know Google exists.
 * `GoogleOAuthProvider` is mounted locally — it only needs to be an ancestor
 * of `GoogleLogin`, not of the whole app, which also defers loading the
 * GSI script until the login screen is actually shown.
 *
 * Note: Google's widget has no native `disabled` prop. LoginScreen handles
 * the "sign-in in flight" state by unmounting the button entirely, so there
 * is nothing to disable here.
 */
export function GoogleButton({ onCredential, onError }: OAuthLoginButtonProps) {
  const clientId = import.meta.env.VITE_GOOGLE_CLIENT_ID
  // Defensive: the registry filters out providers whose `isConfigured()` is
  // false, but keeping this narrow makes `clientId` a string below.
  if (!clientId) return null

  return (
    <GoogleOAuthProvider clientId={clientId}>
      <GoogleLogin
        onSuccess={(res) => {
          if (!res.credential) {
            onError('Google did not return a credential.')
            return
          }
          onCredential(res.credential)
        }}
        onError={() => onError('Google sign-in was cancelled or blocked.')}
      />
    </GoogleOAuthProvider>
  )
}
