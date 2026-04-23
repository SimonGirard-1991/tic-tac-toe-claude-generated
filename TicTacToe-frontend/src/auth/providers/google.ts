import { GoogleButton } from './google-button'
import type { OAuthProviderConfig } from './types'

export const googleProvider: OAuthProviderConfig = {
  id: 'google',
  label: 'Google',
  isConfigured: () => Boolean(import.meta.env.VITE_GOOGLE_CLIENT_ID),
  configurationHint:
    'Set VITE_GOOGLE_CLIENT_ID in .env.local and restart the dev server.',
  Button: GoogleButton,
}
