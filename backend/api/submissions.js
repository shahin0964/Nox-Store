const { handleCors, readRepoJson } = require('./_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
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
};
