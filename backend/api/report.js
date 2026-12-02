const { handleCors, readRepoJson, writeRepoJson, verifyAdmin } = require('./_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;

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
};
