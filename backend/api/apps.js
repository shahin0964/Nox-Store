const { handleCors, readRepoJson } = require('./_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  if (req.method !== 'GET') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  try {
    const { data } = await readRepoJson('apps.json', {
      storeName: 'Nox Store',
      version: 1,
      apps: [],
    });
    return res.status(200).json(data);
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Failed to load apps.json' });
  }
};
