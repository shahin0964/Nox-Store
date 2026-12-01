const { handleCors, readRepoJson, writeRepoJson, verifyAdmin } = require('../_lib/github');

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

    if (!packageName || (action !== 'toggle_featured' && action !== 'remove')) {
      return res.status(400).json({ error: 'packageName and action ("toggle_featured" or "remove") are required' });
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
