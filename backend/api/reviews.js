const { handleCors, readRepoJson, writeRepoJson } = require('./_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;

  if (req.method === 'GET') {
    try {
      const packageName = String(req.query?.packageName || '').trim();
      const { data } = await readRepoJson('reviews.json', { version: 1, reviews: [] });
      const all = Array.isArray(data.reviews) ? data.reviews : [];
      const filtered = (packageName
        ? all.filter((r) => String(r.packageName || '') === packageName)
        : all
      ).sort((a, b) => Number(b.createdAt || 0) - Number(a.createdAt || 0));

      return res.status(200).json({ ok: true, reviews: filtered });
    } catch (err) {
      return res.status(500).json({ error: err.message || 'Failed to load reviews' });
    }
  }

  if (req.method === 'POST') {
    try {
      const body = typeof req.body === 'string' ? JSON.parse(req.body) : (req.body || {});
      const packageName = String(body.packageName || '').trim();
      const deviceId = String(body.deviceId || '').trim();
      const userName = String(body.userName || 'Nox user').trim().slice(0, 60) || 'Nox user';
      const rating = Math.max(1, Math.min(5, Number(body.rating || 5)));
      const comment = String(body.comment || '').trim().slice(0, 500);
      const appVersion = String(body.appVersion || '').trim();

      if (!packageName || !deviceId) {
        return res.status(400).json({ error: 'packageName and deviceId are required' });
      }

      const { data: doc, sha } = await readRepoJson('reviews.json', {
        version: 1,
        lastUpdated: String(Date.now()),
        reviews: [],
      });

      const list = Array.isArray(doc.reviews) ? doc.reviews : [];
      const now = Date.now();
      const review = {
        id: String(body.id || `${packageName}_${deviceId}`),
        packageName,
        deviceId,
        userName,
        rating,
        comment,
        appVersion,
        createdAt: now,
      };

      const nextList = list.filter(
        (r) => !(String(r.packageName || '') === packageName && String(r.deviceId || '') === deviceId)
      );
      nextList.unshift(review);

      await writeRepoJson(
        'reviews.json',
        { version: 1, lastUpdated: String(now), reviews: nextList },
        sha,
        `chore(reviews): update review for ${packageName}`
      );

      return res.status(200).json({ ok: true, review });
    } catch (err) {
      return res.status(500).json({ error: err.message || 'Failed to save review' });
    }
  }

  return res.status(405).json({ error: 'Method not allowed' });
};
