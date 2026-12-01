# Nox Store Vercel Backend (Option B: Vercel + GitHub JSON)

Always-online serverless API for Nox Store so **any developer** can submit apps into `pending_apps.json` and the **Store Owner** can approve/reject them from the Admin Panel into `apps.json`.

## 1. Deploy to Vercel
1. Go to [vercel.com](https://vercel.com) → **Add New Project** → Import `shahin0964/Nox-Store`.
2. Set **Root Directory** to `backend`.
3. Add Environment Variables:
   - `GITHUB_TOKEN`: GitHub Personal Access Token (with `Contents: Read and Write` on `shahin0964/Nox-Store`).
   - `ADMIN_SECRET`: Any secret password you choose for Admin Panel fallback authentication.
   - *(Optional)* `GITHUB_OWNER=shahin0964`, `GITHUB_REPO=Nox-Store`, `GITHUB_BRANCH=main`
4. Click **Deploy**. You will get a URL like `https://nox-store-api.vercel.app`.

## 2. Connect the Android App
Open `app/src/main/java/com/nox/store/data/repository/StoreBackendConfig.kt` and set:
```kotlin
const val DEFAULT_BASE_URL: String = "https://your-vercel-url.vercel.app"
```
(Or set it directly inside **Admin Panel → Approvals → Backend URL** for instant testing!)

## Endpoints
- `GET /api/health` — Health & env check
- `GET /api/apps` — Public approved catalog (`apps.json`)
- `POST /api/submit` — Queue any developer's app into `pending_apps.json`
- `GET /api/admin/pending` — List pending apps (requires Owner GitHub OAuth token or `x-admin-secret`)
- `POST /api/admin/decision` — `{ "packageName": "...", "action": "approve" | "reject" }`
- `POST /api/admin/notice` — `{ "title": "...", "message": "...", "type": "INFO" }`
