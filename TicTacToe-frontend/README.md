# Tic Tac Toe — Frontend

Vite + React 19 + TypeScript + Tailwind v4 + shadcn/ui + @react-oauth/google +
TanStack Query. Types are generated from the shared OpenAPI contract at
`../contract/openapi.yaml` — the contract is the single source of truth;
both frontend and backend must conform to it.

## Stack

| Concern          | Tool                                                       |
| ---------------- | ---------------------------------------------------------- |
| Build            | Vite 8                                                     |
| UI primitives    | shadcn/ui (Radix), Tailwind v4                             |
| Data fetching    | TanStack Query v5 + `openapi-fetch`                        |
| Auth             | `@react-oauth/google` + HTTP-only cookie session           |
| Types            | `openapi-typescript` → `src/api/schema.d.ts` (auto-generated) |

## Getting started

```sh
# openapi-typescript peer-deps on typescript@^5 but works fine with TS 6
# (codegen-only tool, no runtime coupling). Remove --legacy-peer-deps once
# that package updates its peer range.
npm install --legacy-peer-deps

cp .env.example .env.local
# → fill in VITE_GOOGLE_CLIENT_ID

npm run dev    # http://localhost:5173
```

### Google OAuth

Create an OAuth 2.0 Client ID in Google Cloud Console. The authorised
JavaScript origin **must** include `http://localhost:5173`.

## Scripts

| Script              | What it does                                              |
| ------------------- | --------------------------------------------------------- |
| `npm run dev`       | Regenerates API types, then starts Vite on port 5173      |
| `npm run build`     | Regenerates API types, typechecks, then builds for prod   |
| `npm run gen:api`   | Regenerates `src/api/schema.d.ts` from the OpenAPI contract |
| `npm run lint`      | ESLint across `src/`                                      |
| `npm run typecheck` | `tsc -b --noEmit`                                         |

`predev` and `prebuild` both run `gen:api`, so any drift between the contract
and the app code surfaces as a compile error — not a runtime surprise.

## Project layout

```
src/
  api/            # Generated schema + typed openapi-fetch client + query keys
  components/     # UI components (presentational, plus a few feature containers)
    ui/           # shadcn-generated primitives (don't edit casually)
  game/           # Pure game logic (minimax, status) + the useGame hook
  hooks/          # TanStack Query hooks (one per endpoint)
  lib/            # shadcn utils
  providers/      # App-wide context providers (query client, theme)
```

## Design notes

- **Contract-first.** Never hand-roll an API type. Everything flows through
  `openapi-typescript` into `src/api/schema.d.ts`; app code imports the
  convenience aliases from `src/api/client.ts`.
- **Cookie auth, `credentials: "include"`.** Mandated by the contract.
  `useMe` translates 401 → `null` at the query boundary so the cold-boot
  auth check is a clean tri-state (loading / logged-out / logged-in).
- **No retries on 4xx.** Global QueryClient default — a 401 on `/me` is
  "logged out", not a transient error.
- **Board state is local.** Game sessions are ephemeral; no benefit to
  putting board state in the URL.
- **AI plays minimax.** Unbeatable on 3×3 — the game is a draw against
  optimal human play. Depth-adjusted scoring so the AI prefers fast wins
  and slow losses.
