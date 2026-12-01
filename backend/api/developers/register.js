const { handleCors, readRepoJson, writeRepoJson, OWNER } = require('../_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  if (req.method !== 'POST') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  try {
    const body = typeof req.body === 'string' ? JSON.parse(req.body) : (req.body || {});
    const username = String(body.username || '').trim();
    if (!username) {
      return res.status(400).json({ error: 'username is required' });
    }

    const { data: doc, sha } = await readRepoJson('developers.json', {
      version: 1,
      lastUpdated: String(Date.now()),
      developers: [],
    });

    const list = Array.isArray(doc.developers) ? doc.developers : [];
    const idx = list.findIndex((d) => String(d.username || '').toLowerCase() === username.toLowerCase());
    const existing = idx >= 0 ? list[idx] : null;
    const isOwner = username.toLowerCase() === OWNER.toLowerCase();
    const now = Date.now();

    const updatedDev = {
      username,
      displayName: String(body.displayName || existing?.displayName || username).trim(),
      studioName: String(body.studioName ?? existing?.studioName ?? '').trim(),
      avatarUrl: String(body.avatarUrl ?? existing?.avatarUrl ?? '').trim(),
      email: String(body.email ?? existing?.email ?? '').trim(),
      website: String(body.website ?? existing?.website ?? '').trim(),
      location: String(body.location ?? existing?.location ?? '').trim(),
      bio: String(body.bio ?? existing?.bio ?? '').trim(),
      publicRepos: Number(body.publicRepos ?? existing?.publicRepos ?? 0),
      isVerified: isOwner ? true : Boolean(existing?.isVerified ?? false),
      badgeLevel: isOwner ? 'Store Founder' : String(existing?.badgeLevel || 'Starter'),
      isBanned: isOwner ? false : Boolean(existing?.isBanned ?? false),
      isTrusted: isOwner ? true : Boolean(existing?.isTrusted ?? false),
      joinedAt: existing?.joinedAt || now,
      lastActiveAt: now,
    };

    if (idx >= 0) {
      list[idx] = updatedDev;
    } else {
      list.unshift(updatedDev);
    }

    await writeRepoJson(
      'developers.json',
      { version: 1, lastUpdated: String(now), developers: list },
      sha,
      `chore(registry): sync developer @${username}`
    );

    return res.status(200).json({ ok: true, developer: updatedDev });
  } catch (err) {
    return res.status(500).json({ error: err.message || 'Developer registration failed' });
  }
};
