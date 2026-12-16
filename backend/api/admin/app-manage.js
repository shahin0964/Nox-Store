const { handleCors, readRepoJson, writeRepoJson, verifyAdmin, OWNER, REPO } = require('../_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  if (req.method !== 'POST') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  const auth = await verifyAdmin(req);
  if (!auth.ok) {
    return res.status(401).json({ error: 'Unauthorized: valid owner GitHub token or admin secret required' });
  }

  try {
    const body = typeof req.body === 'string' ? JSON.parse(req.body) : (req.body || {});
    const packageName = String(body.packageName || '').trim();
    const action = String(body.action || '').trim().toLowerCase();

    if (action === 'build_aab') {
      const sourceRepo = String(body.sourceRepo || '').trim();
      if (!sourceRepo || (sourceRepo.toUpperCase() !== 'AUTO' && !sourceRepo.includes('/'))) {
        return res.status(400).json({ error: 'Valid sourceRepo (owner/name or AUTO) is required' });
      }
      const token = (process.env.GITHUB_TOKEN || '').trim();
      if (!token) {
        return res.status(500).json({ error: 'GITHUB_TOKEN not configured on server' });
      }
      const dispatchRes = await fetch(
        `https://api.github.com/repos/${OWNER}/${REPO}/actions/workflows/nox-build-engine.yml/dispatches`,
        {
          method: 'POST',
          headers: {
            Accept: 'application/vnd.github+json',
            Authorization: `Bearer ${token}`,
            'Content-Type': 'application/json',
            'User-Agent': 'NoxStore-Vercel-API/1.0',
          },
          body: JSON.stringify({
            ref: 'main',
            inputs: {
              source_repo: sourceRepo,
              aab_url: String(body.aabUrl || '').trim(),
              app_name: String(body.appName || '').trim(),
              category: String(body.category || 'Tools').trim(),
              release_track: String(body.releaseTrack || 'production').trim(),
              summary: String(body.summary || '').trim(),
            },
          }),
        }
      );
      if (!dispatchRes.ok) {
        const errText = await dispatchRes.text();
        return res.status(dispatchRes.status).json({ error: errText || 'Failed to trigger Nox Build Engine' });
      }
      return res.status(200).json({ ok: true, action: 'build_aab', sourceRepo });
    }

    if (!packageName || (action !== 'toggle_featured' && action !== 'remove')) {
      return res.status(400).json({ error: 'packageName and action ("toggle_featured", "remove", or "build_aab") are required' });
    }

    const { data: appsDoc, sha } = await readRepoJson('apps.json', {
      storeName: 'Nox Store',
      version: 1,
      apps: [],
    });

    const apps = Array.isArray(appsDoc.apps) ? appsDoc.apps : [];
    const target = apps.find((a) => a.packageName === packageName);
    if (!target) {
      return res.status(404).json({ error: `App ${packageName} not found in catalog` });
    }

    if (action === 'toggle_featured') {
      target.isFeatured = !Boolean(target.isFeatured);
    } else if (action === 'remove') {
      appsDoc.apps = apps.filter((a) => a.packageName !== packageName);
    }
    appsDoc.lastUpdated = String(Date.now());

    await writeRepoJson(
      'apps.json',
      appsDoc,
      sha,
      action === 'remove'
        ? `chore(admin): delist ${target.name} (${packageName})`
        : `chore(admin): ${target.isFeatured ? 'feature' : 'unfeature'} ${target.name}`
    );

    return res.status(200).json({
      ok: true,
      action,
      packageName,
      isFeatured: action === 'toggle_featured' ? target.isFeatured : false,
    });
  } catch (err) {
    return res.status(500).json({ error: err.message || 'App management failed' });
  }
};
