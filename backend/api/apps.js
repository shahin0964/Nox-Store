const { handleCors, readRepoJson } = require('./_lib/github');

let cachedPayload = null;
let cacheExpiresAt = 0;
const CACHE_TTL_MS = 60 * 1000;

async function enrichAppFromGitHub(app, ghHeaders) {
  const repo = String(app.githubRepo || '').trim();
  if (!repo) return app;

  try {
    const res = await fetch(`https://api.github.com/repos/${repo}/releases/latest`, {
      headers: ghHeaders,
      cache: 'no-store',
    });
    if (!res.ok) return app;

    const rel = await res.json();
    const tag = String(rel.tag_name || '').replace(/^v/i, '').trim();
    const assets = Array.isArray(rel.assets) ? rel.assets : [];

    let apkAsset = assets.find((a) => String(a.name || '').toLowerCase().endsWith('.apk') && String(a.name || '').toLowerCase().includes('latest'));
    if (!apkAsset) {
      apkAsset = assets.find((a) => String(a.name || '').toLowerCase().endsWith('.apk'));
    }

    const totalDownloads = assets.reduce((sum, a) => sum + Number(a.download_count || 0), 0);
    const bodyLines = String(rel.body || '')
      .split('\n')
      .map((l) => l.trim())
      .filter((l) => l.startsWith('*') || l.startsWith('-'))
      .map((l) => l.replace(/^[\*\-]\s*/, '').trim())
      .filter(Boolean);

    const parsedCode = tag ? Number(tag.split('.').pop()) : NaN;
    const nextCode = Number.isFinite(parsedCode) && parsedCode > 0 ? parsedCode : app.latestVersionCode;

    let sha256 = app.sha256 || '';
    if (apkAsset) {
      const digest = String(apkAsset.digest || '').replace(/^sha256:/i, '').trim().toLowerCase();
      if (digest.length === 64) {
        sha256 = digest;
      } else if (apkAsset.browser_download_url !== app.downloadUrl) {
        sha256 = '';
      }
    }

    return {
      ...app,
      latestVersionName: tag || app.latestVersionName,
      latestVersionCode: nextCode,
      downloadUrl: apkAsset ? apkAsset.browser_download_url : app.downloadUrl,
      sizeBytes: apkAsset ? Number(apkAsset.size || app.sizeBytes || 0) : app.sizeBytes,
      sha256,
      realDownloads: totalDownloads > 0 ? totalDownloads : (app.realDownloads || 0),
      changelog: bodyLines.length > 0 ? bodyLines : app.changelog,
    };
  } catch {
    return app;
  }
}

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  if (req.method !== 'GET') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  try {
    if (cachedPayload && Date.now() < cacheExpiresAt) {
      return res.status(200).json(cachedPayload);
    }

    const { data } = await readRepoJson('apps.json', {
      storeName: 'Nox Store',
      version: 1,
      apps: [],
    });

    const token = (process.env.GITHUB_TOKEN || '').trim();
    const ghHeaders = {
      Accept: 'application/vnd.github+json',
      'User-Agent': 'NoxStore-Vercel-API/1.0',
    };
    if (token) {
      ghHeaders.Authorization = `Bearer ${token}`;
    }

    const apps = Array.isArray(data.apps) ? data.apps : [];
    const enrichedApps = await Promise.all(apps.map((app) => enrichAppFromGitHub(app, ghHeaders)));

    const payload = {
      ...data,
      apps: enrichedApps,
    };

    cachedPayload = payload;
    cacheExpiresAt = Date.now() + CACHE_TTL_MS;

    return res.status(200).json(payload);
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Failed to load apps.json' });
  }
};
