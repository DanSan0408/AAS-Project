# IAMS Desktop (Tauri 2)

Lightweight cross-platform desktop wrapper for IAMS (macOS, Windows, Linux) with built-in signed auto-updates.

## Features
- **Lightweight**: Uses native OS WebView (~3–8 MB installer, ~40–60 MB RAM).
- **In-App Updates**:
  - Automatic silent check on startup — prompts **Install & Restart** when a new release is published.
  - Manual **IAMS → Check for Updates…** menu item and launcher **Check for Updates** / **Install Update & Restart** buttons.
- **Cross-Platform CI**: `.github/workflows/desktop-release.yml` builds `.dmg` (macOS universal), `.msi`/`.exe` (Windows), and `.AppImage`/`.deb` (Linux) + `latest.json`.

## One-Time Setup
1. **Generate updater signing keys**:
   ```bash
   cd desktop
   npm install
   npx tauri signer generate -w ~/.tauri/iams.key
   ```
2. **Configure `desktop/src-tauri/tauri.conf.json`**:
   - Replace `REPLACE_WITH_TAURI_SIGNER_PUBLIC_KEY` with the generated `.pub` key contents.
   - Replace `OWNER/REPO` in `plugins.updater.endpoints` with your GitHub repository.
3. **Add GitHub Repository Secrets & Variables**:
   - Secret `TAURI_SIGNING_PRIVATE_KEY`: contents of `~/.tauri/iams.key`
   - Secret `TAURI_SIGNING_PRIVATE_KEY_PASSWORD`: key password
   - Variable `IAMS_APP_URL`: your production IAMS URL (e.g. `https://iams.utm.my`)

## Local Development
```bash
cd desktop
npm install
IAMS_APP_URL=http://localhost:8080 npm run dev
```

## Publishing an Update
1. Bump `"version"` in `desktop/src-tauri/tauri.conf.json`, `desktop/package.json`, and `desktop/src-tauri/Cargo.toml`.
2. Push tag `desktop-v1.0.1` → GitHub Actions builds all 3 platforms and publishes `latest.json`.
3. Existing desktop users receive the **Update Available — Install & Restart** prompt automatically (or via **Check for Updates…**).
