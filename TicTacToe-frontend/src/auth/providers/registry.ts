import { googleProvider } from './google'
import type { OAuthProviderConfig, OAuthProviderId } from './types'

/**
 * Registered OAuth providers.
 *
 * Shape is `Record<OAuthProviderId, OAuthProviderConfig>` rather than an
 * array so two invariants are enforced at compile time:
 *   - every member of the `OAuthProviderId` union has exactly one entry
 *     (extending the union without registering a config fails to type-check);
 *   - no two providers can share the same id (record keys are unique).
 *
 * Each provider owns its own SDK script lifecycle via its Button's ancestor
 * context (e.g. Google mounts `GoogleOAuthProvider` inside its button file).
 * That keeps providers isolated and defers SDK script loading until the
 * login screen is shown.
 *
 * Adding a new provider (GitHub, Apple, …) is a fully local change:
 *   1. Install its SDK.
 *   2. Create `src/auth/providers/<name>-button.tsx` (the widget) and
 *      `src/auth/providers/<name>.ts` exporting an `OAuthProviderConfig`.
 *   3. Add the id to `OAuthProviderId` in `./types.ts`.
 *   4. Add an entry to this record — TS will fail the build until you do.
 *
 * No other file in the app should need to change.
 */
export const oauthProviders: Readonly<
  Record<OAuthProviderId, OAuthProviderConfig>
> = {
  google: googleProvider,
}

/** Rendering order on the login screen. Stable across renders. */
export const oauthProviderList: readonly OAuthProviderConfig[] =
  Object.values(oauthProviders)
