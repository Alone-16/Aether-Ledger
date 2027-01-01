# Aether Ledger — Admin Website & Sync API (Cloudflare Workers + D1)

Deploys directly from **GitHub → Cloudflare Workers Builds**, reusing the shared Aether Account database (`AUTH_DB` → `aether_codex_db`) used by **Aether Codex**, **Aether Archive**, **Aether Chronicle**, and **Aether Nexus**.

## 1. Create the D1 Database & Update `wrangler.toml`
```bash
npx wrangler login
npx wrangler d1 create aether_ledger_db
```
Paste the printed `database_id` into `web/wrangler.toml` under `binding = "LEDGER_DB"`.

## 2. Connect GitHub → Cloudflare Workers Builds
In **Cloudflare Dashboard → Workers & Pages → Create → Import a repository**:
- **Root directory:** `web` (if pushing the whole monorepo) or `/` (if pushing `web/` as its own repo)
- **Production branch:** `main`
- **Build command:** `npm run build`
- **Deploy command:** `npx wrangler d1 migrations apply LEDGER_DB --remote && npx wrangler deploy`
- **Environment variables / secrets:**
  - `ENVIRONMENT` = `production`
  - `OWNER_EMAIL` = your Aether Account email (strictly gates Admin permanent hard-delete & purge!)
  - `JWT_SECRET` = **exact same `JWT_SECRET` secret** configured on `aether-codex`

## 3. Connect Your Android App
Open **Aether Ledger → More → Aether Account & Sync**, enter your deployed Worker URL (e.g. `https://aether-ledger.<your-subdomain>.workers.dev`), and sign in with your existing Aether Codex email & password.

## Local Development
```bash
npm install
npm run migrate:local
npm run dev
```
- Local Worker: `http://127.0.0.1:8791`
- Vite Frontend: `http://localhost:5175`
- Local-only seeded account: `dev@aether.local` / `aether-dev-2026`
