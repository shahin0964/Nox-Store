const { handleCors, readRepoJson, writeRepoJson, verifyAdmin, OWNER } = require('../_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;

  const auth = await verifyAdmin(req);
  if (!auth.ok) {
    return res.status(401).json({ error: 'Unauthorized: valid owner GitHub token or admin secret required' });
  }

  if (req.method === 'GET') {
    try {
      const { data } = await readRepoJson('developers.json', { version: 1, developers: [] });
      return res.status(200).json(data);
    } catch (err) {
      return res.status(500).json({ error: err.message || 'Failed to load developers' });
    }
  }

  if (req.method === 'POST') {
    try {
      const body = typeof req.body === 'string' ? JSON.parse(req.body) : (req.body || {});
      const username = String(body.username || '').trim();
      if (!username) {
        return res.status(400).json({ error: 'username is required' });
      }
      if (username.toLowerCase() === OWNER.toLowerCase() && body.isBanned === true) {
        return res.status(400).json({ error: 'Cannot ban store owner' });
      }

      const { data: doc, sha } = await readRepoJson('developers.json', {
        version: 1,
        lastUpdated: String(Date.now()),
        developers: [],
      });

      const list = Array.isArray(doc.developers) ? doc.developers : [];
      const idx = list.findIndex((d) => String(d.username || '').toLowerCase() === username.toLowerCase());
      const existing = idx >= 0 ? list[idx] : {
        username,
        displayName: username,
        studioName: '',
        avatarUrl: '',
        email: '',
        website: '',
        location: '',
        bio: '',
        publicRepos: 0,
        joinedAt: Date.now(),
      };

      const updatedDev = {
        ...existing,
        isVerified: body.isVerified !== undefined ? Boolean(body.isVerified) : Boolean(existing.isVerified),
        badgeLevel: body.badgeLevel !== undefined ? String(body.badgeLevel) : String(existing.badgeLevel || 'Starter'),
        isBanned: body.isBanned !== undefined ? Boolean(body.isBanned) : Boolean(existing.isBanned),
        isTrusted: body.isTrusted !== undefined ? Boolean(body.isTrusted) : Boolean(existing.isTrusted),
        lastActiveAt: existing.lastActiveAt || Date.now(),
      };

      if (idx >= 0) {
        list[idx] = updatedDev;
      } else {
        list.unshift(updatedDev);
      }

      await writeRepoJson(
        'developers.json',
        { version: 1, lastUpdated: String(Date.now()), developers: list },
        sha,
        `chore(admin): update developer @${username}`
      );

      // Propagate badge / verification status to their published apps in apps.json
      const { data: appsDoc, sha: appsSha } = await readRepoJson('apps.json', {
        storeName: 'Nox Store',
        version: 1,
        apps: [],
      });
      if (Array.isArray(appsDoc.apps)) {
        let changed = false;
        const nextApps = [];
        for (const app of appsDoc.apps) {
          const repoOwner = String(app.githubRepo || '').split('/')[0].toLowerCase();
          const devMatch = repoOwner === username.toLowerCase() ||
            String(app.developer || '').toLowerCase() === username.toLowerCase() ||
            (existing.studioName && String(app.developer || '').toLowerCase() === String(existing.studioName).toLowerCase());

          if (devMatch) {
            if (body.removeApps === true && updatedDev.isBanned) {
              changed = true;
              continue;
            }
            if (app.isDevVerified !== updatedDev.isVerified || app.devBadgeLevel !== updatedDev.badgeLevel) {
              app.isDevVerified = updatedDev.isVerified;
              app.devBadgeLevel = updatedDev.badgeLevel;
              changed = true;
            }
          }
          nextApps.push(app);
        }
        if (changed) {
          appsDoc.apps = nextApps;
          appsDoc.lastUpdated = String(Date.now());
          await writeRepoJson('apps.json', appsDoc, appsSha, `chore(admin): sync @${username} developer status in catalog`);
        }
      }

      return res.status(200).json({ ok: true, developer: updatedDev });
    } catch (err) {
      return res.status(500).json({ error: err.message || 'Failed updating developer' });
    }
  }

  return res.status(405).json({ error: 'Method not allowed' });
};
