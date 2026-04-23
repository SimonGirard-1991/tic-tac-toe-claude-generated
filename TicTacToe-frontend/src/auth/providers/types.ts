import type { ComponentType } from 'react'

/**
 * Providers the frontend knows how to render a sign-in widget for.
 *
 * The backend contract is open — the `{provider}` path param is an
 * arbitrary string so new providers can be added without a contract
 * change. On the frontend we still want a closed union so registering
 * a provider in the UI is type-checked end to end (path param ↔ registry
 * entry). Extend this union when you add a new provider module.
 */
export type OAuthProviderId = 'google'

export type OAuthLoginButtonProps = {
  /**
   * Called with the raw provider-issued credential (OIDC ID token,
   * authorization code, …). The LoginScreen forwards this verbatim
   * to the backend; providers do not talk to our API themselves.
   */
  onCredential: (credential: string) => void
  /** Human-readable reason when the provider's widget fails or is cancelled. */
  onError: (message: string) => void
}

export type OAuthProviderConfig = {
  /** Must match the `{provider}` path param accepted by the backend. */
  id: OAuthProviderId
  /** Plain label used in config diagnostics (the Button renders its own branded UI). */
  label: string
  /**
   * True when the env/config needed to mount this provider's widget is present.
   * When false the registry skips the Button and surfaces `configurationHint`
   * so operators see what to fix without opening devtools.
   */
  isConfigured: () => boolean
  /** Shown on the login screen when `isConfigured()` returns false. */
  configurationHint?: string
  /** Provider-specific sign-in widget. */
  Button: ComponentType<OAuthLoginButtonProps>
}
