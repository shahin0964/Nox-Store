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
    const message = String(body.message || '').trim();
    const title = String(body.title || 'STORE ANNOUNCEMENT').trim() || 'STORE ANNOUNCEMENT';
    const type = String(body.type || 'INFO').trim() || 'INFO';

    const { data: appsDoc, sha } = await readRepoJson('apps.json', {
      storeName: 'Nox Store',
      version: 1,
      apps: [],
    });

    if (!message || body.clear === true) {
      delete appsDoc.storeNotice;
    } else {
      appsDoc.storeNotice = { title, message, type };
    }
    appsDoc.lastUpdated = String(Date.now());

    await writeRepoJson(
      'apps.json',
      appsDoc,
      sha,
      message ? 'chore(admin): update store notice banner' : 'chore(admin): clear store notice banner'
    );

    return res.status(200).json({ ok: true, storeNotice: appsDoc.storeNotice || null });
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Failed to update notice' });
  }
};
