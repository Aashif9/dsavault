# DSA Vault — AI-Powered LeetCode Revision Intelligence Platform

Centralized revision system for your solved LeetCode problems: extracts your actual accepted Java submissions, analyzes the implemented algorithm using Google Gemini, organizes problems by DSA patterns and topics, tracks spaced-repetition revisions, and exports formatted PDF handbooks.

## Project Structure

- `backend/` — Java 21 + Spring Boot 3.4 + Spring Security (JWT + `X-Vault-Token`) + Flyway + PostgreSQL + OpenPDF + Gemini API
- `frontend/` — Next.js App Router + React + TypeScript + Tailwind CSS + Lucide icons
- `extension/` — Chrome Extension (Manifest V3) for authenticated browser-side LeetCode submission extraction
- `docs/` — Architecture & feasibility documentation (`docs/ARCHITECTURE.md`)

## Local Development

### 1. Local Database (Zero Setup)
By default, DSA Vault stores all data **locally on disk** in `backend/data/dsavault.mv.db` (embedded H2 in PostgreSQL compatibility mode), so you do not need to install or configure any external/global database.

If you ever want to use PostgreSQL instead, activate the `postgres` profile (`--spring.profiles.active=postgres`) and set `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`.

### 2. Backend
Copy `backend/.env.example` values into your environment, then run:
```powershell
cd backend
.\mvnw.cmd spring-boot:run
```
Run backend tests:
```powershell
cd backend
.\mvnw.cmd test
```

### 3. Frontend
```powershell
cd frontend
cp .env.example .env.local
npm install
npm run dev
```
Open `http://localhost:3000`, create an account, and explore Dashboard, Import, All Problems, Approaches, Topics, Revision, Analytics, and Settings.

### 4. Chrome Extension (Historical Source Code Extraction)
1. Open `chrome://extensions` in Chrome and enable **Developer mode**.
2. Click **Load unpacked** and select the `extension/` directory.
3. In DSA Vault **Settings**, generate an Extension Token (`dsav_...`).
4. Ensure you are signed in to `leetcode.com` in Chrome, open the extension popup, paste your Backend URL and Extension Token, and click **Sync Accepted Submissions**.
   - Your LeetCode session cookie (`LEETCODE_SESSION`) never leaves your browser.

## Production Deployment

- **Database**: Neon PostgreSQL (`SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, `SPRING_DATASOURCE_PASSWORD`)
- **Backend (Render)**: Deploy using `render.yaml` / `backend/Dockerfile`
- **Frontend (Vercel)**: Import `frontend/` as the root directory and set `NEXT_PUBLIC_API_URL` to your Render backend URL.
