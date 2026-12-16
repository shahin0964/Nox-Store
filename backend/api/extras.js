const { handleCors, readRepoJson, writeRepoJson, verifyAdmin } = require('./_lib/github');

async function handleReleases(req, res) {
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
    const isSelfRepo = repo.toLowerCase() === 'shahin0964/nox-store';
    const releases = (Array.isArray(raw) ? raw : [])
      .map((r) => {
        if (isSelfRepo && String(r.tag_name || '').startsWith('build-')) return null;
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
}

async function handleReport(req, res) {
  if (req.method === 'GET') {
    const auth = await verifyAdmin(req);
    if (!auth.ok) {
      return res.status(401).json({ error: 'Unauthorized' });
    }
    try {
      const { data } = await readRepoJson('reports.json', { version: 1, reports: [] });
      return res.status(200).json({ ok: true, reports: Array.isArray(data.reports) ? data.reports : [] });
    } catch (err) {
      return res.status(500).json({ error: err.message || 'Failed to load reports' });
    }
  }

  if (req.method === 'POST') {
    try {
      const body = typeof req.body === 'string' ? JSON.parse(req.body) : (req.body || {});
      const action = String(body.action || 'create').toLowerCase();

      if (action === 'dismiss') {
        const auth = await verifyAdmin(req);
        if (!auth.ok) {
          return res.status(401).json({ error: 'Unauthorized' });
        }
        const id = String(body.id || '').trim();
        const { data: doc, sha } = await readRepoJson('reports.json', { version: 1, reports: [] });
        const nextReports = (Array.isArray(doc.reports) ? doc.reports : []).filter((r) => String(r.id) !== id);
        await writeRepoJson(
          'reports.json',
          { version: 1, lastUpdated: String(Date.now()), reports: nextReports },
          sha,
          `chore(admin): dismiss report ${id}`
        );
        return res.status(200).json({ ok: true });
      }

      const packageName = String(body.packageName || '').trim();
      const appName = String(body.appName || packageName).trim();
      const reason = String(body.reason || 'Other').trim().slice(0, 100);
      const details = String(body.details || '').trim().slice(0, 400);

      if (!packageName) {
        return res.status(400).json({ error: 'packageName is required' });
      }

      const { data: doc, sha } = await readRepoJson('reports.json', {
        version: 1,
        lastUpdated: String(Date.now()),
        reports: [],
      });

      const report = {
        id: `rep_${Date.now()}_${Math.random().toString(36).slice(2, 7)}`,
        packageName,
        appName,
        reason,
        details,
        createdAt: Date.now(),
      };

      const nextReports = [report, ...(Array.isArray(doc.reports) ? doc.reports : [])].slice(0, 200);
      await writeRepoJson(
        'reports.json',
        { version: 1, lastUpdated: String(Date.now()), reports: nextReports },
        sha,
        `chore(reports): report ${appName} (${packageName})`
      );

      return res.status(200).json({ ok: true, report });
    } catch (err) {
      return res.status(500).json({ error: err.message || 'Report failed' });
    }
  }

  return res.status(405).json({ error: 'Method not allowed' });
}

async function handleSubmissions(req, res) {
  if (req.method !== 'GET') {
    return res.status(405).json({ error: 'Method not allowed' });
  }
  try {
    const username = String(req.query?.username || '').trim().toLowerCase();
    if (!username) {
      return res.status(400).json({ error: 'username is required' });
    }

    const [{ data: pendingDoc }, { data: appsDoc }] = await Promise.all([
      readRepoJson('pending_apps.json', { version: 1, apps: [] }),
      readRepoJson('apps.json', { version: 1, apps: [] }),
    ]);

    const matchUser = (item) => {
      const repoOwner = String(item.githubRepo || '').split('/')[0].trim().toLowerCase();
      const subUser = String(item.submittedByUsername || '').trim().toLowerCase();
      const devName = String(item.developer || '').trim().toLowerCase();
      return repoOwner === username || subUser === username || devName === username;
    };

    const pending = (Array.isArray(pendingDoc.apps) ? pendingDoc.apps : [])
      .filter(matchUser)
      .map((a) => ({
        packageName: a.packageName,
        name: a.name,
        latestVersionName: a.latestVersionName || '1.0.0',
        status: 'pending',
        submittedAt: a.submittedAt || 0,
      }));

    const approved = (Array.isArray(appsDoc.apps) ? appsDoc.apps : [])
      .filter(matchUser)
      .map((a) => ({
        packageName: a.packageName,
        name: a.name,
        latestVersionName: a.latestVersionName || '1.0.0',
        status: 'approved',
        submittedAt: a.publishedAt || 0,
      }));

    return res.status(200).json({ ok: true, submissions: [...pending, ...approved] });
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Failed to load submissions' });
  }
}

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  const endpoint = String(req.query?.endpoint || '').trim().toLowerCase();
  if (endpoint === 'releases') return handleReleases(req, res);
  if (endpoint === 'report') return handleReport(req, res);
  if (endpoint === 'submissions') return handleSubmissions(req, res);
  return res.status(404).json({ error: 'Unknown endpoint' });
};
