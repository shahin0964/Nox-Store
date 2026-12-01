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

    if (!packageName || (action !== 'approve' && action !== 'reject')) {
      return res.status(400).json({ error: 'packageName and action ("approve" or "reject") are required' });
    }

    const { data: pendingDoc, sha: pendingSha } = await readRepoJson('pending_apps.json', {
      version: 1,
      apps: [],
    });
    const pendingApps = Array.isArray(pendingDoc.apps) ? pendingDoc.apps : [];
    const target = pendingApps.find((a) => a.packageName === packageName);

    if (!target) {
      return res.status(404).json({ error: `Pending app ${packageName} not found` });
    }

    if (action === 'approve') {
      const { data: appsDoc, sha: appsSha } = await readRepoJson('apps.json', {
        storeName: 'Nox Store',
        version: 1,
        description: 'Central GitHub-Powered Open Registry for Nox Store',
        apps: [],
      });

      const cleanEntry = { ...target };
      delete cleanEntry.submittedBy;
      delete cleanEntry.submittedAt;
      delete cleanEntry.status;
      cleanEntry.publishedAt = Date.now();

      const existingApps = Array.isArray(appsDoc.apps) ? appsDoc.apps : [];
      const nextApps = existingApps.filter((a) => a.packageName !== packageName);
      nextApps.push(cleanEntry);

      appsDoc.lastUpdated = String(Date.now());
      appsDoc.apps = nextApps;

      await writeRepoJson(
        'apps.json',
        appsDoc,
        appsSha,
        `feat(store): approve ${target.name} (${packageName})`
      );
    }

    const nextPending = {
      version: 1,
      lastUpdated: String(Date.now()),
      apps: pendingApps.filter((a) => a.packageName !== packageName),
    };

    await writeRepoJson(
      'pending_apps.json',
      nextPending,
      pendingSha,
      `chore(registry): ${action} ${packageName}`
    );

    return res.status(200).json({
      ok: true,
      action,
      packageName,
      name: target.name,
    });
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Decision failed' });
  }
};
