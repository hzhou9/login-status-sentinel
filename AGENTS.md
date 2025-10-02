# Repository Guidelines

## Project Structure & Module Organization
Runtime code lives in `src/`, grouped by channel (`src/wechat/`, `src/email/`, etc.) and re-exported through `src/index.ts`. Keep shared utilities under `src/lib/`, and place domain contracts in `src/types/` so both agents and consumers can reuse them. Store slow or end-to-end scenarios in `tests/` and colocate quick unit specs beside their sources as `*.spec.ts`. Templates, mock payloads, and other static fixtures belong in `assets/`; reference them via relative imports to keep bundlers happy.

## Build, Test, and Development Commands
Use `pnpm install` (or `npm install` if pnpm is unavailable) after cloning. `pnpm dev` starts the local notification client pointed at staging services with hot reload. `pnpm build` produces a production bundle and surfaces TypeScript errors. `pnpm lint` runs ESLint and Prettier in check mode. `pnpm test` executes the Vitest suite with coverage; add `--runInBand` when chasing race conditions.

## Coding Style & Naming Conventions
We write TypeScript with two-space indentation, single quotes, and trailing commas on multiline structures. Exported classes and React-style hooks use PascalCase (`NotificationClient`, `useWebhookSubscription`), while internal helpers stay camelCase. Name files after their default export (`sendBatch.ts`, `wechatGateway.ts`). Run `pnpm lint --fix` before posting a review request; avoid manual formatting-only commits unless the linter cannot infer the change.

## Testing Guidelines
Vitest backs the test harness. Name specs `*.spec.ts`; integration flows live under `tests/integration/`. Reuse mocks from `tests/helpers/` so no test touches real credentials. Keep line coverage above 85% and document any decreases in the pull request. Snapshot tests are fine for payload verification but re-record deliberately with `pnpm test --update`.

## Commit & Pull Request Guidelines
Recent history favors short, imperative commit subjects (for example, `detect login/logout`). Keep subjects ≤72 characters and use the body only when extra context is needed. Pull requests must include: a summary of the behavior change, linked work item, verification notes (`pnpm test`, screenshots, or both), and any follow-up tasks. Tag another notification maintainer for review and wait for green CI before merging.

## Security & Configuration Tips
Manage secrets via `.env.local` and document required variables in `.env.example`. Never commit real keys or raw webhook payloads. Redact PII in logs and note any new configuration knobs in `ENVIRONMENT.md` so deployment agents stay aligned.
