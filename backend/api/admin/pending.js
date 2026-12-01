const { handleCors, readRepoJson, verifyAdmin } = require('../_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  if (req.method !== 'GET') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  const auth = await verifyAdmin(req);
  if (!auth.ok) {
    return res.status(401).json({ error: 'Unauthorized: valid owner GitHub token or admin secret required' });
  }

  try {
    const { data } = await readRepoJson('pending_apps.json', {
      version: 1,
      apps: [],
    });
    return res.status(200).json(data);
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Failed to read pending apps' });
  }
};
