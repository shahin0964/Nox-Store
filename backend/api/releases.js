const { handleCors } = require('./_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  if (req.method !== 'GET') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  try {
    const repo = String(req.query?.repo || '').trim();
    if (!repo || !repo.includes('/')) {
      return res.status(400).json({ error: 'Valid repo (owner/name) is required' });
    }

    const token = (process.env.GITHUB_TOKEN || '').trim();
    const headers = {
      Accept: 'application/vnd.github+json',
      'User-Agent': 'NoxStore-Vercel-API/1.0',
    };
    if (token) headers.Authorization = `Bearer ${token}`;

    const ghRes = await fetch(`https://api.github.com/repos/${repo}/releases?per_page=8`, {
      headers,
      cache: 'no-store',
    });
    if (!ghRes.ok) {
      return res.status(ghRes.status).json({ error: `GitHub returned ${ghRes.status}` });
    }

    const raw = await ghRes.json();
    const releases = (Array.isArray(raw) ? raw : [])
      .map((r) => {
        const assets = Array.isArray(r.assets) ? r.assets : [];
        let apk = assets.find((a) => String(a.name || '').toLowerCase().endsWith('.apk') && String(a.name || '').toLowerCase().includes('latest'));
        if (!apk) apk = assets.find((a) => String(a.name || '').toLowerCase().endsWith('.apk'));
        if (!apk) return null;
        return {
          tagName: String(r.tag_name || '').replace(/^v/i, '').trim(),
          name: String(r.name || r.tag_name || '').trim(),
          publishedAt: String(r.published_at || '').slice(0, 10),
          downloadUrl: apk.browser_download_url,
          sizeBytes: Number(apk.size || 0),
        };
      })
      .filter(Boolean);

    return res.status(200).json({ ok: true, releases });
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Failed to load releases' });
  }
};
