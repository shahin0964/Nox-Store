const { handleCors, readRepoJson, writeRepoJson, verifyAdmin, OWNER, REPO } = require('../_lib/github');

module.exports = async function handler(req, res) {
  if (handleCors(req, res)) return;
  if (req.method !== 'POST' && req.method !== 'GET') {
    return res.status(405).json({ error: 'Method not allowed' });
  }

  const auth = await verifyAdmin(req);
  if (!auth.ok) {
    return res.status(401).json({ error: 'Unauthorized: valid owner GitHub token or admin secret required' });
  }

  if (req.method === 'GET') {
    try {
      const token = (process.env.GITHUB_TOKEN || '').trim();
      const authHeader = req.headers.authorization || (token ? `Bearer ${token}` : '');
      const ghHeaders = {
        Accept: 'application/vnd.github+json',
        'User-Agent': 'NoxStore-Vercel-API/1.0',
      };
      if (authHeader) ghHeaders.Authorization = authHeader;

      const reposUrl = authHeader
        ? 'https://api.github.com/user/repos?sort=pushed&direction=desc&affiliation=owner&per_page=30'
        : `https://api.github.com/users/${OWNER}/repos?sort=pushed&direction=desc&per_page=30`;

      const [reposRes, appsDocRes] = await Promise.all([
        fetch(reposUrl, { headers: ghHeaders, cache: 'no-store' }),
        readRepoJson('apps.json', { storeName: 'Nox Store', version: 1, apps: [] }),
      ]);

      if (!reposRes.ok) {
        return res.status(reposRes.status).json({ error: `GitHub repos fetch failed (${reposRes.status})` });
      }

      const rawRepos = await reposRes.json();
      const publishedApps = Array.isArray(appsDocRes.data?.apps) ? appsDocRes.data.apps : [];
      const byRepo = new Map(
        publishedApps
          .filter((a) => a.githubRepo)
          .map((a) => [String(a.githubRepo).toLowerCase(), a])
      );

      const repoList = (Array.isArray(rawRepos) ? rawRepos : [])
        .filter((r) => String(r.full_name || '').toLowerCase() !== `${OWNER.toLowerCase()}/${REPO.toLowerCase()}`)
        .slice(0, 20);

      const enriched = await Promise.all(
        repoList.map(async (r) => {
          const fullName = r.full_name;
          const pub = byRepo.get(String(fullName).toLowerCase());
          let releaseTag = '';
          let aabName = '';
          let aabUrl = '';
          let aabAssetId = 0;

          try {
            const relRes = await fetch(`https://api.github.com/repos/${fullName}/releases?per_page=3`, {
              headers: ghHeaders,
              cache: 'no-store',
            });
            if (relRes.ok) {
              const rels = await relRes.json();
              if (Array.isArray(rels)) {
                for (const rel of rels) {
                  if (rel.draft) continue;
                  const assets = Array.isArray(rel.assets) ? rel.assets : [];
                  const aab = assets.find((a) => String(a.name || '').toLowerCase().endsWith('.aab'));
                  if (aab) {
                    releaseTag = String(rel.tag_name || '');
                    aabName = String(aab.name || '');
                    aabUrl = String(aab.browser_download_url || '');
                    aabAssetId = Number(aab.id || 0);
                    break;
                  }
                  if (!releaseTag) releaseTag = String(rel.tag_name || '');
                }
              }
            }
          } catch {}

          const lastBuiltId = Number(pub?.lastAabAssetId || 0);
          const lastBuiltTag = String(pub?.lastBuiltReleaseTag || '').trim();
          const normTag = releaseTag.replace(/^v/i, '').split('-')[0].trim();
          const normPubVer = String(pub?.latestVersionName || '').replace(/^v/i, '').split('-')[0].trim();
          const hasAab = Boolean(aabUrl);
          const alreadyBuilt = Boolean(pub) && (
            (aabAssetId > 0 && aabAssetId === lastBuiltId) ||
            (releaseTag && lastBuiltTag && releaseTag === lastBuiltTag) ||
            (normTag && normPubVer && normTag === normPubVer)
          );
          const hasNewUpdate = hasAab && Boolean(pub) && !alreadyBuilt;

          return {
            fullName,
            name: r.name,
            description: r.description || '',
            pushedAt: r.pushed_at || '',
            isPrivate: Boolean(r.private),
            isPublished: Boolean(pub),
            publishedAppName: pub?.name || '',
            publishedVersion: pub?.latestVersionName || '',
            releaseTag,
            hasAab,
            aabName,
            aabUrl,
            aabAssetId,
            hasNewUpdate,
          };
        })
      );

      // Put repos with new AAB updates or AABs ready at the top, preserving recent push order
      enriched.sort((a, b) => {
        const scoreA = (a.hasNewUpdate ? 2 : 0) + (a.hasAab ? 1 : 0);
        const scoreB = (b.hasNewUpdate ? 2 : 0) + (b.hasAab ? 1 : 0);
        if (scoreA !== scoreB) return scoreB - scoreA;
        return String(b.pushedAt).localeCompare(String(a.pushedAt));
      });

      return res.status(200).json({ ok: true, repos: enriched });
    } catch (err) {
      return res.status(500).json({ error: err.message || 'Failed to load repositories' });
    }
  }

  try {
    const body = typeof req.body === 'string' ? JSON.parse(req.body) : (req.body || {});
    const packageName = String(body.packageName || '').trim();
    const action = String(body.action || '').trim().toLowerCase();

    if (action === 'build_aab') {
      const sourceRepo = String(body.sourceRepo || '').trim();
      if (!sourceRepo || (sourceRepo.toUpperCase() !== 'AUTO' && !sourceRepo.includes('/'))) {
        return res.status(400).json({ error: 'Valid sourceRepo (owner/name or AUTO) is required' });
      }
      const token = (process.env.GITHUB_TOKEN || '').trim();
      if (!token) {
        return res.status(500).json({ error: 'GITHUB_TOKEN not configured on server' });
      }
      const dispatchRes = await fetch(
        `https://api.github.com/repos/${OWNER}/${REPO}/actions/workflows/nox-build-engine.yml/dispatches`,
        {
          method: 'POST',
          headers: {
            Accept: 'application/vnd.github+json',
            Authorization: `Bearer ${token}`,
            'Content-Type': 'application/json',
            'User-Agent': 'NoxStore-Vercel-API/1.0',
          },
          body: JSON.stringify({
            ref: 'main',
            inputs: {
              source_repo: sourceRepo,
              aab_url: String(body.aabUrl || '').trim(),
              app_name: String(body.appName || '').trim(),
              category: String(body.category || 'Tools').trim(),
              release_track: String(body.releaseTrack || 'production').trim(),
              summary: String(body.summary || '').trim(),
            },
          }),
        }
      );
      if (!dispatchRes.ok) {
        const errText = await dispatchRes.text();
        return res.status(dispatchRes.status).json({ error: errText || 'Failed to trigger Nox Build Engine' });
      }
      return res.status(200).json({ ok: true, action: 'build_aab', sourceRepo });
    }

    if (!packageName || (action !== 'toggle_featured' && action !== 'remove')) {
      return res.status(400).json({ error: 'packageName and action ("toggle_featured", "remove", or "build_aab") are required' });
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
      // Also delete any hosted Nox Build Engine release(s) + tags for this package
      const token = (process.env.GITHUB_TOKEN || '').trim();
      if (token) {
        const ghHeaders = {
          Accept: 'application/vnd.github+json',
          Authorization: `Bearer ${token}`,
          'User-Agent': 'NoxStore-Vercel-API/1.0',
        };
        try {
          const relRes = await fetch(`https://api.github.com/repos/${OWNER}/${REPO}/releases?per_page=50`, {
            headers: ghHeaders,
            cache: 'no-store',
          });
          if (relRes.ok) {
            const rels = await relRes.json();
            const prefix = `build-${packageName}-`;
            for (const rel of (Array.isArray(rels) ? rels : [])) {
              const tag = String(rel.tag_name || '');
              if (tag.startsWith(prefix)) {
                await fetch(`https://api.github.com/repos/${OWNER}/${REPO}/releases/${rel.id}`, {
                  method: 'DELETE',
                  headers: ghHeaders,
                });
                await fetch(`https://api.github.com/repos/${OWNER}/${REPO}/git/refs/tags/${encodeURIComponent(tag)}`, {
                  method: 'DELETE',
                  headers: ghHeaders,
                });
              }
            }
          }
        } catch {}
      }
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
